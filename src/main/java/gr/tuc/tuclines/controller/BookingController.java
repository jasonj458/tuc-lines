package gr.tuc.tuclines.controller;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import javax.swing.SwingWorker;

import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.BookingRequest;
import gr.tuc.tuclines.interfaces.BookingService;
import gr.tuc.tuclines.interfaces.InventoryService;
import gr.tuc.tuclines.interfaces.PassengerRequest;
import gr.tuc.tuclines.interfaces.PaymentRequest;
import gr.tuc.tuclines.interfaces.PendingBooking;
import gr.tuc.tuclines.interfaces.VehicleRequest;
import gr.tuc.tuclines.model.users.PaymentMethodType;
import gr.tuc.tuclines.view.BookingPanel;
import gr.tuc.tuclines.view.TripSearchPanel;

/** Συνδέει τη φόρμα και την πληρωμή με το συμβόλαιο κρατήσεων. */
public final class BookingController {
    @FunctionalInterface
    public interface PendingReleaser {
        void release(String bookingCode, String holdId) throws BookingException;
    }

    private final BookingPanel view;
    private final BookingService bookings;
    private final PendingReleaser pendingReleaser;
    private final Function<String, String> routeCode;
    private final Supplier<String> customerSupplier;
    private TripSearchPanel.Selection trip;
    private PendingBooking pending;
    private String unresolvedBookingCode;
    private Function<String, TripSearchPanel.Selection> resumedSelectionMapper;
    private Consumer<String> resumedFailureHandler;
    private int revision;
    private SwingWorker<?, ?> activeWorker;
    private boolean busy;
    private volatile boolean confirmInFlight;
    private Runnable pendingBack;
    private final List<String> pendingExpiredCodes = new java.util.ArrayList<>();

    public BookingController(BookingPanel view, BookingService bookings,
            Function<String, String> routeCode, String customer) {
        this(view, bookings, (PendingReleaser) null, routeCode, customer);
    }

    public BookingController(BookingPanel view, BookingService bookings, InventoryService inventory,
            Function<String, String> routeCode, String customer) {
        this(view, bookings,
                inventory == null ? null : (bookingCode, holdId) -> {
                    if (holdId != null) {
                        inventory.release(holdId);
                    }
                },
                routeCode, customer);
    }

    public BookingController(BookingPanel view, BookingService bookings, PendingReleaser pendingReleaser,
            Function<String, String> routeCode, String customer) {
        this(view, bookings, pendingReleaser, routeCode, () -> customer, true);
    }

    private BookingController(BookingPanel view, BookingService bookings, PendingReleaser pendingReleaser,
            Function<String, String> routeCode, Supplier<String> customerSupplier, boolean internal) {
        this.view = Objects.requireNonNull(view, "view");
        this.bookings = Objects.requireNonNull(bookings, "bookings");
        this.pendingReleaser = pendingReleaser;
        this.routeCode = Objects.requireNonNull(routeCode, "routeCode");
        this.customerSupplier = Objects.requireNonNull(customerSupplier, "customerSupplier");
    }

    /** Δημιουργεί controller με δυναμικό αναγνωριστικό συνδεδεμένου πελάτη. */
    public static BookingController withCustomerSupplier(BookingPanel view, BookingService bookings,
            PendingReleaser pendingReleaser, Function<String, String> routeCode, Supplier<String> customerSupplier) {
        return new BookingController(view, bookings, pendingReleaser, routeCode, customerSupplier, true);
    }

    public void resetSession() {
        revision++;
        unresolvedBookingCode = null;
        resumedSelectionMapper = null;
        resumedFailureHandler = null;
        pending = null;
        trip = null;
        pendingBack = null;
        pendingExpiredCodes.clear();
        SwingWorker<?, ?> worker = activeWorker;
        activeWorker = null;
        if (worker != null && !confirmInFlight) {
            worker.cancel(true);
        }
        busy = false;
    }

    public void open(TripSearchPanel.Selection selection) {
        if (busy || pending != null || confirmInFlight) {
            throw new IllegalStateException("The current booking is still active");
        }
        unresolvedBookingCode = null;
        resumedSelectionMapper = null;
        resumedFailureHandler = null;
        trip = selection;
        view.open(selection);
    }

    public void resume(String code, Function<String, TripSearchPanel.Selection> selection) {
        resume(code, selection, null);
    }

    public void resume(String code, Function<String, TripSearchPanel.Selection> selection,
            Consumer<String> onResumeFailure) {
        if (busy || pending != null || confirmInFlight) {
            if (confirmInFlight && onResumeFailure != null) {
                onResumeFailure.accept("Αναμονή ολοκλήρωσης προηγούμενης πληρωμής…");
            }
            return;
        }
        trip = null;
        view.clearForResume();
        String customer = customerSupplier.get();
        run("Ανάκτηση προσωρινής κράτησης…", () -> bookings.resumePending(code, customer), restored -> {
            trip = selection.apply(restored.hold().tripCode());
            view.open(trip);
            pending = restored;
            view.showQuote(restored);
        }, failure -> {
            if (failure.reason() == BookingException.Reason.PAYMENT_UNRESOLVED) {
                unresolvedBookingCode = code;
                resumedSelectionMapper = selection;
                resumedFailureHandler = onResumeFailure;
                trip = null;
                pending = null;
                view.showPaymentUnresolved();
                view.showMessage(failure.getMessage());
                return;
            }
            if (onResumeFailure != null) {
                onResumeFailure.accept(failure.getMessage());
            } else {
                showFailure(failure);
            }
        }, () -> {
            if (onResumeFailure != null) {
                onResumeFailure.accept("Η ανάκτηση της κράτησης απέτυχε.");
            } else {
                showUnexpectedFailure();
            }
        });
    }

    public void reserve(List<PassengerRequest> passengers, List<VehicleRequest> vehicles) {
        reserve(passengers, vehicles, null);
    }

    public void reserve(List<PassengerRequest> passengers, List<VehicleRequest> vehicles, String promoCode) {
        if (busy || pending != null || trip == null || confirmInFlight) {
            if (confirmInFlight) {
                view.showMessage("Αναμονή ολοκλήρωσης προηγούμενης πληρωμής…");
            }
            return;
        }
        String currentCustomer = customerSupplier == null ? null : customerSupplier.get();
        if (currentCustomer == null || currentCustomer.isBlank()) {
            view.showMessage("Πρέπει να συνδεθείτε ως πελάτης για να ολοκληρώσετε κράτηση.");
            return;
        }
        var selection = trip;
        run("Δέσμευση θέσεων…",
                () -> bookings.createBooking(new BookingRequest(selection.tripCode(),
                        routeCode.apply(selection.tripCode()), selection.departureDate(), currentCustomer,
                        passengers, vehicles, promoCode)),
                booking -> {
                    pending = booking;
                    view.showQuote(booking);
                },
                this::showFailure, this::showUnexpectedFailure);
    }

    public void confirm(PaymentMethodType method) {
        if (busy || pending == null || confirmInFlight) {
            return;
        }
        var booking = pending;
        var payment = new PaymentRequest(booking.bookingCode(), booking.quote().totalAmount(), method);
        String progress = method == PaymentMethodType.IRIS
                ? "Αναμονή έγκρισης πληρωμής IRIS στην τράπεζα…"
                : "Επιβεβαίωση πληρωμής…";
        confirmInFlight = true;
        run(progress,
                () -> {
                    try {
                        return bookings.confirmBooking(booking.bookingCode(), payment);
                    } finally {
                        confirmInFlight = false;
                    }
                },
                confirmation -> {
                    pending = null;
                    unresolvedBookingCode = null;
                    view.showIssued(confirmation);
                },
                this::handlePaymentFailure, this::markPaymentUnresolved);
    }

    public void reconcile() {
        if (busy || unresolvedBookingCode == null) {
            return;
        }
        String code = unresolvedBookingCode;
        run("Έλεγχος συναλλαγής με τον πάροχο…",
                () -> bookings.reconcileBookingPayment(code),
                confirmation -> {
                    unresolvedBookingCode = null;
                    if (confirmation.isPresent()) {
                        pending = null;
                        resumedSelectionMapper = null;
                        resumedFailureHandler = null;
                        view.showIssued(confirmation.get());
                    } else if (pending != null && gr.tuc.tuclines.simulation.SystemClock.getInstance().now()
                            .isAfter(pending.hold().expiresAt())) {
                        pending = null;
                        view.showForm("Ο έλεγχος ολοκληρώθηκε και η δέσμευση έχει λήξει.");
                    } else if (pending == null) {
                        if (resumedSelectionMapper != null) {
                            var mapper = resumedSelectionMapper;
                            var handler = resumedFailureHandler;
                            resumedSelectionMapper = null;
                            resumedFailureHandler = null;
                            resume(code, mapper, handler);
                        } else {
                            view.showForm("Ο έλεγχος ολοκληρώθηκε. Ανοίξτε ξανά την κράτηση από «Οι κρατήσεις μου» για πληρωμή.");
                        }
                    } else {
                        view.showReconciledForRetry();
                    }
                },
                this::showFailure,
                this::showUnexpectedFailure);
    }

    public void onPaymentReconciled(gr.tuc.tuclines.service.BookingLifecycleService.ReconciledPayment result) {
        if (busy || !result.bookingCode().equals(unresolvedBookingCode)) {
            return;
        }
        String code = unresolvedBookingCode;
        unresolvedBookingCode = null;
        if (result.confirmation().isPresent()) {
            pending = null;
            resumedSelectionMapper = null;
            resumedFailureHandler = null;
            view.showIssued(result.confirmation().get());
        } else if (result.expired()) {
            pending = null;
            resumedSelectionMapper = null;
            resumedFailureHandler = null;
            view.showForm("Ο έλεγχος ολοκληρώθηκε και η δέσμευση έχει λήξει.");
        } else if (pending == null) {
            if (resumedSelectionMapper != null) {
                var mapper = resumedSelectionMapper;
                var handler = resumedFailureHandler;
                resumedSelectionMapper = null;
                resumedFailureHandler = null;
                resume(code, mapper, handler);
            } else {
                view.showForm("Ο έλεγχος ολοκληρώθηκε. Ανοίξτε ξανά την κράτηση από «Οι κρατήσεις μου» για πληρωμή.");
            }
        } else {
            view.showReconciledForRetry();
        }
    }

    public void back(Consumer<TripSearchPanel.Selection> returnToResults) {
        if (busy) {
            pendingBack = () -> back(returnToResults);
            return;
        }
        if (pending == null || unresolvedBookingCode != null) {
            unresolvedBookingCode = null;
            resumedSelectionMapper = null;
            resumedFailureHandler = null;
            pending = null;
            view.showMessage(" ");
            returnToResults.accept(trip);
            return;
        }
        String code = pending.bookingCode();
        String holdId = pending.hold() != null ? pending.hold().holdId() : null;
        Runnable leave = () -> {
            unresolvedBookingCode = null;
            resumedSelectionMapper = null;
            resumedFailureHandler = null;
            pending = null;
            view.showMessage(" ");
            returnToResults.accept(trip);
        };
        run("Αποδέσμευση θέσεων…", () -> {
            if (pendingReleaser != null) {
                pendingReleaser.release(code, holdId);
                return null;
            }
            return bookings.cancelBooking(code, List.of());
        },
                ignored -> leave.run(),
                failure -> {
                    switch (failure.reason()) {
                        case HOLD_EXPIRED, HOLD_NOT_FOUND, BOOKING_NOT_FOUND, PAYMENT_UNRESOLVED -> leave.run();
                        default -> showFailure(failure);
                    }
                },
                this::showUnexpectedFailure);
    }

    public void onExpired(List<String> codes) {
        if (codes == null || codes.isEmpty()) {
            return;
        }
        if (busy) {
            pendingExpiredCodes.addAll(codes);
            return;
        }
        if (pending != null && codes.contains(pending.bookingCode())) {
            pending = null;
            view.showForm("Η δέσμευση έληξε. Δέσμευσε ξανά τις θέσεις.");
        }
    }

    private void handlePaymentFailure(BookingException failure) {
        switch (failure.reason()) {
            case HOLD_EXPIRED, HOLD_NOT_FOUND, BOOKING_NOT_FOUND -> {
                pending = null;
                view.showForm("Η δέσμευση δεν ισχύει πλέον. Δέσμευσε ξανά τις θέσεις.");
            }
            case PAYMENT_UNRESOLVED -> markPaymentUnresolved();
            case ALREADY_ISSUED -> {
                pending = null;
                view.showAlreadyIssued();
            }
            case PAYMENT_FAILED -> view.showMessage(failure.getMessage() != null && !failure.getMessage().isBlank()
                    ? failure.getMessage() + " Μπορείς να δοκιμάσεις ξανά."
                    : "Η πληρωμή απορρίφθηκε. Μπορείς να δοκιμάσεις ξανά.");
            default -> showFailure(failure);
        }
    }

    private void showFailure(BookingException failure) {
        if (failure.reason() == BookingException.Reason.NO_AVAILABILITY) {
            view.showMessage("Δεν επαρκούν οι θέσεις ή οι θέσεις γκαράζ για αυτή την κράτηση.");
        } else {
            view.showMessage(failure.getMessage());
        }
    }

    private void markPaymentUnresolved() {
        if (pending != null) {
            unresolvedBookingCode = pending.bookingCode();
        }
        view.showPaymentUnresolved();
    }

    private void showUnexpectedFailure() {
        view.showMessage("Η ενέργεια απέτυχε. Δοκίμασε ξανά.");
    }

    private <T> void run(String progress, Callable<T> operation,
            Consumer<T> success, Consumer<BookingException> failure, Runnable unexpectedFailure) {
        int requestRevision = ++revision;
        busy = true;
        view.showBusy(progress);
        SwingWorker<T, Void> worker = new SwingWorker<>() {
            @Override
            protected T doInBackground() throws Exception {
                return operation.call();
            }

            @Override
            protected void done() {
                if (activeWorker == this) {
                    activeWorker = null;
                }
                if (requestRevision != revision || isCancelled()) {
                    busy = false;
                    return;
                }
                busy = false;
                try {
                    success.accept(get());
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    unexpectedFailure.run();
                } catch (ExecutionException failed) {
                    if (failed.getCause() instanceof BookingException bookingFailure) {
                        failure.accept(bookingFailure);
                    } else {
                        unexpectedFailure.run();
                    }
                } catch (RuntimeException unexpected) {
                    unexpectedFailure.run();
                }
                if (!pendingExpiredCodes.isEmpty()) {
                    var expired = List.copyOf(pendingExpiredCodes);
                    pendingExpiredCodes.clear();
                    onExpired(expired);
                }
                if (pendingBack != null) {
                    Runnable next = pendingBack;
                    pendingBack = null;
                    next.run();
                }
            }
        };
        activeWorker = worker;
        worker.execute();
    }
}
