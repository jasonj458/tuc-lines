package gr.tuc.tuclines.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

import gr.tuc.tuclines.interfaces.DAOFactory;
import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.BookingStatus;
import gr.tuc.tuclines.model.booking.PassengerTicket;
import gr.tuc.tuclines.model.booking.Payment;
import gr.tuc.tuclines.model.booking.Ticket;
import gr.tuc.tuclines.model.booking.TicketStatus;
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

    public record ReportBundle(List<TripReportRow> trips, List<PaymentSummaryRow> payments,
            List<AgencyLedgerRow> agencies) { }

    private final DAOFactory daos;
    private final Supplier<String> session;

    public ReportingService(DAOFactory daos, Supplier<String> session) {
        this.daos = Objects.requireNonNull(daos, "daos");
        this.session = Objects.requireNonNull(session, "session");
    }

    public synchronized ReportBundle generate() {
        requireAdmin();
        List<Booking> allBookings = daos.getBookingDAO().findAll();
        return new ReportBundle(tripReports(allBookings), paymentReports(allBookings), agencyReports(allBookings));
    }

    private List<TripReportRow> tripReports(List<Booking> allBookings) {
        List<TripReportRow> rows = new ArrayList<>();
        for (Trip trip : daos.getTripDAO().findAll()) {
            int capacity = trip.getShip().getSeatCapacities().stream()
                    .mapToInt(ShipSeatCapacity::getTotalSeats)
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
                        if (t instanceof PassengerTicket) {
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

    private List<PaymentSummaryRow> paymentReports(List<Booking> allBookings) {
        Map<String, BigDecimal[]> totals = new LinkedHashMap<>();
        Map<String, Integer> unresolved = new LinkedHashMap<>();
        for (Booking b : allBookings) {
            for (Payment p : b.getPayments()) {
                String key = p.getGatewayName() == null || p.getGatewayName().isBlank()
                        ? "Απευθείας / Προεπιλογή" : p.getGatewayName();
                BigDecimal[] bucket = totals.computeIfAbsent(key,
                        ignored -> new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
                if (p.getStatus() == TransactionStatus.SUCCEEDED) {
                    if (p.getTransactionType() == TransactionType.CHARGE) {
                        bucket[0] = bucket[0].add(p.getAmount());
                    } else if (p.getTransactionType() == TransactionType.REFUND) {
                        bucket[1] = bucket[1].add(p.getAmount());
                    }
                } else if (p.getStatus() == TransactionStatus.PENDING) {
                    unresolved.merge(key, 1, Integer::sum);
                }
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
