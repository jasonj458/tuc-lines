package gr.tuc.tuclines.controller;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import javax.swing.SwingWorker;

import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.BookingQueryService;
import gr.tuc.tuclines.interfaces.BookingService;
import gr.tuc.tuclines.interfaces.CancellationQuote;
import gr.tuc.tuclines.interfaces.PriceDifference;
import gr.tuc.tuclines.model.booking.Booking;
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
    private CancellationCharge pendingCancellationCharge;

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
        CancellationCharge accepted = pendingCancellationCharge;
        pendingCancellationCharge = null;
        run("Εκτέλεση ακύρωσης…", true,
                () -> {
                    if (accepted != null && accepted.bookingCode().equals(bookingCode)
                            && accepted.tickets().equals(targetTickets)) {
                        return new CancellationResult(bookingService.cancelBooking(bookingCode, targetTickets,
                                accepted.amount()), null);
                    }
                    BigDecimal charge = bookingService.cancellationCharge(bookingCode, targetTickets);
                    if (charge.signum() > 0) {
                        return new CancellationResult(null, new CancellationCharge(bookingCode, targetTickets, charge));
                    }
                    return new CancellationResult(bookingService.cancelBooking(bookingCode, targetTickets, charge), null);
                },
                result -> {
                    if (result.charge() != null) {
                        pendingCancellationCharge = result.charge();
                        view.showCancellationCharge(result.charge().amount());
                        return;
                    }
                    clearModificationState();
                    selectedBookingCode = bookingCode;
                    view.showCancellationResult(result.quote());
                },
                failure -> {
                    view.resetCancellationChargeNotice();
                    showBookingError(failure);
                },
                () -> {
                    view.resetCancellationChargeNotice();
                    view.showError("Η ακύρωση απέτυχε.");
                });
    }

    public void resetCancellationCharge() {
        pendingCancellationCharge = null;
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

    private record CancellationCharge(String bookingCode, List<String> tickets, BigDecimal amount) { }

    private record CancellationResult(CancellationQuote quote, CancellationCharge charge) { }
}
