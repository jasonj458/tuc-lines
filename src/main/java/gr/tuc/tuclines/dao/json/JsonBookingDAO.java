package gr.tuc.tuclines.dao.json;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.interfaces.AgencyDAO;
import gr.tuc.tuclines.interfaces.BookingDAO;
import gr.tuc.tuclines.interfaces.TripDAO;
import gr.tuc.tuclines.interfaces.UserDAO;
import gr.tuc.tuclines.model.booking.*;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.VehicleCategory;
import gr.tuc.tuclines.model.users.Customer;

/** Κρατήσεις, ιστορικό και στοιχεία επαναφοράς της δέσμευσης στο ίδιο αρχείο. */
final class JsonBookingDAO implements BookingDAO {
    private final JsonSnapshots<Snapshot> file;
    private final JsonSnapshots<AgencyHold> agencyHolds;
    private final BookingDAO runtime = new InMemoryDAOFactory().getBookingDAO();

    JsonBookingDAO(Path path, TripDAO trips, UserDAO users, AgencyDAO agencies) {
        file = new JsonSnapshots<>(path, Snapshot.class, Snapshot::code);
        agencyHolds = new JsonSnapshots<>(path.resolveSibling("agency-holds.json"), AgencyHold.class,
                AgencyHold::bookingCode);
        for (Snapshot entry : file.findAll()) {
            Booking booking = Booking.restore(entry.code(), trips.findById(entry.trip()).orElseThrow(),
                    entry.createdAt(), entry.expiresAt(), entry.status());
            var drivers = new LinkedHashMap<String, PassengerTicket>();
            for (TicketRecord stored : entry.tickets()) {
                Ticket ticket = stored.restore(drivers);
                booking.restoreTicket(ticket, stored.status(), stored.checkedIn());
                if (ticket instanceof PassengerTicket passenger) {
                    if (stored.passenger().temporarilyOut()) {
                        passenger.leaveTemporarily();       // μετά το check-in που μόλις αποκαταστάθηκε
                    }
                    drivers.put(ticket.getTicketNumber(), passenger);
                }
            }
            var transactions = new LinkedHashMap<String, Payment>();
            for (PaymentRecord stored : entry.payments()) {
                Payment payment = stored.restore();
                booking.addPayment(payment);
                transactions.put(payment.getTransactionId(), payment);
            }
            for (PaymentRecord stored : entry.payments()) {
                if (stored.reverses() != null) {
                    transactions.get(stored.id()).setReverses(transactions.get(stored.reverses()));
                }
            }
            booking.setPromoCode(entry.promo());
            if (entry.customer() != null) {
                ((Customer) users.findById(entry.customer()).orElseThrow()).addBooking(booking);
            } else if (entry.agency() != null) {
                agencies.findById(entry.agency()).orElseThrow().addBooking(booking);
            }
            booking.validate();
            runtime.save(entry.code(), booking);
        }
    }

    @Override
    public Optional<Booking> findById(String code) {
        return runtime.findById(code);
    }

    @Override
    public List<Booking> findAll() {
        return runtime.findAll();
    }

    @Override
    public synchronized void save(String code, Booking booking) {
        if (!code.equals(booking.getBookingCode())) {
            throw new IllegalArgumentException("Κωδικός κράτησης: " + code);
        }
        var old = file.findById(code);
        saveSnapshot(booking, old.map(Snapshot::customerRecovery).orElse(null),
                old.map(Snapshot::agencyRecovery).orElse(null));
    }

    @Override
    public synchronized void saveCustomer(Booking booking, CustomerRecovery recovery) {
        saveSnapshot(booking, recovery, null);
    }

    @Override
    public void beforePayment(Booking booking, CustomerRecovery recovery) {
        saveCustomer(booking, recovery);
    }

    @Override
    public synchronized void saveAgency(Booking booking, AgencyRecovery recovery) {
        saveSnapshot(booking, null, recovery);
    }

    private void saveSnapshot(Booking booking, CustomerRecovery customer, AgencyRecovery agency) {
        var tickets = new ArrayList<TicketRecord>();
        booking.getTickets().forEach(ticket -> tickets.add(TicketRecord.capture(ticket)));
        var payments = booking.getPayments().stream().map(PaymentRecord::capture).toList();
        String customerId = booking.getCustomer() == null ? null : booking.getCustomer().getUsername();
        String agencyId = booking.getAgency() == null ? null : booking.getAgency().getAgencyCode();
        file.save(booking.getBookingCode(), new Snapshot(booking.getBookingCode(), booking.getTrip().getTripCode(),
                booking.getCreatedAt(), booking.getExpiresAt(), booking.getStatus(), customerId, agencyId,
                booking.getPromoCode(), tickets, payments, customer, agency));
        runtime.save(booking.getBookingCode(), booking);
    }

    @Override
    public Optional<CustomerRecovery> customerRecovery(String code) {
        return file.findById(code).map(Snapshot::customerRecovery);
    }

    @Override
    public Optional<AgencyRecovery> agencyRecovery(String code) {
        return file.findById(code).map(Snapshot::agencyRecovery);
    }

    @Override
    public List<AgencyHold> agencyHolds() {
        return agencyHolds.findAll();
    }

    @Override
    public void saveAgencyHold(AgencyHold hold) {
        agencyHolds.save(hold.bookingCode(), hold);
    }

    @Override
    public void deleteAgencyHold(String code) {
        agencyHolds.delete(code);
    }

    @Override
    public synchronized void delete(String code) {
        file.delete(code);
        runtime.delete(code);
    }

    private record Snapshot(String code, String trip, LocalDateTime createdAt, LocalDateTime expiresAt,
            BookingStatus status, String customer, String agency, DiscountRule promo, List<TicketRecord> tickets,
            List<PaymentRecord> payments, CustomerRecovery customerRecovery, AgencyRecovery agencyRecovery) { }

    private record TicketRecord(String number, TicketStatus status, boolean checkedIn, BigDecimal fare,
            BigDecimal discount, BigDecimal portFee, BigDecimal serviceFee, PassengerRecord passenger,
            VehicleRecord vehicle) {
        static TicketRecord capture(Ticket ticket) {
            return new TicketRecord(ticket.getTicketNumber(), ticket.getStatus(), ticket.isCheckedIn(),
                    ticket.getFare(), ticket.getDiscountAmount(), ticket.getPortFee(), ticket.getServiceFee(),
                    ticket instanceof PassengerTicket p ? new PassengerRecord(p.getFullName(), p.getIdDocument(),
                            p.getPassengerCategory(), p.getSeatCategory(), p.getSeatNumber(),
                            p.getDiscountDocumentNumber(), p.getSpecialNeeds(), p.getDiscountRule(),
                            p.getDateOfBirth(), p.isTemporarilyOut()) : null,
                    ticket instanceof VehicleTicket v ? new VehicleRecord(v.getLicensePlate(), v.getVehicleCategory(),
                            v.getDriver().getTicketNumber()) : null);
        }

        Ticket restore(Map<String, PassengerTicket> drivers) {
            Ticket ticket;
            if (passenger != null) {
                var p = new PassengerTicket(number, passenger.name(), passenger.document(), passenger.category(),
                        passenger.seat());
                p.setSeatNumber(passenger.seatNumber());
                p.setDiscountDocumentNumber(passenger.discountDocument());
                p.setSpecialNeeds(passenger.specialNeeds());
                p.setDiscountRule(passenger.discountRule());
                p.setDateOfBirth(passenger.dateOfBirth());
                ticket = p;
            } else {
                ticket = new VehicleTicket(number, vehicle.plate(), vehicle.category(), drivers.get(vehicle.driver()));
            }
            ticket.setPrice(fare, discount, portFee, serviceFee);
            return ticket;
        }
    }

    private record PassengerRecord(String name, String document, PassengerCategory category, SeatCategory seat,
            String seatNumber, String discountDocument, String specialNeeds, DiscountRule discountRule,
            LocalDate dateOfBirth, boolean temporarilyOut) { }

    private record VehicleRecord(String plate, VehicleCategory category, String driver) { }

    private record PaymentRecord(String id, TransactionType type, BigDecimal amount, LocalDateTime at,
            TransactionStatus status, String gateway, String reference, String reason, String reverses) {
        static PaymentRecord capture(Payment payment) {
            return new PaymentRecord(payment.getTransactionId(), payment.getTransactionType(), payment.getAmount(),
                    payment.getTimestamp(), payment.getStatus(), payment.getGatewayName(), payment.getBankReference(),
                    payment.getReason(), payment.getReverses() == null ? null : payment.getReverses().getTransactionId());
        }

        Payment restore() {
            var payment = new Payment(id, type, amount, at);
            payment.setStatus(status);
            payment.setGatewayName(gateway);
            payment.setBankReference(reference);
            payment.setReason(reason);
            return payment;
        }
    }
}
