package gr.tuc.tuclines.controller;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import javax.swing.SwingWorker;

import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.BookingQueryService;
import gr.tuc.tuclines.interfaces.BookingService;
import gr.tuc.tuclines.interfaces.CancellationPreview;
import gr.tuc.tuclines.interfaces.PriceDifference;
import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.PassengerCategory;
import gr.tuc.tuclines.model.booking.Ticket;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.view.MyBookingsPanel;

/**
 * Συνδέει την οθόνη διαχείρισης κρατήσεων (UC-04, UC-03, UC-17, UC-28, UC-18, UC-08)
 * με τα {@link BookingQueryService} και {@link BookingService}.
 */
public final class MyBookingsController {

    private final MyBookingsPanel view;
    private final BookingQueryService queryService;
    private final BookingService bookingService;

    private SwingWorker<?, ?> activeWorker;
    private boolean mutating;
    private boolean closed;
    private Runnable pendingLeave;
    private String selectedBookingCode;
    private String selectedTicketNumber;
    private SeatCategory requestedCategory;
    private PriceDifference pendingDifference;
    private String passengerTicketNumber;
    private PassengerCategory requestedPassengerCategory;
    private String requestedDiscountDoc;
    private PriceDifference pendingPassengerDifference;
    private CancellationPreview pendingCancellation;
    private List<String> pendingCancellationSelection;

    public MyBookingsController(MyBookingsPanel view, BookingQueryService queryService,
            BookingService bookingService) {
        this.view = Objects.requireNonNull(view, "view");
        this.queryService = Objects.requireNonNull(queryService, "queryService");
        this.bookingService = Objects.requireNonNull(bookingService, "bookingService");
    }

    public void open() {
        closed = false;
        refresh();
    }

    public void refreshAfterExpiry() {
        refreshAfterExpiry(List.of());
    }

    public void refreshAfterExpiry(List<String> expiredCodes) {
        if (!view.isShowing()) {
            return;
        }
        if (selectedBookingCode == null) {
            refresh();
        } else if (expiredCodes != null && expiredCodes.contains(selectedBookingCode)) {
            openBooking(selectedBookingCode);
        }
    }

    public boolean isMutating() {
        return activeWorker != null && mutating;
    }

    public void requestLeave(Runnable next) {
        if (next == null) {
            return;
        }
        if (isMutating()) {
            view.showMessage("Αναμονή ολοκλήρωσης ενέργειας…");
            pendingLeave = next;
            return;
        }
        next.run();
    }

    public void refresh() {
        if (activeWorker != null) {
            return;
        }
        run("Φόρτωση κρατήσεων…", false,
                queryService::myBookings,
                bookings -> {
                    clearModificationState();
                    selectedBookingCode = null;
                    String message = bookings.isEmpty() ? "Δεν βρέθηκαν κρατήσεις για τον λογαριασμό." : " ";
                    view.showBookings(bookings, message);
                },
                this::showBookingError,
                () -> view.showError("Αδυναμία φόρτωσης κρατήσεων."));
    }

    public void close() {
        closed = true;
        pendingLeave = null;
        SwingWorker<?, ?> current = activeWorker;
        if (current != null && !mutating) {
            activeWorker = null;
            current.cancel(true);
            view.showMessage(" ");
        }
        selectedBookingCode = null;
        clearModificationState();
        view.clear();
    }

    public void openBooking(String bookingCode) {
        if (activeWorker != null || bookingCode == null || bookingCode.isBlank()) {
            return;
        }
        run("Φόρτωση στοιχείων κράτησης…", false,
                () -> loadDetails(bookingCode),
                details -> {
                    clearModificationState();
                    selectedBookingCode = bookingCode;
                    view.showBookingDetails(details.booking(), details.tickets(), " ");
                },
                this::showBookingError,
                () -> view.showError("Αδυναμία φόρτωσης στοιχείων κράτησης."));
    }

    public void quoteCategoryChange(String ticketNumber, SeatCategory newCategory) {
        if (selectedBookingCode == null || ticketNumber == null || newCategory == null) {
            return;
        }
        String bookingCode = selectedBookingCode;
        run("Υπολογισμός διαφοράς τιμής…",
                () -> bookingService.quoteCategoryChange(bookingCode, ticketNumber, newCategory),
                difference -> {
                    this.selectedTicketNumber = ticketNumber;
                    this.requestedCategory = newCategory;
                    this.pendingDifference = difference;
                    view.showCategoryQuote(difference, "Έλεγξε τη διαφορά τιμής και επιβεβαίωσε την αλλαγή.");
                },
                this::showBookingError,
                () -> view.showError("Ο υπολογισμός διαφοράς απέτυχε."));
    }

    public void confirmCategoryChange() {
        if (pendingDifference == null || selectedBookingCode == null) {
            return;
        }
        PriceDifference accepted = pendingDifference;
        String bookingCode = selectedBookingCode;
        run("Εφαρμογή αλλαγής κατηγορίας…", true,
                () -> {
                    bookingService.changeCategory(accepted);
                    return loadDetails(bookingCode);
                },
                details -> {
                    clearModificationState();
                    selectedBookingCode = bookingCode;
                    view.showBookingDetails(details.booking(), details.tickets(),
                            "Η κατηγορία θέσης ενημερώθηκε.");
                },
                failure -> {
                    if (failure.reason() == BookingException.Reason.PRICE_CHANGED) {
                        pendingDifference = null;
                        view.clearCategoryQuote();
                        requoteAfterPriceChange();
                    } else {
                        showBookingError(failure);
                    }
                },
                () -> view.showError("Η αλλαγή κατηγορίας απέτυχε."));
    }

    public void quotePassengerCategoryChange(String ticketNumber, PassengerCategory newCategory,
            String discountDoc) {
        if (selectedBookingCode == null || ticketNumber == null || newCategory == null) {
            return;
        }
        String bookingCode = selectedBookingCode;
        run("Υπολογισμός διαφοράς κατηγορίας επιβάτη…",
                () -> bookingService.quotePassengerCategoryChange(bookingCode, ticketNumber, newCategory, discountDoc),
                difference -> {
                    this.passengerTicketNumber = ticketNumber;
                    this.requestedPassengerCategory = newCategory;
                    this.requestedDiscountDoc = discountDoc;
                    this.pendingPassengerDifference = difference;
                    view.showPassengerQuote(newCategory, difference,
                            "Έλεγξε τη διαφορά τιμής και επιβεβαίωσε την αλλαγή.");
                },
                this::showBookingError,
                () -> view.showError("Ο υπολογισμός διαφοράς απέτυχε."));
    }

    public void confirmPassengerCategoryChange() {
        if (pendingPassengerDifference == null || selectedBookingCode == null || passengerTicketNumber == null
                || requestedPassengerCategory == null) {
            return;
        }
        PriceDifference accepted = pendingPassengerDifference;
        String bookingCode = selectedBookingCode;
        String ticketNumber = passengerTicketNumber;
        PassengerCategory category = requestedPassengerCategory;
        String discountDoc = requestedDiscountDoc;
        run("Εφαρμογή αλλαγής κατηγορίας επιβάτη…", true,
                () -> {
                    bookingService.changePassengerCategory(bookingCode, ticketNumber, category, discountDoc,
                            accepted.amountDue());
                    return loadDetails(bookingCode);
                },
                details -> {
                    clearModificationState();
                    selectedBookingCode = bookingCode;
                    view.showBookingDetails(details.booking(), details.tickets(),
                            "Η κατηγορία επιβάτη ενημερώθηκε.");
                },
                failure -> {
                    if (failure.reason() == BookingException.Reason.PRICE_CHANGED) {
                        pendingPassengerDifference = null;
                        view.clearPassengerQuote();
                        quotePassengerCategoryChange(ticketNumber, category, discountDoc);
                    } else {
                        showBookingError(failure);
                    }
                },
                () -> view.showError("Η αλλαγή κατηγορίας επιβάτη απέτυχε."));
    }

    public void confirmRename(String ticketNumber, String newFullName) {
        if (selectedBookingCode == null || ticketNumber == null) {
            return;
        }
        if (newFullName == null || newFullName.isBlank()) {
            view.showError("Συμπλήρωσε το νέο ονοματεπώνυμο.");
            return;
        }
        String bookingCode = selectedBookingCode;
        String cleaned = newFullName.strip();
        run("Ενημέρωση ονόματος…", true,
                () -> {
                    bookingService.renamePassenger(bookingCode, ticketNumber, cleaned);
                    return loadDetails(bookingCode);
                },
                details -> {
                    clearModificationState();
                    selectedBookingCode = bookingCode;
                    view.showBookingDetails(details.booking(), details.tickets(),
                            "Το όνομα επιβάτη διορθώθηκε χωρίς χρέωση.");
                },
                this::showBookingError,
                () -> view.showError("Η διόρθωση ονόματος απέτυχε."));
    }

    public void confirmCancellation(boolean cancelAll, List<String> selectedTicketNumbers) {
        if (activeWorker != null || selectedBookingCode == null) {
            return;
        }
        if (!cancelAll && (selectedTicketNumbers == null || selectedTicketNumbers.isEmpty())) {
            view.showError("Επίλεξε τουλάχιστον ένα εισιτήριο προς ακύρωση.");
            return;
        }
        String bookingCode = selectedBookingCode;
        List<String> targetTickets = cancelAll ? List.of() : List.copyOf(selectedTicketNumbers);
        if (pendingCancellation == null || !targetTickets.equals(pendingCancellationSelection)) {
            run("Υπολογισμός ακύρωσης…", false,
                    () -> bookingService.previewCancellation(bookingCode, targetTickets),
                    preview -> {
                        pendingCancellation = preview;
                        pendingCancellationSelection = targetTickets;
                        view.showCancellationPreview(preview);
                    }, this::showBookingError, () -> view.showError("Η προεπισκόπηση απέτυχε."));
            return;
        }

        CancellationPreview accepted = pendingCancellation;
        resetCancellationCharge();
        run("Εκτέλεση ακύρωσης…", true,
                () -> bookingService.cancelBooking(bookingCode, targetTickets, accepted),
                result -> {
                    clearModificationState();
                    selectedBookingCode = bookingCode;
                    view.showCancellationResult(result);
                }, failure -> {
                    view.resetCancellationChargeNotice();
                    showBookingError(failure);
                }, () -> {
                    view.resetCancellationChargeNotice();
                    view.showError("Η ακύρωση απέτυχε.");
                });
    }

    public void resetCancellationCharge() {
        pendingCancellation = null;
        pendingCancellationSelection = null;
    }

    private void requoteAfterPriceChange() {
        if (selectedBookingCode == null || selectedTicketNumber == null || requestedCategory == null) {
            view.showError("Αδυναμία επανυπολογισμού διαφοράς τιμής.");
            return;
        }
        String bookingCode = selectedBookingCode;
        String ticketNumber = selectedTicketNumber;
        SeatCategory category = requestedCategory;
        run("Ενημέρωση νέας διαφοράς τιμής…", false,
                () -> bookingService.quoteCategoryChange(bookingCode, ticketNumber, category),
                freshQuote -> {
                    this.pendingDifference = freshQuote;
                    view.showCategoryQuote(freshQuote,
                            "Η διαφορά τιμής άλλαξε. Επιβεβαίωσε τη νέα προσφορά για να ολοκληρωθεί η αλλαγή.");
                },
                this::showBookingError,
                () -> view.showError("Αδυναμία επανυπολογισμού διαφοράς."));
    }

    private BookingDetails loadDetails(String bookingCode) throws BookingException {
        Booking booking = queryService.myBookings().stream()
                .filter(b -> bookingCode.equals(b.getBookingCode()))
                .findFirst()
                .orElseThrow(() -> new BookingException("Η κράτηση " + bookingCode + " δεν βρέθηκε.",
                        BookingException.Reason.BOOKING_NOT_FOUND));
        List<Ticket> tickets = queryService.myTickets(bookingCode);
        return new BookingDetails(booking, tickets);
    }

    private void clearModificationState() {
        selectedTicketNumber = null;
        requestedCategory = null;
        pendingDifference = null;
        passengerTicketNumber = null;
        requestedPassengerCategory = null;
        requestedDiscountDoc = null;
        pendingPassengerDifference = null;
        resetCancellationCharge();
    }

    private void showBookingError(BookingException failure) {
        view.showError(failure.getMessage());
    }

    private <T> void run(String progress, Callable<T> operation,
            Consumer<T> success, Consumer<BookingException> bookingFailure, Runnable unexpectedFailure) {
        run(progress, false, operation, success, bookingFailure, unexpectedFailure);
    }

    private <T> void run(String progress, boolean mutatingOperation, Callable<T> operation,
            Consumer<T> success, Consumer<BookingException> bookingFailure, Runnable unexpectedFailure) {
        if (activeWorker != null) {
            return;
        }
        this.mutating = mutatingOperation;
        view.showBusy(progress);
        SwingWorker<T, Void> worker = new SwingWorker<>() {
            @Override
            protected T doInBackground() throws Exception {
                return operation.call();
            }

            @Override
            protected void done() {
                if (activeWorker != this) {
                    return;
                }
                activeWorker = null;
                mutating = false;
                if (isCancelled() || closed) {
                    if (pendingLeave != null) {
                        Runnable next = pendingLeave;
                        pendingLeave = null;
                        next.run();
                    }
                    return;
                }
                try {
                    success.accept(get());
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    unexpectedFailure.run();
                } catch (ExecutionException failed) {
                    if (failed.getCause() instanceof BookingException be) {
                        bookingFailure.accept(be);
                    } else {
                        unexpectedFailure.run();
                    }
                }
                if (pendingLeave != null) {
                    Runnable next = pendingLeave;
                    pendingLeave = null;
                    next.run();
                }
            }
        };
        activeWorker = worker;
        worker.execute();
    }

    private record BookingDetails(Booking booking, List<Ticket> tickets) {
    }


}
