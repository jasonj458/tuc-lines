package gr.tuc.tuclines.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

import gr.tuc.tuclines.interfaces.DAOFactory;
import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.BookingStatus;
import gr.tuc.tuclines.model.booking.PassengerCategory;
import gr.tuc.tuclines.model.booking.PassengerTicket;
import gr.tuc.tuclines.model.booking.Payment;
import gr.tuc.tuclines.model.booking.Ticket;
import gr.tuc.tuclines.model.booking.TicketStatus;
import gr.tuc.tuclines.model.booking.VehicleTicket;
import gr.tuc.tuclines.model.booking.TransactionStatus;
import gr.tuc.tuclines.model.booking.TransactionType;
import gr.tuc.tuclines.model.network.ShipSeatCapacity;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.users.Admin;
import gr.tuc.tuclines.model.users.Agency;

/** Αναφορές πωλήσεων, πληρότητας, πληρωμών/επιστροφών και καρτελών πρακτορείων (FR-41). */
public final class ReportingService {

    public record TripReportRow(String tripCode, String routeCode, String departure, String status,
            int issuedTickets, int capacity, double occupancyPct, BigDecimal revenue) { }

    public record PaymentSummaryRow(String channel, BigDecimal charges, BigDecimal refunds,
            BigDecimal net, int unresolvedCount) { }

    public record AgencyLedgerRow(String agencyCode, String name, BigDecimal commissionPct,
            BigDecimal creditLimit, BigDecimal currentDebt, BigDecimal availableCredit, int activeBookings) { }

    public record Filter(LocalDate from, LocalDate to, String tripCode) {
        public Filter {
            if (from != null && to != null && from.isAfter(to)) {
                throw new IllegalArgumentException("Η αρχική ημερομηνία πρέπει να προηγείται της τελικής.");
            }
            tripCode = tripCode == null ? "" : tripCode.strip();
        }

        boolean includes(LocalDateTime timestamp) {
            if (timestamp == null) {
                return from == null && to == null;
            }
            LocalDate day = timestamp.toLocalDate();
            return (from == null || !day.isBefore(from)) && (to == null || !day.isAfter(to));
        }

        boolean includes(Trip trip) {
            return tripCode.isEmpty() || tripCode.equalsIgnoreCase(trip.getTripCode());
        }
    }

    public record LedgerRow(String id, LocalDateTime time, String trip, String booking, String provider,
            TransactionType type, BigDecimal amount, TransactionStatus status, String reason) { }

    public record RefundRow(String reason, long count, BigDecimal amount) { }

    public record PromoRow(String code, long bookings) { }

    public record SalesRow(String channel, String category, long tickets, BigDecimal amount) { }

    public record WalletRow(String agency, LocalDateTime time, String booking, String reference, String operation,
            BigDecimal amount, BigDecimal debtAfter) { }

    public record ReportBundle(List<TripReportRow> trips, List<PaymentSummaryRow> payments,
            List<AgencyLedgerRow> agencies, List<LedgerRow> ledger, List<RefundRow> refunds,
            List<PromoRow> promos, List<SalesRow> sales, List<WalletRow> wallet) { }

    private final DAOFactory daos;
    private final Supplier<String> session;

    public ReportingService(DAOFactory daos, Supplier<String> session) {
        this.daos = Objects.requireNonNull(daos, "daos");
        this.session = Objects.requireNonNull(session, "session");
    }

    public synchronized ReportBundle generate() {
        return generate(new Filter(null, null, null));
    }

    public synchronized ReportBundle generate(Filter filter) {
        requireAdmin();
        List<Booking> byTrip = daos.getBookingDAO().findAll().stream()
                .filter(booking -> filter.includes(booking.getTrip())).toList();
        List<Booking> sales = byTrip.stream().filter(booking -> filter.includes(booking.getCreatedAt()))
                .filter(ReportingService::wasIssued).toList();
        List<LedgerRow> ledger = ledger(byTrip, filter);
        return new ReportBundle(tripReports(byTrip.stream().filter(ReportingService::wasIssued).toList(), filter), paymentReports(ledger), agencyReports(sales),
                ledger, refundReports(ledger), promoReports(sales), salesReports(sales), walletReports(filter));
    }

    public void export(Path destination, List<List<String>> rows, boolean replace) throws IOException {
        requireAdmin();
        List<String> lines = rows.stream().map(row -> row.stream().map(ReportingService::csvField)
                .collect(java.util.stream.Collectors.joining(","))).toList();
        var mode = replace ? java.nio.file.StandardOpenOption.TRUNCATE_EXISTING
                : java.nio.file.StandardOpenOption.CREATE_NEW;
        Files.write(destination, lines, StandardCharsets.UTF_8, mode, java.nio.file.StandardOpenOption.WRITE);
    }

    private static String csvField(String value) {
        String stripped = value.stripLeading();
        if (!stripped.isEmpty() && "=+@-".indexOf(stripped.charAt(0)) >= 0
                && !(stripped.startsWith("-") && stripped.substring(1).matches("[0-9.,]+(?:[\\s\\p{Zs}]*€)?"))) {
            value = "'" + value;
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    private static boolean wasIssued(Booking booking) {
        return booking.getStatus() == BookingStatus.CONFIRMED || booking.getStatus() == BookingStatus.COMPLETED
                || booking.getPayments().stream().anyMatch(payment -> payment.getTransactionType() == TransactionType.CHARGE
                        && payment.getStatus() == TransactionStatus.SUCCEEDED)
                || (booking.getAgency() != null && booking.getStatus() == BookingStatus.CANCELLED
                        && !booking.getTickets().isEmpty());
    }

    private List<TripReportRow> tripReports(List<Booking> allBookings, Filter filter) {
        List<TripReportRow> rows = new ArrayList<>();
        for (Trip trip : daos.getTripDAO().findAll()) {
            if (!filter.includes(trip) || !filter.includes(trip.getDepartureDateTime())) {
                continue;
            }
            int capacity = trip.getShip().getSeatCapacities().stream()
                    .mapToInt(c -> c.getTotalSeats() * TariffPricingService.cabinBerths(c.getSeatCategory()))
                    .sum();
            int issued = 0;
            BigDecimal revenue = BigDecimal.ZERO;
            for (Booking b : allBookings) {
                if (!b.getTrip().equals(trip) || b.getStatus() == BookingStatus.EXPIRED) {
                    continue;
                }
                for (Ticket t : b.getTickets()) {
                    if (t.getStatus() != TicketStatus.CANCELLED) {
                        revenue = revenue.add(t.getFinalPrice());
                        if (t instanceof PassengerTicket p && p.getPassengerCategory() != PassengerCategory.INFANT) {
                            issued++;
                        }
                    }
                }
            }
            double pct = capacity <= 0 ? 0.0
                    : BigDecimal.valueOf(issued * 100.0 / capacity)
                            .setScale(1, RoundingMode.HALF_UP).doubleValue();
            rows.add(new TripReportRow(trip.getTripCode(), trip.getRoute().getRouteCode(),
                    trip.getDepartureDateTime().toString(), trip.getStatus().name(),
                    issued, capacity, pct, revenue.setScale(2, RoundingMode.HALF_UP)));
        }
        return rows;
    }

    private static List<LedgerRow> ledger(List<Booking> bookings, Filter filter) {
        List<LedgerRow> rows = new ArrayList<>();
        for (Booking booking : bookings) {
            for (Payment payment : booking.getPayments()) {
                if (filter.includes(payment.getTimestamp())) {
                    rows.add(new LedgerRow(payment.getTransactionId(), payment.getTimestamp(),
                            booking.getTrip().getTripCode(), booking.getBookingCode(),
                            payment.getGatewayName(), payment.getTransactionType(), payment.getAmount(),
                            payment.getStatus(), payment.getReason()));
                }
            }
        }
        rows.sort(Comparator.comparing(LedgerRow::time).thenComparing(LedgerRow::id));
        return rows;
    }

    private List<PaymentSummaryRow> paymentReports(List<LedgerRow> ledger) {
        Map<String, BigDecimal[]> totals = new LinkedHashMap<>();
        Map<String, Integer> unresolved = new LinkedHashMap<>();
        for (LedgerRow payment : ledger) {
            String key = payment.provider() == null || payment.provider().isBlank()
                    ? "Απευθείας / Προεπιλογή" : payment.provider();
            BigDecimal[] bucket = totals.computeIfAbsent(key,
                    ignored -> new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
            if (payment.status() == TransactionStatus.SUCCEEDED) {
                if (payment.type() == TransactionType.CHARGE) {
                    bucket[0] = bucket[0].add(payment.amount());
                } else if (payment.type() == TransactionType.REFUND || payment.type() == TransactionType.REVERSAL) {
                    bucket[1] = bucket[1].add(payment.amount());
                }
            } else if (payment.status() == TransactionStatus.PENDING) {
                unresolved.merge(key, 1, Integer::sum);
            }
        }
        List<PaymentSummaryRow> rows = new ArrayList<>();
        totals.forEach((channel, vals) -> {
            BigDecimal charges = vals[0].setScale(2, RoundingMode.HALF_UP);
            BigDecimal refunds = vals[1].setScale(2, RoundingMode.HALF_UP);
            rows.add(new PaymentSummaryRow(channel, charges, refunds, charges.subtract(refunds),
                    unresolved.getOrDefault(channel, 0)));
        });
        return rows;
    }

    private static List<RefundRow> refundReports(List<LedgerRow> ledger) {
        Map<String, RefundRow> totals = new LinkedHashMap<>();
        for (LedgerRow payment : ledger) {
            if (payment.status() == TransactionStatus.SUCCEEDED
                    && (payment.type() == TransactionType.REFUND || payment.type() == TransactionType.REVERSAL)) {
                String reason = payment.reason() == null ? "Χωρίς αιτιολογία" : payment.reason();
                totals.merge(reason, new RefundRow(reason, 1, payment.amount()),
                        (a, b) -> new RefundRow(reason, a.count() + b.count(), a.amount().add(b.amount())));
            }
        }
        return List.copyOf(totals.values());
    }

    private static List<PromoRow> promoReports(List<Booking> sales) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (Booking booking : sales) {
            if (booking.getPromoCode() != null) {
                counts.merge(booking.getPromoCode().getRuleId(), 1L, Long::sum);
            }
        }
        return counts.entrySet().stream().map(entry -> new PromoRow(entry.getKey(), entry.getValue())).toList();
    }

    private static List<SalesRow> salesReports(List<Booking> bookings) {
        record Category(String channel, String label) { }
        Map<Category, SalesRow> sales = new LinkedHashMap<>();
        for (Booking booking : bookings) {
            String channel = booking.getAgency() == null ? "Απευθείας" : "Πρακτορείο";
            for (Ticket ticket : booking.getTickets()) {
                if (ticket.getStatus() == TicketStatus.CANCELLED) {
                    continue;
                }
                String label = ticket instanceof PassengerTicket passenger
                        ? passenger.getSeatCategory().name() : ((VehicleTicket) ticket).getVehicleCategory().name();
                Category category = new Category(channel, label);
                sales.merge(category, new SalesRow(channel, label, 1, ticket.getFinalPrice()),
                        (a, b) -> new SalesRow(channel, label, a.tickets() + b.tickets(), a.amount().add(b.amount())));
            }
        }
        return List.copyOf(sales.values());
    }

    private List<WalletRow> walletReports(Filter filter) {
        var requests = daos.getAgencyRequestDAO();
        List<WalletRow> rows = new ArrayList<>();
        var archivedIds = new java.util.HashSet<String>();
        for (var movement : requests.walletHistory()) {
            archivedIds.add(movement.intentId());
            if (!filter.includes(movement.receivedAt())) {
                continue;
            }
            if (!filter.tripCode().isEmpty()) {
                var booking = movement.bookingCode() == null ? null
                        : daos.getBookingDAO().findById(movement.bookingCode()).orElse(null);
                if (booking == null || !filter.includes(booking.getTrip())) {
                    continue;
                }
            }
            rows.add(new WalletRow(movement.agencyCode(), movement.receivedAt(), movement.bookingCode(),
                    movement.intentId(), movement.kind(), movement.walletAfter().subtract(movement.walletBefore()),
                    movement.walletAfter()));
        }
        for (var request : requests.findAll()) {
            if (archivedIds.contains(request.getRequestId())) {
                continue;
            }
            var result = requests.findResult(request.getRequestId()).orElse(null);
            if (request.getAgency() == null || result == null || result.netAmount() == null
                    || result.processedAt() == null || !filter.includes(result.processedAt())) {
                continue;
            }
            if (!filter.tripCode().isEmpty() && (request.getBooking() == null
                    || !filter.includes(request.getBooking().getTrip()))) {
                continue;
            }
            rows.add(new WalletRow(request.getAgency().getAgencyCode(), result.processedAt(), result.bookingCode(),
                    request.getRequestId(), request.getRequestType().name(), result.netAmount(), result.walletBalance()));
        }
        rows.sort(Comparator.comparing(WalletRow::time, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(WalletRow::reference));
        return rows;
    }

    private List<AgencyLedgerRow> agencyReports(List<Booking> allBookings) {
        List<AgencyLedgerRow> rows = new ArrayList<>();
        for (Agency agency : daos.getAgencyDAO().findAll()) {
            BigDecimal limit = agency.getWallet().getCreditLimit() == null
                    ? BigDecimal.ZERO : agency.getWallet().getCreditLimit();
            BigDecimal debt = agency.getWallet().getCurrentDebt() == null
                    ? BigDecimal.ZERO : agency.getWallet().getCurrentDebt();
            int active = (int) allBookings.stream()
                    .filter(b -> agency.equals(b.getAgency()) && b.getStatus() == BookingStatus.CONFIRMED)
                    .count();
            rows.add(new AgencyLedgerRow(agency.getAgencyCode(), agency.getName(),
                    agency.getCommissionRate(), limit, debt, limit.subtract(debt), active));
        }
        return rows;
    }

    private void requireAdmin() {
        String user = session.get();
        if (user == null || !(daos.getUserDAO().findById(user).orElse(null) instanceof Admin)) {
            throw new IllegalStateException("Απαιτείται σύνδεση διαχειριστή.");
        }
    }
}
