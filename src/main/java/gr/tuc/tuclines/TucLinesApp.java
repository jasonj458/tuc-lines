package gr.tuc.tuclines;

import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.Collectors;
import javax.swing.JOptionPane;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import gr.tuc.tuclines.controller.AdminOperationsController;
import gr.tuc.tuclines.controller.AuthController;
import gr.tuc.tuclines.controller.BookingController;
import gr.tuc.tuclines.controller.FleetAdministrationController;
import gr.tuc.tuclines.controller.MyBookingsController;
import gr.tuc.tuclines.controller.NotificationsController;
import gr.tuc.tuclines.controller.ProfileController;
import gr.tuc.tuclines.controller.PortOperationsController;
import gr.tuc.tuclines.controller.SimulationController;
import gr.tuc.tuclines.controller.TripSearchController;
import gr.tuc.tuclines.dao.json.JsonDAOFactory;
import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.AccountService.Role;
import gr.tuc.tuclines.model.network.Port;
import gr.tuc.tuclines.model.network.Season;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.VehicleCategory;
import gr.tuc.tuclines.service.TariffPricingService;
import gr.tuc.tuclines.model.network.TariffCategoryType;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.TripStatusEvents;
import gr.tuc.tuclines.service.BookingLifecycleService;
import gr.tuc.tuclines.service.PendingCallService;
import gr.tuc.tuclines.service.PortOperationsService;
import gr.tuc.tuclines.service.FleetAdministrationService;
import gr.tuc.tuclines.service.TripCancellationService;
import gr.tuc.tuclines.service.ReportingService;
import gr.tuc.tuclines.view.AdminOperationsPanel;
import gr.tuc.tuclines.view.AuthPanel;
import gr.tuc.tuclines.view.BookingPanel;
import gr.tuc.tuclines.view.FleetAdministrationPanel;
import gr.tuc.tuclines.view.MainWindow;
import gr.tuc.tuclines.view.MyBookingsPanel;
import gr.tuc.tuclines.view.NotificationsPanel;
import gr.tuc.tuclines.view.ProfilePanel;
import gr.tuc.tuclines.view.PortOperationsPanel;
import gr.tuc.tuclines.view.SimulationPanel;
import gr.tuc.tuclines.view.TripSearchPanel;
import gr.tuc.tuclines.view.UiTheme;

/** Σημείο εκκίνησης της επιτραπέζιας εφαρμογής TUC Lines. */
public final class TucLinesApp {

    private TucLinesApp() {
    }

    public static void main(String[] args) {
        try {
            preventConcurrentWrites();
            AppContext context = AppContext.fromEnvironment();
            var ports = context.daos.getPortDAO().findAll();
            var sailings = context.daos.getTripDAO().findAll();
            var dates = sailings.stream().map(trip -> trip.getDepartureDateTime().toLocalDate())
                    .collect(Collectors.toUnmodifiableSet());
            var openingDate = dates.stream().min(LocalDate::compareTo).orElse(AppContext.DEMO_FROM);
            var portCodes = ports.stream().collect(Collectors.toMap(
                    TucLinesApp::portLabel, Port::getPortCode,
                    (first, second) -> first, java.util.LinkedHashMap::new));
            var tripEvents = new TripStatusEvents();
            sailings.forEach(trip -> trip.attach(tripEvents::notifyTripStatusChanged));
            SwingUtilities.invokeLater(() -> open(context, List.copyOf(portCodes.keySet()),
                    openingDate, dates, portCodes::get, tripEvents));
        } catch (IOException | RuntimeException failure) {
            SwingUtilities.invokeLater(() -> {
                UiTheme.installLookAndFeel();
                JOptionPane.showMessageDialog(null,
                        "Η εφαρμογή δεν μπόρεσε να φορτώσει τα δεδομένα.\n" + failure.getMessage(),
                        "TUC Lines", JOptionPane.ERROR_MESSAGE);
            });
        }
    }

    private static void preventConcurrentWrites() throws IOException {
        var path = Files.createDirectories(AppContext.storagePath()).resolve("desktop.lock");
        FileChannel channel = FileChannel.open(path, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        try {
            var lock = channel.tryLock();
            if (lock == null) {
                throw new IOException("Ο φάκελος δεδομένων χρησιμοποιείται ήδη από άλλη εκτέλεση.");
            }
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try {
                    lock.close();
                    channel.close();
                } catch (IOException failure) {
                    System.getLogger(TucLinesApp.class.getName()).log(System.Logger.Level.WARNING,
                            "Αποτυχία κλεισίματος του φακέλου δεδομένων", failure);
                }
            }, "storage-lock"));
        } catch (IOException | RuntimeException failure) {
            channel.close();
            throw failure;
        }
    }

    private static void open(AppContext context, List<String> ports, LocalDate openingDate,
            Set<LocalDate> dates, Function<String, String> portCode, TripStatusEvents tripEvents) {
        UiTheme.installLookAndFeel();

        var searchPanel = new TripSearchPanel(ports, openingDate, dates);
        searchPanel.setRouteDatesResolver((fromLabel, toLabel) -> {
            String fromCode = portCode.apply(fromLabel);
            String toCode = portCode.apply(toLabel);
            if (fromCode == null || toCode == null) {
                return Set.of();
            }
            return context.daos.getTripDAO().findAll().stream()
                    .filter(trip -> trip.getStatus() != gr.tuc.tuclines.model.network.TripStatus.CANCELLED)
                    .filter(trip -> trip.getRoute().getDeparturePort().getPortCode().equals(fromCode)
                            && trip.getRoute().getArrivalPort().getPortCode().equals(toCode))
                    .map(trip -> trip.getDepartureDateTime().toLocalDate())
                    .collect(Collectors.toUnmodifiableSet());
        });
        searchPanel.setTripDetailsResolver(tripCode -> context.daos.getTripDAO().findById(tripCode)
                .map(trip -> {
                    Season season = TariffPricingService.seasonOf(trip.getOriginalDepartureDateTime().toLocalDate());
                    var tariffs = trip.getRoute().getRouteTariffs().stream()
                            .filter(tariff -> tariff.getSeason() == season)
                            .filter(tariff -> charterSupports(trip, tariff.getCategoryType(), tariff.getCategoryName()))
                            .toList();
                    String minFare = tariffs.stream()
                            .filter(t -> t.getCategoryType() == TariffCategoryType.SEAT && t.getSeason() == season)
                            .map(t -> t.getBasePrice())
                            .min(java.math.BigDecimal::compareTo)
                            .map(UiTheme::formatCurrency)
                            .orElse("—");
                    String fares = tariffs.stream().map(tariff -> {
                        String label = tariff.getCategoryType() == TariffCategoryType.SEAT
                                ? UiTheme.seatCategoryLabel(SeatCategory.valueOf(tariff.getCategoryName()))
                                : UiTheme.vehicleCategoryLabel(VehicleCategory.valueOf(tariff.getCategoryName()));
                        return label + " " + UiTheme.formatCurrency(tariff.getBasePrice());
                    }).collect(Collectors.joining(" · "));
                    return new TripSearchPanel.TripDetails(trip.getShip().getName(),
                            UiTheme.formatDateTime(trip.getDepartureDateTime()),
                            UiTheme.formatDateTime(trip.getArrivalDateTime()),
                            minFare, fares.isEmpty() ? "" : "Καθαροί ναύλοι · " + fares);
                })
                .orElse(null));
        var search = new TripSearchController(searchPanel, (from, to, date) ->
                context.search.findTripCodes(portCode.apply(from), portCode.apply(to), date),
                context.inventory, tripEvents);
        searchPanel.onSearch(search::search);

        var bookingPanel = new BookingPanel();
        Function<String, String> liveRouteCode = tripCode -> context.daos.getTripDAO().findById(tripCode)
                .map(trip -> trip.getRoute().getRouteCode())
                .orElseThrow(() -> new IllegalArgumentException("Άγνωστο δρομολόγιο " + tripCode));
        var booking = BookingController.withCustomerSupplier(bookingPanel, context.bookings,
                (code, hold) -> context.bookings.abandonPendingBooking(code), liveRouteCode, context::getCurrentUser);
        bookingPanel.onReserve((people, vehicles) -> booking.reserve(people, vehicles, bookingPanel.promoCode()));
        bookingPanel.onPay(booking::confirm);
        bookingPanel.onReconcile(booking::reconcile);

        var myBookingsPanel = new MyBookingsPanel();
        var myBookings = new MyBookingsController(myBookingsPanel, context.bookingQueries, context.bookings);
        myBookingsPanel.onRefresh(myBookings::refresh);
        myBookingsPanel.onOpenBooking(myBookings::openBooking);
        myBookingsPanel.onQuoteCategoryChange(myBookings::quoteCategoryChange);
        myBookingsPanel.onConfirmCategoryChange(myBookings::confirmCategoryChange);
        myBookingsPanel.onQuotePassengerCategoryChange(myBookings::quotePassengerCategoryChange);
        myBookingsPanel.onConfirmPassengerCategoryChange(myBookings::confirmPassengerCategoryChange);
        myBookingsPanel.onConfirmRename(myBookings::confirmRename);
        myBookingsPanel.onConfirmCancellation(myBookings::confirmCancellation);
        myBookingsPanel.onCancellationSelectionChanged(myBookings::resetCancellationCharge);

        var authPanel = new AuthPanel();
        var profilePanel = new ProfilePanel();
        var profile = new ProfileController(profilePanel, context.accounts);
        profilePanel.onRefresh(profile::refresh);
        profilePanel.onSaveProfile(profile::updateProfile);
        profilePanel.onChangePassword(profile::changePassword);
        profilePanel.onSavePaymentMethod(profile::savePaymentMethod);
        profilePanel.onRemovePaymentMethod(profile::removePaymentMethod);

        var notificationsPanel = new NotificationsPanel();
        var notifications = new NotificationsController(notificationsPanel, context.notifications);
        notificationsPanel.onRefresh(notifications::refresh);

        MainWindow[] holder = new MainWindow[1];
        Role[] currentRole = { null };
        Runnable[] closeRoleWindows = { () -> { } };
        var auth = new AuthController(authPanel, context.accounts, account -> {
            context.setCurrentUser(account.username());
            currentRole[0] = account.role();
            holder[0].setSession(account);
            holder[0].finishSignIn();
        });
        authPanel.onLogin(auth::login);
        authPanel.onRegister(auth::register);

        var window = new MainWindow(
                searchPanel, search::open, search::close,
                bookingPanel, selection -> {
                    bookingPanel.setDefaultSeatCategory(defaultSeatFor(context, selection.tripCode()));
                    booking.open(selection);
                },
                myBookingsPanel, myBookings::open, myBookings::close,
                authPanel, auth::openLogin, auth::close,
                profilePanel, profile::open, profile::close,
                notificationsPanel, notifications::open, notifications::close,
                () -> {
                    context.setCurrentUser(null);
                    currentRole[0] = null;
                    closeRoleWindows[0].run();
                    booking.resetSession();
                    profilePanel.clear();
                    notificationsPanel.clear();
                    myBookingsPanel.clear();
                    holder[0].setSession(null);
                    holder[0].showHome();
                },
                () -> currentRole[0] == Role.CUSTOMER);
        holder[0] = window;
        window.setSession(null);
        myBookingsPanel.onResumeBooking(code -> window.openRestoredBooking(() -> booking.resume(code, tripCode -> {
            Trip restored = context.daos.getTripDAO().findById(tripCode)
                    .orElseThrow(() -> new IllegalStateException("Άγνωστο δρομολόγιο " + tripCode));
            synchronized (restored) {
                return new TripSearchPanel.Selection(tripCode, portLabel(restored.getRoute().getDeparturePort()),
                        portLabel(restored.getRoute().getArrivalPort()),
                        restored.getDepartureDateTime().toLocalDate());
            }
        }, error -> {
            window.showMyBookings();
            myBookingsPanel.showError(error);
        })));

        bookingPanel.onBack(() -> booking.back(selection -> {
            if (selection == null) {
                window.showMyBookings();
                return;
            }
            window.showSearch();
            searchPanel.setCriteria(selection.origin(), selection.destination(), selection.departureDate());
            search.search(selection.origin(), selection.destination(), selection.departureDate());
        }));
        bookingPanel.onOpenMyBookings(window::showMyBookings);
        window.onLeaveBooking(next -> booking.back(ignored -> next.run()));
        window.keepPendingBookingsOnClose();
        window.onLeaveMyBookings(myBookings::requestLeave);
        window.onLeaveProfile(profile::requestLeave);
        window.onLeaveAuth(auth::requestLeave);
        closeRoleWindows[0] = wireRoleWindows(context, window, currentRole);
        window.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent event) {
                closeRoleWindows[0].run();
            }
        });
        scheduleExpiry(context, window, booking, myBookings);
        window.setVisible(true);
    }

    private static boolean charterSupports(gr.tuc.tuclines.model.network.Trip trip,
            TariffCategoryType type, String category) {
        var ship = trip.getShip();
        return type == TariffCategoryType.SEAT
                ? ship.getSeatCapacities().stream()
                        .anyMatch(cap -> cap.getSeatCategory().name().equals(category) && cap.getTotalSeats() > 0)
                : ship.getVehicleCapacities().stream()
                        .anyMatch(cap -> cap.getVehicleCategory().name().equals(category) && cap.getTotalSpots() > 0);
    }

    private static gr.tuc.tuclines.model.network.SeatCategory defaultSeatFor(AppContext context, String tripCode) {
        return context.daos.getTripDAO().findById(tripCode)
                .map(trip -> {
                    var caps = trip.getShip().getSeatCapacities();
                    if (caps.stream().anyMatch(c -> c.getSeatCategory() == gr.tuc.tuclines.model.network.SeatCategory.DECK
                            && c.getTotalSeats() > 0)) {
                        return gr.tuc.tuclines.model.network.SeatCategory.DECK;
                    }
                    return caps.stream()
                            .filter(c -> c.getTotalSeats() > 0)
                            .map(gr.tuc.tuclines.model.network.ShipSeatCapacity::getSeatCategory)
                            .findFirst()
                            .orElse(gr.tuc.tuclines.model.network.SeatCategory.DECK);
                })
                .orElse(gr.tuc.tuclines.model.network.SeatCategory.DECK);
    }

    private static String portLabel(Port port) {
        return port.getName() + " (" + port.getPortCode() + ")";
    }

    private static Runnable wireRoleWindows(AppContext context, MainWindow window, Role[] role) {
        var fleetPanel = new FleetAdministrationPanel();
        var fleetController = new FleetAdministrationController(fleetPanel,
                new FleetAdministrationService(context.daos, context.inventory, context::getCurrentUser,
                        context.config, cfg -> {
                            if (context.daos instanceof JsonDAOFactory json) {
                                json.saveSystemConfig(cfg);
                            }
                        }));
        var fleetDialog = roleDialog(window, "Στόλος και τιμοκατάλογοι", fleetPanel);
        fleetDialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                fleetController.close();
            }
        });
        window.onOpenFleet(() -> {
            if (role[0] == Role.ADMIN) {
                fleetController.open();
                fleetDialog.setVisible(true);
            }
        });
        var portOperations = new PortOperationsService(context.daos, context::getCurrentUser, context.config,
                context.weather::isWeatherKnown, context.weather::hasActiveSailingBan,
                (booking, noShows) -> {
                    if (booking.getAgency() != null) {
                        context.agencyRequests.creditNoShowPortFees(booking, noShows);
                    } else {
                        context.bookings.refundNoShowPortFees(booking, noShows);
                    }
                });
        var adminOpsPanel = new AdminOperationsPanel();
        var adminOpsController = new AdminOperationsController(adminOpsPanel,
                new ReportingService(context.daos, context::getCurrentUser),
                new PendingCallService(context.daos, context::getCurrentUser, context.bookings,
                        context.weather, context.notifier, context.simulation),
                portOperations::approveDeparture,
                new TripCancellationService(context.daos, context::getCurrentUser, context.weather,
                        context.agencyRequests));
        var adminOpsDialog = roleDialog(window, "Αναφορές & Εκκρεμότητες", adminOpsPanel);
        adminOpsDialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                adminOpsController.close();
            }
        });
        window.onOpenReports(() -> {
            if (role[0] == Role.ADMIN) {
                adminOpsController.open();
                adminOpsDialog.setVisible(true);
            }
        });
        var portPanel = new PortOperationsPanel();
        var portController = new PortOperationsController(portPanel, portOperations);
        var portDialog = roleDialog(window, "Λειτουργίες λιμένα", portPanel);
        portDialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                portController.close();
            }
        });
        window.onOpenPortOperations(() -> {
            if (role[0] == Role.PORT_STAFF) {
                portController.open();
                portDialog.setVisible(true);
            }
        });
        Runnable closeSimulation = () -> { };
        if (context.simulation != null) {
            var panel = new SimulationPanel(AppContext.DEMO_FROM, AppContext.DEMO_TO);
            var controller = new SimulationController(panel, context.simulation, AppContext.DEMO_FROM,
                    AppContext.DEMO_TO, () -> role[0] == Role.ADMIN);
            var dialog = roleDialog(window, "Ωριαία προσομοίωση", panel);
            dialog.addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosing(WindowEvent event) {
                    controller.close();
                }
            });
            window.onOpenSimulation(() -> {
                if (role[0] == Role.ADMIN) {
                    controller.open();
                    dialog.setVisible(true);
                }
            });
            closeSimulation = () -> {
                controller.close();
                dialog.setVisible(false);
            };
        }
        Runnable hideSimulation = closeSimulation;
        return () -> {
            fleetController.close();
            fleetDialog.setVisible(false);
            adminOpsController.close();
            adminOpsDialog.setVisible(false);
            portController.close();
            portDialog.setVisible(false);
            hideSimulation.run();
        };
    }

    private static JDialog roleDialog(MainWindow window, String title, JPanel content) {
        var dialog = new JDialog(window, title);
        dialog.setContentPane(content);
        dialog.pack();
        dialog.setLocationRelativeTo(window);
        return dialog;
    }

    private static void scheduleExpiry(AppContext context, MainWindow window, BookingController booking,
            MyBookingsController myBookings) {
        var executor = Executors.newSingleThreadScheduledExecutor(task -> {
            var timer = new Thread(task, "booking-expiry");
            timer.setDaemon(true);
            return timer;
        });
        executor.scheduleWithFixedDelay(() -> {
            try {
                var expired = context.bookings.expireOverdueBookings();
                if (!expired.isEmpty()) {
                    SwingUtilities.invokeLater(() -> {
                        if (window.isDisplayable()) {
                            booking.onExpired(expired);
                            myBookings.refreshAfterExpiry(expired);
                        }
                    });
                }
            } catch (BookingException | RuntimeException failure) {
                System.getLogger(TucLinesApp.class.getName()).log(System.Logger.Level.WARNING,
                        "Αποτυχία λήξης κράτησης", failure);
            }
        }, 1, 1, TimeUnit.SECONDS);
        executor.scheduleWithFixedDelay(() -> {
            try {
                context.bookings.retryPendingNoShowRefunds();
                var resolved = context.bookings.reconcileOutstandingCharges();
                if (!resolved.isEmpty()) {
                    SwingUtilities.invokeLater(() -> {
                        if (window.isDisplayable()) {
                            resolved.forEach(booking::onPaymentReconciled);
                            myBookings.refreshAfterExpiry(resolved.stream()
                                    .map(BookingLifecycleService.ReconciledPayment::bookingCode).toList());
                        }
                    });
                }
            } catch (RuntimeException failure) {
                System.getLogger(TucLinesApp.class.getName()).log(System.Logger.Level.WARNING,
                        "Αποτυχία ελέγχου εκκρεμών πληρωμών", failure);
            }
        }, 5, 10, TimeUnit.SECONDS);
        window.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent event) {
                executor.shutdown();
            }
        });
    }
}
