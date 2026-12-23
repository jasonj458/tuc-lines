package gr.tuc.tuclines.service;

import gr.tuc.tuclines.interfaces.BookingDAO;
import gr.tuc.tuclines.model.booking.BookingStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import gr.tuc.tuclines.interfaces.AgencyCommitIntent;
import gr.tuc.tuclines.interfaces.AgencyRequestResult;
import gr.tuc.tuclines.interfaces.Availability;
import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.DAOFactory;
import gr.tuc.tuclines.interfaces.Hold;
import gr.tuc.tuclines.interfaces.InventoryRequest;
import gr.tuc.tuclines.interfaces.InventoryService;
import gr.tuc.tuclines.interfaces.PassengerRequest;
import gr.tuc.tuclines.interfaces.PriceQuote;
import gr.tuc.tuclines.interfaces.PricingRequest;
import gr.tuc.tuclines.interfaces.PricingService;
import gr.tuc.tuclines.interfaces.SeatRequest;
import gr.tuc.tuclines.interfaces.VehicleRequest;
import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.PassengerCategory;
import gr.tuc.tuclines.model.booking.PassengerTicket;
import gr.tuc.tuclines.model.booking.Ticket;
import gr.tuc.tuclines.model.booking.TicketStatus;
import gr.tuc.tuclines.model.booking.VehicleTicket;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.TripStatus;
import gr.tuc.tuclines.model.operations.SystemConfig;
import gr.tuc.tuclines.model.network.VehicleCategory;
import gr.tuc.tuclines.model.users.Agency;
import gr.tuc.tuclines.model.users.AgencyRequest;
import gr.tuc.tuclines.model.users.AgencyRequestDetails;
import gr.tuc.tuclines.model.users.AgencyRequestDetails.Accommodation;
import gr.tuc.tuclines.model.users.AgencyRequestDetails.Passenger;
import gr.tuc.tuclines.model.users.AgencyRequestDetails.Vehicle;
import gr.tuc.tuclines.model.users.AgencyRequestDetails.VehicleCount;
import gr.tuc.tuclines.model.users.AgencyRequestStatus;
import gr.tuc.tuclines.model.users.AgencyRequestType;
import gr.tuc.tuclines.policy.RefundPolicy;
import gr.tuc.tuclines.policy.RequestPriorityPolicy;
import gr.tuc.tuclines.service.builder.AgencyBookingBuilder;
import gr.tuc.tuclines.service.builder.BookingBuilder;
import gr.tuc.tuclines.service.builder.PassengerData;
import gr.tuc.tuclines.service.builder.VehicleData;
import gr.tuc.tuclines.simulation.SystemClock;
import gr.tuc.tuclines.validation.AgencyRequestChain;
import gr.tuc.tuclines.validation.RequestCheck;
import gr.tuc.tuclines.validation.RequestFacts;

/**
 * Εκτελεί τα αιτήματα των πρακτορείων (UC-30 έως UC-36) πάνω στο κοινό απόθεμα θέσεων.
 *
 * <p>Για κάθε νέο αίτημα: (1) σειρά από την πολιτική προτεραιότητας (Strategy), (2) έλεγχοι από την
 * αλυσίδα (CoR: πρακτορείο → κράτηση του πρακτορείου → δρομολόγιο → θέσεις → πίστωση), (3) εκτέλεση,
 * (4) ακριβώς ένα αποτέλεσμα ACCEPTED ή REJECTED με λόγο. Το ίδιο requestId εκτελείται μία φορά
 * (κανόνας 17). Κανένα αίτημα δεν ρίχνει την προσομοίωση: κάθε πρόβλημα γίνεται REJECTED.</p>
 *
 * <ul>
 *   <li><b>RESERVE</b>: δεσμεύει τις μονάδες (θέσεις, καμπίνες, γκαράζ) για 24 ώρες ή ως την αναχώρηση.
 *       Δίνει τον κωδικό κράτησης. Η δέσμευση βρίσκεται μετά με πρακτορείο + agencyRef.</li>
 *   <li><b>ISSUE</b>: εκδίδει εισιτήρια με τα στοιχεία των επιβατών και χρεώνει το wallet
 *       ναύλο + λιμενικά − προμήθεια (κανόνας 18). Το τέλος υπηρεσίας αφορά μόνο απευθείας πωλήσεις
 *       (κανόνας 9). Η καμπίνα χρεώνεται μία φορά και μοιράζεται στους επιβάτες της.</li>
 *   <li><b>CANCEL</b>: πριν την έκδοση ελευθερώνει τη δέσμευση· μετά ακυρώνει όλα ή κάποια εισιτήρια,
 *       πιστώνει στο wallet ό,τι ορίζει η πολιτική επιστροφής μείον την προμήθεια που του αναλογεί.</li>
 *   <li><b>SETTLEMENT</b>: μειώνει την οφειλή· υπερπληρωμή μένει ως προπληρωμή (αρνητική οφειλή).</li>
 * </ul>
 *
 * <p>Δεν κάνει κλήσεις δικτύου: τα αιτήματα τα φέρνει και τα αποτελέσματα τα στέλνει η προσομοίωση.</p>
 */
public class AgencyRequestService {

    /** Διάρκεια δέσμευσης RESERVE (όπως στο παράδειγμα του οδηγού: «held until» +24 ώρες). */
    public static final Duration RESERVATION_HOLD = Duration.ofHours(24);
    private static final SystemConfig DEFAULT_CONFIG = new SystemConfig(5, 3, 30);

    /** Μια δέσμευση πρακτορείου από το RESERVE ως το ISSUE και τις ακυρώσεις. */
    private static final class Reservation {
        final Agency agency;
        final Trip trip;
        final String bookingCode;
        final AgencyRequestDetails reserved;           // το αρχικό RESERVE
        final String agencyRef;
        Hold hold;
        Booking booking;                               // μετά το ISSUE
        final Map<Integer, PassengerTicket> passengers = new HashMap<>();    // index του πρακτορείου → εισιτήριο
        final Map<Integer, VehicleTicket> vehicles = new HashMap<>();
        final Map<PassengerTicket, String> cabinOf = new HashMap<>();       // π.χ. "0/1": γραμμή 0, καμπίνα 1
        final Set<PassengerTicket> withoutSeat = new HashSet<>();           // βρέφη χωρίς θέση

        Reservation(Agency agency, Trip trip, String bookingCode, AgencyRequestDetails reserved, Hold hold) {
            this(agency, trip, bookingCode, reserved, reserved.agencyRef(), hold);
        }

        Reservation(Agency agency, Trip trip, String bookingCode, AgencyRequestDetails reserved, String agencyRef,
                Hold hold) {
            this.agency = agency;
            this.trip = trip;
            this.bookingCode = bookingCode;
            this.reserved = reserved;
            this.agencyRef = agencyRef;
            this.hold = hold;
        }
    }

    private final DAOFactory daos;
    private final InventoryService inventory;
    private final PricingService pricing;
    private final RefundPolicy refunds;
    private RequestPriorityPolicy priority;
    private SystemConfig systemConfig;
    private final RequestCheck checks = AgencyRequestChain.standard();

    private final Map<String, Reservation> reservations = new HashMap<>();   // "AEGH/AEGH-0001" → δέσμευση
    private final Set<String> processed = new HashSet<>();                  // requestId που εκτελέστηκαν
    private final Set<String> settledReferences = new HashSet<>();          // "AEGH/PAY-1" → αποφυγή διπλής πίστωσης
    private int nextCode = 1;

    public AgencyRequestService(DAOFactory daos, InventoryService inventory, PricingService pricing,
            RefundPolicy refunds, RequestPriorityPolicy priority) {
        this.daos = Objects.requireNonNull(daos, "daos");
        this.inventory = Objects.requireNonNull(inventory, "inventory");
        this.pricing = Objects.requireNonNull(pricing, "pricing");
        this.refunds = Objects.requireNonNull(refunds, "refunds");
        this.priority = Objects.requireNonNull(priority, "priority");
        if (inventory instanceof TripInventoryService tripInventory) {
            this.systemConfig = tripInventory.systemConfig();
        }
        for (AgencyRequest stored : daos.getAgencyRequestDAO().findAll()) {
            if (synthetic(stored.getRequestId())) {
                continue;
            }
            if (stored.getStatus() == AgencyRequestStatus.ACCEPTED
                    || stored.getStatus() == AgencyRequestStatus.REJECTED) {
                processed.add(stored.getRequestId());
            }
            if (stored.getRequestType() == AgencyRequestType.SETTLEMENT
                    && stored.getStatus() == AgencyRequestStatus.ACCEPTED
                    && stored.getAgency() != null
                    && stored.getDetails() != null) {
                String ref = stored.getDetails().paymentReference();
                settledReferences.add(stored.getAgency().getAgencyCode() + "/"
                        + (ref == null || ref.isBlank() ? stored.getRequestId() : ref.strip()));
            }
        }
        if (inventory instanceof TripInventoryService service) {
            for (Booking booking : daos.getBookingDAO().findAll()) {
                daos.getBookingDAO().agencyRecovery(booking.getBookingCode())
                        .ifPresent(saved -> recover(service, booking, saved));
            }
            for (BookingDAO.AgencyHold pending : daos.getBookingDAO().agencyHolds()) {
                if (now().isAfter(pending.hold().expiresAt())
                        || daos.getBookingDAO().findById(pending.bookingCode()).isPresent()) {
                    daos.getBookingDAO().deleteAgencyHold(pending.bookingCode());
                    continue;
                }
                Agency agency = daos.getAgencyDAO().findById(pending.agencyCode()).orElseThrow();
                Trip trip = daos.getTripDAO().findById(pending.hold().tripCode()).orElseThrow();
                Hold hold = service.recover(pending.bookingCode(), pending.hold(), unitsOf(pending.details()), false);
                var reservation = new Reservation(agency, trip, pending.bookingCode(), pending.details(), hold);
                reservations.put(key(agency, reservation.agencyRef), reservation);
            }
        }
        recoverPendingCommits(false);
    }

    /** Ο διαχειριστής αλλάζει το όριο κλεισίματος check-in· ισχύει από την επόμενη ακύρωση. */
    public synchronized void setSystemConfig(SystemConfig systemConfig) {
        this.systemConfig = systemConfig == null ? DEFAULT_CONFIG : systemConfig;
    }

    private void recover(TripInventoryService service, Booking booking, BookingDAO.AgencyRecovery saved) {
        var reservation = new Reservation(booking.getAgency(), booking.getTrip(), booking.getBookingCode(),
                null, saved.agencyRef(), saved.hold());
        reservation.booking = booking;
        var tickets = new HashMap<String, Ticket>();
        booking.getTickets().forEach(ticket -> tickets.put(ticket.getTicketNumber(), ticket));
        saved.passengers().forEach((index, number) ->
                reservation.passengers.put(index, (PassengerTicket) Objects.requireNonNull(tickets.get(number))));
        saved.vehicles().forEach((index, number) ->
                reservation.vehicles.put(index, (VehicleTicket) Objects.requireNonNull(tickets.get(number))));
        saved.cabins().forEach((number, cabin) ->
                reservation.cabinOf.put((PassengerTicket) Objects.requireNonNull(tickets.get(number)), cabin));
        saved.withoutSeat().forEach(number -> reservation.withoutSeat.add(
                (PassengerTicket) Objects.requireNonNull(tickets.get(number))));
        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            unitsOf(reservation, active(reservation)).ifPresent(request ->
                    reservation.hold = service.recover(booking.getBookingCode(), saved.hold(), request, true));
        }
        reservations.put(key(booking.getAgency(), saved.agencyRef()), reservation);
    }

    private void save(Reservation r) {
        var passengers = new HashMap<Integer, String>();
        var vehicles = new HashMap<Integer, String>();
        var cabins = new HashMap<String, String>();
        var withoutSeat = new HashSet<String>();
        r.passengers.forEach((index, ticket) -> passengers.put(index, ticket.getTicketNumber()));
        r.vehicles.forEach((index, ticket) -> vehicles.put(index, ticket.getTicketNumber()));
        r.cabinOf.forEach((ticket, cabin) -> cabins.put(ticket.getTicketNumber(), cabin));
        r.withoutSeat.forEach(ticket -> withoutSeat.add(ticket.getTicketNumber()));
        daos.getBookingDAO().saveAgency(r.booking, new BookingDAO.AgencyRecovery(
                r.agencyRef, r.hold, passengers, vehicles, cabins, withoutSeat));
    }

    /** Ο διαχειριστής αλλάζει πολιτική προτεραιότητας· ισχύει από την επόμενη παρτίδα. */
    public synchronized void setPriorityPolicy(RequestPriorityPolicy priority) {
        this.priority = Objects.requireNonNull(priority, "priority");
    }

    /**
     * Νέα εκτέλεση προσομοίωσης: τα αιτήματα της προηγούμενης δεν θεωρούνται «ήδη εκτελεσμένα» και οι
     * δεσμεύσεις χωρίς εισιτήρια ελευθερώνονται. Τα εκδομένα εισιτήρια μένουν (είναι πραγματικές κρατήσεις).
     */
    public synchronized void reset() {
        recoverPendingCommits(true);
        for (Reservation r : List.copyOf(reservations.values())) {
            if (r.booking == null) {
                releaseQuietly(r);
            }
        }
        reservations.values().removeIf(reservation -> reservation.booking == null);
        for (AgencyRequest stored : List.copyOf(daos.getAgencyRequestDAO().findAll())) {
            if (stored.getRequestType() != AgencyRequestType.SETTLEMENT) {
                daos.getAgencyRequestDAO().delete(stored.getRequestId());
            }
        }
        processed.clear();
        for (AgencyCommitIntent intent : List.copyOf(daos.getAgencyRequestDAO().intents())) {
            daos.getAgencyRequestDAO().deleteIntent(intent.intentId());
        }
        // Οι εγγεγραμμένες εξοφλήσεις παραμένουν στο πορτοφόλι και κρατούν το αναγνωριστικό τους.
    }

    public synchronized List<AgencyRequestResult> pendingResults() {
        return daos.getAgencyRequestDAO().pendingResults();
    }

    public synchronized void markResultsPosted(Collection<String> requestIds) {
        daos.getAgencyRequestDAO().markResultsPosted(requestIds);
    }

    public synchronized void creditNoShowPortFees(Booking booking, List<Ticket> noShows) {
        if (booking == null || booking.getAgency() == null || noShows == null || noShows.isEmpty()) {
            return;
        }
        BigDecimal portFees = BigDecimal.ZERO;
        for (Ticket ticket : noShows) {
            portFees = portFees.add(ticket.getPortFee());
        }
        if (portFees.signum() > 0) {
            recoverPendingCommits(false);
            Agency agency = booking.getAgency();
            String intentId = noShowIntentId(booking.getBookingCode());
            BigDecimal before = debt(agency);
            BigDecimal after = before.subtract(portFees);
            AgencyCommitIntent existing = intent(intentId);
            if (existing != null) {
                applyWallet(agency, existing.walletAfter());
                return;
            }
            List<String> numbers = noShows.stream().map(Ticket::getTicketNumber).toList();
            AgencyCommitIntent pending = new AgencyCommitIntent(intentId, "NO_SHOW", intentId,
                    agency.getAgencyCode(), booking.getBookingCode(), null, before, after, null,
                    null, null, after, now(), numbers);
            persistIntent(pending, agency, booking, null);
            applyWallet(agency, after);
            daos.getBookingDAO().save(booking.getBookingCode(), booking);
            daos.getAgencyRequestDAO().completeIntent(intentId);
            deleteSynthetic(intentId);
        }
    }

    /**
     * Εκτελεί τα νέα αιτήματα με τη σειρά της πολιτικής. Όσα έχουν ήδη εκτελεστεί αγνοούνται.
     *
     * @return ένα αποτέλεσμα για κάθε νέο αίτημα, με τη σειρά εκτέλεσης
     */
    public synchronized List<AgencyRequestResult> process(List<AgencyRequest> requests) {
        recoverPendingCommits(false);
        List<AgencyRequest> fresh = new ArrayList<>();
        Set<String> seenInBatch = new HashSet<>();
        for (AgencyRequest request : requests) {
            String id = request.getRequestId();
            if (!processed.contains(id) && seenInBatch.add(id)) {
                fresh.add(request);
            }
        }
        List<AgencyRequestResult> results = new ArrayList<>();
        List<AgencyRequest> ordered;
        try {
            ordered = priority.order(fresh);
        } catch (RuntimeException e) {
            ordered = fresh;            // μια πολιτική με σφάλμα δεν χάνει την παρτίδα: σειρά λήψης
        }
        for (AgencyRequest request : ordered) {
            AgencyRequestResult result;
            boolean alreadySaved = false;
            Runnable rollback = () -> { };
            try {
                AgencyRequestResult resumed = resumeIfPending(request);
                if (resumed != null) {
                    results.add(resumed);
                    processed.add(request.getRequestId());
                    continue;
                }
                Outcome outcome = handleWithRollback(request);
                result = outcome.result();
                alreadySaved = outcome.alreadySaved();
                rollback = outcome.rollback();
            } catch (BookingException e) {
                result = rejected(request, e.getMessage());
            } catch (CommitFailed e) {
                throw e.unwrap();
            } catch (RuntimeException e) {
                // Π.χ. λάθος στοιχεία επιβάτη: το αίτημα απορρίπτεται, η προσομοίωση συνεχίζει.
                result = rejected(request, "Μη έγκυρο αίτημα: " + e.getMessage());
            }
            if (!alreadySaved) {
                AgencyRequestStatus previousStatus = request.getStatus();
                request.setStatus(result.status() == AgencyRequestResult.Status.ACCEPTED
                        ? AgencyRequestStatus.ACCEPTED : AgencyRequestStatus.REJECTED);
                try {
                    daos.getAgencyRequestDAO().saveWithResult(request, result, false);
                    daos.getAgencyRequestDAO().completeIntent(request.getRequestId());
                } catch (RuntimeException saveFailure) {
                    request.setStatus(previousStatus);
                    rollback.run();
                    abortIntent(request.getRequestId());
                    throw saveFailure;
                }
            }
            processed.add(request.getRequestId());
            results.add(result);
        }
        return results;
    }

    /**
     * Ακύρωση δρομολογίου (π.χ. λόγω καιρού): οι δεσμεύσεις ελευθερώνονται και οι εκδομένες κρατήσεις
     * ακυρώνονται με πίστωση όλου του ποσού που χρεώθηκε (100%, όπως στους πελάτες).
     *
     * @return οι κωδικοί των κρατήσεων που ακυρώθηκαν
     */
    public synchronized List<String> tripCancelled(Trip trip) {
        recoverPendingCommits(false);
        List<String> cancelled = new ArrayList<>();
        for (Reservation r : List.copyOf(reservations.values())) {
            if (r.trip != trip) {
                continue;
            }
            try {
                if (r.booking == null) {
                    releaseQuietly(r);
                } else {
                    List<Ticket> refundable = r.booking.getTickets().stream()
                            .filter(t -> t.getStatus() != TicketStatus.CANCELLED)
                            .toList();
                    AgencyCommitIntent pending = intent(tripCancelIntentId(r.bookingCode));
                    if ((r.booking.getStatus() == BookingStatus.CONFIRMED && !refundable.isEmpty()) || pending != null) {
                        BigDecimal credit = BigDecimal.ZERO;
                        if (pending == null) {
                            for (Ticket ticket : refundable) {
                                BigDecimal ticketCredit = net(r, ticket, ticket.getFinalPrice());
                                if (ticket.getStatus() == TicketStatus.NO_SHOW) {
                                    // Τα λιμενικά τέλη των NO_SHOW πιστώθηκαν ήδη στο κλείσιμο του check-in.
                                    ticketCredit = ticketCredit.subtract(ticket.getPortFee()).max(BigDecimal.ZERO);
                                }
                                credit = credit.add(ticketCredit);
                            }
                        } else if (pending.walletBefore() != null && pending.walletAfter() != null) {
                            credit = pending.walletBefore().subtract(pending.walletAfter());
                        }
                        BigDecimal total = credit;
                        BigDecimal before = debt(r.agency);
                        BigDecimal after = pending != null && pending.walletAfter() != null
                                ? pending.walletAfter() : before.subtract(total);
                        if (pending == null) {
                            persistIntent(new AgencyCommitIntent(tripCancelIntentId(r.bookingCode), "TRIP_CANCEL",
                                    tripCancelIntentId(r.bookingCode), r.agency.getAgencyCode(), r.bookingCode,
                                    r.agencyRef, before, after, null, null, null, after, now(), List.of()),
                                    r.agency, r.booking, null);
                        }
                        if (r.booking.getStatus() == BookingStatus.CONFIRMED && !refundable.isEmpty()) {
                            Runnable apply = () -> {
                                r.booking.tripCancelled();
                                applyWallet(r.agency, after);
                            };
                            if (r.hold == null) {
                                apply.run();
                            } else {
                                try {
                                    inventory.settle(r.hold.holdId(), Optional.empty(), apply::run);
                                } catch (BookingException holdGone) {
                                    if (holdGone.reason() == BookingException.Reason.HOLD_NOT_FOUND) {
                                        apply.run();
                                    } else {
                                        throw holdGone;
                                    }
                                }
                            }
                        } else {
                            applyWallet(r.agency, after);
                        }
                        save(r);
                        daos.getAgencyRequestDAO().completeIntent(tripCancelIntentId(r.bookingCode));
                        deleteSynthetic(tripCancelIntentId(r.bookingCode));
                        cancelled.add(r.bookingCode);
                    }
                }
            } catch (BookingException e) {
                // η δέσμευση είχε ήδη λήξει: δεν υπάρχει κάτι να ελευθερωθεί
            }
        }
        return cancelled;
    }

    // ---------------------------------------------------------------- τα τέσσερα είδη

    private record Outcome(AgencyRequestResult result, boolean alreadySaved, Runnable rollback) {
        static Outcome of(AgencyRequestResult result) {
            return new Outcome(result, false, () -> { });
        }
    }

    private Outcome handleWithRollback(AgencyRequest request) throws BookingException {
        AgencyRequestDetails details = request.getDetails();
        if (details == null) {
            return Outcome.of(rejected(request, "Ελλιπές αίτημα"));
        }
        if (details.problem() != null) {
            return Outcome.of(rejected(request, details.problem()));
        }
        if (request.getRequestType() == null) {
            return Outcome.of(rejected(request, "Άγνωστο είδος αιτήματος"));
        }
        return switch (request.getRequestType()) {
            case BOOK -> reserveWithRollback(request, details);
            case ISSUE -> issueWithRollback(request, details);
            case CANCEL -> cancelWithRollback(request, details);
            default -> settlementWithRollback(request, details);
        };
    }

    private Outcome reserveWithRollback(AgencyRequest request, AgencyRequestDetails details) throws BookingException {
        AgencyRequestResult result = reserve(request, details);
        if (result.status() != AgencyRequestResult.Status.ACCEPTED) {
            return Outcome.of(result);
        }
        Agency agency = request.getAgency();
        String key = key(agency, details.agencyRef());
        Runnable rollback = () -> {
            Reservation held = reservations.get(key);
            if (held != null && held.booking == null) {
                releaseQuietly(held);
            }
            abortIntent(request.getRequestId());
        };
        return new Outcome(result, false, rollback);
    }

    private AgencyRequestResult reserve(AgencyRequest request, AgencyRequestDetails details) throws BookingException {
        requireValidReservation(details);
        Agency agency = request.getAgency();
        Trip trip = details.sailingId() == null ? null : daos.getTripDAO().findById(details.sailingId()).orElse(null);
        Availability free = trip == null ? null : inventory.availability(trip.getTripCode());
        InventoryRequest wanted = unitsOf(details);

        // Πόσες από τις ζητούμενες μονάδες χωρούν: ίσο με το ζητούμενο μόνο αν χωρούν όλες οι κατηγορίες.
        int requested = 0;
        int fits = 0;
        for (SeatRequest seats : wanted.seats()) {
            requested += seats.count();
            fits += free == null ? 0 : Math.min(seats.count(), free.seats(seats.category()));
        }
        for (Map.Entry<VehicleCategory, Integer> count : countByCategory(wanted.vehicles()).entrySet()) {
            requested += count.getValue();
            fits += free == null ? 0 : Math.min(count.getValue(), free.vehicles().getOrDefault(count.getKey(), 0));
        }
        Optional<String> rejection = checks.check(facts(AgencyRequestType.BOOK, agency, false,
                free != null && free.salesOpen(), requested, fits, BigDecimal.ZERO));
        if (rejection.isPresent()) {
            return rejected(request, rejection.get());
        }
        if (!Boolean.TRUE.equals(agency.getIsActive())) {
            return rejected(request, "Το πρακτορείο είναι ανενεργό");
        }
        String key = key(agency, details.agencyRef());
        if (reservations.containsKey(key)) {
            return rejected(request, "Η αναφορά " + details.agencyRef() + " υπάρχει ήδη");
        }
        Hold hold = inventory.hold(trip.getTripCode(), wanted, RESERVATION_HOLD, trip.getDepartureDateTime());
        Reservation reservation = new Reservation(agency, trip, newBookingCode(), details, hold);
        AgencyRequestResult accepted = AgencyRequestResult.accepted(request.getRequestId(), reservation.bookingCode,
                null, debt(agency), now());
        persistIntent(new AgencyCommitIntent(request.getRequestId(), "RESERVE", request.getRequestId(),
                agency.getAgencyCode(), reservation.bookingCode, details.agencyRef(), debt(agency), debt(agency),
                accepted, AgencyRequestType.BOOK.name(), details, request.getPriorityScore(), request.getReceivedAt(),
                List.of()), agency, null, request);
        try {
            daos.getBookingDAO().saveAgencyHold(new BookingDAO.AgencyHold(agency.getAgencyCode(),
                    reservation.bookingCode, details, hold));
        } catch (RuntimeException failed) {
            abortIntent(request.getRequestId());
            releaseQuietly(reservation);
            throw failed;
        }
        reservations.put(key, reservation);
        return accepted;
    }

    private Outcome issueWithRollback(AgencyRequest request, AgencyRequestDetails details) throws BookingException {
        Agency agency = request.getAgency();
        Reservation r = find(agency, details.agencyRef());
        if (r == null) {
            return Outcome.of(rejectedByChain(request, AgencyRequestType.ISSUE, agency));
        }
        if (r.booking != null) {
            return Outcome.of(rejected(request, "Τα εισιτήρια της " + details.agencyRef() + " έχουν ήδη εκδοθεί"));
        }
        List<Passenger> passengers = details.passengers();
        requireFitsReservation(r, passengers, details.vehicles());

        // Τιμή πριν φτιαχτεί η κράτηση, για τον έλεγχο πίστωσης.
        List<PassengerRequest> pricedPassengers = new ArrayList<>();
        for (Passenger p : passengers) {
            pricedPassengers.add(new PassengerRequest(p.fullName(), p.birthDate(), p.category(), seatOf(r, p),
                    p.discountDocument(), null));
        }
        List<VehicleRequest> pricedVehicles = new ArrayList<>();
        for (Vehicle v : details.vehicles()) {
            pricedVehicles.add(new VehicleRequest(v.category(), v.plateNumber(), positionOf(passengers, v.driverIndex())));
        }
        var pricingRequest = new PricingRequest(r.trip.getTripCode(), r.trip.getRoute().getRouteCode(),
                r.trip.getDepartureDateTime().toLocalDate(), pricedPassengers, pricedVehicles, null);
        // Τα πρακτορεία ορίζουν ρητά τους επιβάτες κάθε καμπίνας στην έκδοση.
        PriceQuote quote = pricing instanceof TariffPricingService tariffs
                ? tariffs.quote(pricingRequest, false) : pricing.quote(pricingRequest);
        List<BigDecimal[]> prices = agencyPrices(r, passengers, quote);
        BigDecimal charge = BigDecimal.ZERO;
        for (BigDecimal[] price : prices) {
            charge = charge.add(price[0].subtract(price[1]).add(price[2]));            // ναύλος − έκπτωση + λιμενικά
        }
        charge = charge.subtract(commission(agency, prices)).setScale(2, RoundingMode.HALF_UP);

        Optional<String> rejection = checks.check(facts(AgencyRequestType.ISSUE, agency, true,
                inventory.availability(r.trip.getTripCode()).salesOpen(), 0, 0, charge));
        if (rejection.isPresent()) {
            return Outcome.of(rejected(request, rejection.get()));
        }

        // Η κράτηση και τα εισιτήρια, με τις τιμές του πρακτορείου.
        BookingBuilder builder = new AgencyBookingBuilder().forAgency(agency)
                .withBookingCode(r.bookingCode).forTrip(r.trip)
                .withHoldMinutes(minutesUntil(r.hold.expiresAt()));
        for (Passenger p : passengers) {
            builder.addPassenger(new PassengerData(p.fullName(), p.idDocument(), p.category(), seatOf(r, p),
                    p.discountDocument(), null));
        }
        for (Vehicle v : details.vehicles()) {
            builder.addVehicle(new VehicleData(v.plateNumber(), v.category(),
                    passengers.get(positionOf(passengers, v.driverIndex())).idDocument()));
        }
        Booking booking = builder.build();
        List<Ticket> tickets = booking.getTickets();
        for (int i = 0; i < tickets.size(); i++) {
            BigDecimal[] price = prices.get(i);
            tickets.get(i).setPrice(price[0], price[1], price[2], BigDecimal.ZERO);      // χωρίς τέλος υπηρεσίας
        }
        booking.recalculateTotal();
        for (int i = 0; i < passengers.size(); i++) {
            PassengerTicket ticket = (PassengerTicket) tickets.get(i);
            Passenger p = passengers.get(i);
            r.passengers.put(p.index(), ticket);
            if (p.accommodationIndex() == null) {
                r.withoutSeat.add(ticket);
            } else if (isCabin(r.reserved.accommodations().get(p.accommodationIndex()).category())) {
                r.cabinOf.put(ticket, p.accommodationIndex() + "/" + p.cabinNo());
            }
        }
        for (int i = 0; i < details.vehicles().size(); i++) {
            r.vehicles.put(details.vehicles().get(i).index(), (VehicleTicket) tickets.get(passengers.size() + i));
        }

        // Οι μονάδες που χρησιμοποιούν οι επιβάτες μένουν πουλημένες, οι αχρησιμοποίητες ελευθερώνονται.
        BigDecimal debit = charge;
        BigDecimal beforeDebt = debt(agency);
        Runnable rollbackBooking = () -> {
            r.booking = null;
            try {
                daos.getBookingDAO().delete(r.bookingCode);
            } catch (RuntimeException ignored) { }
            agency.removeBooking(booking);
            r.passengers.clear();
            r.vehicles.clear();
            r.cabinOf.clear();
            r.withoutSeat.clear();
            try {
                agency.getWallet().setCurrentDebt(beforeDebt);
                daos.getAgencyDAO().save(agency.getAgencyCode(), agency);
            } catch (RuntimeException ignored) { }
        };
        AgencyRequestStatus prevReqStatus = request.getStatus();
        AgencyRequestResult[] accepted = new AgencyRequestResult[1];
        persistIntent(new AgencyCommitIntent(request.getRequestId(), "ISSUE", request.getRequestId(),
                agency.getAgencyCode(), r.bookingCode, details.agencyRef(), beforeDebt, beforeDebt.add(debit),
                null, AgencyRequestType.ISSUE.name(), details, request.getPriorityScore(), request.getReceivedAt(),
                List.of()), agency, null, request);
        try {
            inventory.settle(r.hold.holdId(), unitsOf(r, tickets), () -> {
                if (!booking.confirmForAgency()) {
                    throw new BookingException("Η δέσμευση έληξε", BookingException.Reason.HOLD_EXPIRED);
                }
                r.booking = booking;
                save(r);
                persistIntent(new AgencyCommitIntent(request.getRequestId(), "ISSUE", request.getRequestId(),
                        agency.getAgencyCode(), r.bookingCode, details.agencyRef(), beforeDebt, beforeDebt.add(debit),
                        null, AgencyRequestType.ISSUE.name(), details, request.getPriorityScore(),
                        request.getReceivedAt(), List.of()), agency, booking, request);
                applyWallet(agency, beforeDebt.add(debit));
                accepted[0] = AgencyRequestResult.accepted(request.getRequestId(), r.bookingCode,
                        debit, debt(agency), now());
                persistIntent(new AgencyCommitIntent(request.getRequestId(), "ISSUE", request.getRequestId(),
                        agency.getAgencyCode(), r.bookingCode, details.agencyRef(), beforeDebt, debt(agency),
                        accepted[0], AgencyRequestType.ISSUE.name(), details, request.getPriorityScore(),
                        request.getReceivedAt(), List.of()), agency, booking, request);
                request.setStatus(AgencyRequestStatus.ACCEPTED);
                daos.getAgencyRequestDAO().saveWithResult(request, accepted[0], false);
                daos.getAgencyRequestDAO().completeIntent(request.getRequestId());
            });
        } catch (BookingException | RuntimeException e) {
            request.setStatus(prevReqStatus);
            rollbackBooking.run();
            abortIntent(request.getRequestId());
            if (e instanceof BookingException be) {
                if (be.reason() == BookingException.Reason.HOLD_NOT_FOUND
                        || be.reason() == BookingException.Reason.HOLD_EXPIRED) {
                    discardHold(r);
                    throw new BookingException("Η δέσμευση έληξε", BookingException.Reason.HOLD_EXPIRED);
                }
                throw be;
            }
            if (commitFailure(e)) {
                throw new CommitFailed(e);
            }
            throw e;
        }
        daos.getBookingDAO().deleteAgencyHold(r.bookingCode);
        return new Outcome(accepted[0], true, rollbackBooking);
    }

    private Outcome cancelWithRollback(AgencyRequest request, AgencyRequestDetails details) throws BookingException {
        Agency agency = request.getAgency();
        Reservation r = find(agency, details.agencyRef());
        if (r == null) {
            return Outcome.of(rejectedByChain(request, AgencyRequestType.CANCEL, agency));
        }
        Optional<String> rejection = checks.check(facts(AgencyRequestType.CANCEL, agency, true, true, 0, 0,
                BigDecimal.ZERO));
        if (rejection.isPresent()) {
            return Outcome.of(rejected(request, rejection.get()));
        }
        boolean whole = details.passengerIndexes().isEmpty() && details.vehicleIndexes().isEmpty();
        if (r.booking == null) {
            if (!now().isBefore(r.hold.expiresAt())) {
                discardHold(r);
                return Outcome.of(rejected(request, "Η δέσμευση έληξε"));
            }
            if (!whole) {
                return Outcome.of(rejected(request, "Δεν έχουν εκδοθεί εισιτήρια για μερική ακύρωση"));
            }
            persistIntent(new AgencyCommitIntent(request.getRequestId(), "CANCEL", request.getRequestId(),
                    agency.getAgencyCode(), r.bookingCode, details.agencyRef(), debt(agency), debt(agency),
                    AgencyRequestResult.accepted(request.getRequestId(), r.bookingCode, BigDecimal.ZERO.setScale(2),
                            debt(agency), now()),
                    AgencyRequestType.CANCEL.name(), details, request.getPriorityScore(), request.getReceivedAt(),
                    List.of()), agency, null, request);
            releaseQuietly(r);
            return Outcome.of(AgencyRequestResult.accepted(request.getRequestId(), r.bookingCode,
                    BigDecimal.ZERO.setScale(2), debt(agency), now()));
        }
        r.trip.refreshCheckIn(cancelConfig());
        if (r.trip.getStatus() != TripStatus.SCHEDULED && r.trip.getStatus() != TripStatus.CHECK_IN_OPEN
                && r.trip.getStatus() != TripStatus.DELAYED) {
            return Outcome.of(rejected(request, "Η ακύρωση δεν επιτρέπεται πια για αυτό το δρομολόγιο"));
        }
        List<Ticket> activeBefore = active(r);
        List<Ticket> toCancel = whole ? activeBefore : selected(r, details);
        if (toCancel.isEmpty()) {
            return Outcome.of(rejected(request, "Δεν υπάρχουν ενεργά εισιτήρια για ακύρωση"));
        }
        if (toCancel.stream().anyMatch(Ticket::isCheckedIn)) {
            return Outcome.of(rejected(request, "Η ακύρωση περιλαμβάνει εισιτήριο που έχει ήδη κάνει check-in"));
        }
        for (Map.Entry<Integer, VehicleTicket> vehicle : r.vehicles.entrySet()) {
            VehicleTicket ticket = vehicle.getValue();
            if (ticket.getStatus() == TicketStatus.ACTIVE && !toCancel.contains(ticket)
                    && toCancel.contains(ticket.getDriver())) {
                return Outcome.of(rejected(request, "Ο οδηγός του οχήματος " + ticket.getLicensePlate()
                        + " δεν ακυρώνεται χωρίς το όχημα"));
            }
        }

        BigDecimal credit = BigDecimal.ZERO;
        LocalDateTime now = now();
        for (Ticket ticket : toCancel) {
            credit = credit.add(net(r, ticket, refunds.refund(ticket, r.trip, now)));
        }
        List<Ticket> remaining = new ArrayList<>(activeBefore);
        remaining.removeAll(toCancel);
        List<PassengerTicket> remainingPassengers = remaining.stream()
                .filter(PassengerTicket.class::isInstance).map(PassengerTicket.class::cast).toList();
        boolean hasRemainingInfant = remainingPassengers.stream()
                .anyMatch(p -> p.getPassengerCategory() == PassengerCategory.INFANT);
        boolean hasRemainingAdult = remainingPassengers.stream()
                .anyMatch(p -> p.getPassengerCategory() != PassengerCategory.INFANT
                        && p.getPassengerCategory() != PassengerCategory.CHILD);
        if (hasRemainingInfant && !hasRemainingAdult) {
            return Outcome.of(rejected(request, "Βρέφος δεν ταξιδεύει χωρίς ενήλικο συνοδό· ακυρώστε και το βρέφος"));
        }

        long activePassengersBefore = activeBefore.stream().filter(PassengerTicket.class::isInstance).count();
        Map<PassengerTicket, BigDecimal> repricedDiscounts = new LinkedHashMap<>();
        BigDecimal grossClawback = BigDecimal.ZERO;
        if (activePassengersBefore >= 10 && !remainingPassengers.isEmpty() && remainingPassengers.size() < 10) {
            LocalDate depDate = r.trip.getOriginalDepartureDateTime().toLocalDate();
            List<PassengerRequest> repriceRequests = new ArrayList<>(remainingPassengers.size());
            for (PassengerTicket pt : remainingPassengers) {
                repriceRequests.add(new PassengerRequest(pt.getFullName(),
                        syntheticBirthDate(pt.getPassengerCategory(), depDate),
                        pt.getPassengerCategory(), pt.getSeatCategory(), pt.getDiscountDocumentNumber(),
                        pt.getSpecialNeeds()));
            }
            var repricingReq = new PricingRequest(r.trip.getTripCode(), r.trip.getRoute().getRouteCode(),
                    depDate, repriceRequests, List.of(), null);
            PriceQuote quote = pricing instanceof TariffPricingService tariffs
                    ? tariffs.quote(repricingReq, false) : pricing.quote(repricingReq);
            for (int i = 0; i < remainingPassengers.size(); i++) {
                PassengerTicket pt = remainingPassengers.get(i);
                PriceQuote.PassengerPrice line = quote.passengers().get(i);
                BigDecimal lockedFare = pt.getFare();
                BigDecimal newDiscount = line.fare().compareTo(lockedFare) == 0
                        ? line.discount()
                        : (line.fare().signum() == 0 ? BigDecimal.ZERO
                                : line.discount().multiply(lockedFare)
                                        .divide(line.fare(), 2, RoundingMode.HALF_UP)
                                        .min(lockedFare));
                if (newDiscount.compareTo(pt.getDiscountAmount()) < 0) {
                    repricedDiscounts.put(pt, newDiscount);
                    grossClawback = grossClawback.add(pt.getDiscountAmount().subtract(newDiscount));
                }
            }
        }
        BigDecimal netClawback = grossClawback.multiply(BigDecimal.ONE.subtract(rate(agency)))
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal netCredit = credit.subtract(netClawback);
        if (netCredit.signum() < 0) {
            Optional<String> creditRejection = checks.check(facts(AgencyRequestType.ISSUE, agency,
                    true, true, 0, 0, netCredit.negate()));
            if (creditRejection.isPresent()) {
                return Outcome.of(rejected(request, creditRejection.get()));
            }
        }

        BookingStatus prevBookingStatus = r.booking.getStatus();
        Map<Ticket, TicketStatus> prevStatuses = new HashMap<>();
        r.booking.getTickets().forEach(t -> prevStatuses.put(t, t.getStatus()));
        Map<PassengerTicket, BigDecimal> prevDiscounts = new HashMap<>();
        repricedDiscounts.keySet().forEach(pt -> prevDiscounts.put(pt, pt.getDiscountAmount()));
        BigDecimal beforeDebt = debt(agency);

        AgencyRequestStatus prevReqStatus = request.getStatus();
        Runnable restoreState = () -> {
            request.setStatus(prevReqStatus);
            r.booking.restoreStatus(prevBookingStatus);
            prevStatuses.forEach(Ticket::restoreStatus);
            prevDiscounts.forEach((pt, oldDiscount) ->
                    pt.setPrice(pt.getFare(), oldDiscount, pt.getPortFee(), pt.getServiceFee()));
            r.booking.recalculateTotal();
            try {
                save(r);
            } catch (RuntimeException ignored) { }
            try {
                agency.getWallet().setCurrentDebt(beforeDebt);
                daos.getAgencyDAO().save(agency.getAgencyCode(), agency);
            } catch (RuntimeException ignored) { }
        };

        AgencyRequestResult[] accepted = new AgencyRequestResult[1];
        persistIntent(new AgencyCommitIntent(request.getRequestId(), "CANCEL", request.getRequestId(),
                agency.getAgencyCode(), r.bookingCode, details.agencyRef(), beforeDebt,
                beforeDebt.subtract(netCredit), null, AgencyRequestType.CANCEL.name(), details,
                request.getPriorityScore(), request.getReceivedAt(),
                toCancel.stream().map(Ticket::getTicketNumber).toList()), agency, r.booking, request);
        try {
            inventory.settle(r.hold.holdId(), unitsOf(r, remaining), () -> {
                try {
                    r.booking.cancelTickets(toCancel);
                } catch (IllegalStateException e) {
                    throw new BookingException("Η ακύρωση δεν επιτρέπεται πια", BookingException.Reason.NOT_CANCELLABLE);
                }
                repricedDiscounts.forEach((pt, newDiscount) ->
                        pt.setPrice(pt.getFare(), newDiscount, pt.getPortFee(), pt.getServiceFee()));
                r.booking.recalculateTotal();
                save(r);
                persistIntent(new AgencyCommitIntent(request.getRequestId(), "CANCEL", request.getRequestId(),
                        agency.getAgencyCode(), r.bookingCode, details.agencyRef(), beforeDebt,
                        beforeDebt.subtract(netCredit), null, AgencyRequestType.CANCEL.name(), details,
                        request.getPriorityScore(), request.getReceivedAt(),
                        toCancel.stream().map(Ticket::getTicketNumber).toList()), agency, r.booking, request);
                applyWallet(agency, beforeDebt.subtract(netCredit));
                accepted[0] = AgencyRequestResult.accepted(request.getRequestId(), r.bookingCode,
                        netCredit.negate(), debt(agency), now);
                persistIntent(new AgencyCommitIntent(request.getRequestId(), "CANCEL", request.getRequestId(),
                        agency.getAgencyCode(), r.bookingCode, details.agencyRef(), beforeDebt, debt(agency),
                        accepted[0], AgencyRequestType.CANCEL.name(), details, request.getPriorityScore(),
                        request.getReceivedAt(), toCancel.stream().map(Ticket::getTicketNumber).toList()),
                        agency, r.booking, request);
                request.setStatus(AgencyRequestStatus.ACCEPTED);
                daos.getAgencyRequestDAO().saveWithResult(request, accepted[0], false);
                daos.getAgencyRequestDAO().completeIntent(request.getRequestId());
            });
        } catch (BookingException | RuntimeException e) {
            restoreState.run();
            abortIntent(request.getRequestId());
            if (e instanceof BookingException be) {
                throw be;
            }
            if (commitFailure(e)) {
                throw new CommitFailed(e);
            }
            throw e;
        }
        return new Outcome(accepted[0], true, restoreState);
    }

    private Outcome settlementWithRollback(AgencyRequest request, AgencyRequestDetails details) {
        Agency agency = request.getAgency();
        Optional<String> rejection = checks.check(facts(AgencyRequestType.SETTLEMENT, agency, false, false, 0, 0,
                BigDecimal.ZERO));
        if (rejection.isPresent()) {
            return Outcome.of(rejected(request, rejection.get()));
        }
        if (details.amount() == null || details.amount().signum() <= 0) {
            return Outcome.of(rejected(request, "Μη έγκυρο ποσό εξόφλησης"));
        }
        String ref = details.paymentReference() == null ? null : details.paymentReference().strip();
        String refKey = agency.getAgencyCode() + "/" + (ref == null || ref.isEmpty()
                ? request.getRequestId() : ref);
        if (settledReferences.contains(refKey)) {
            return Outcome.of(rejected(request, "Ο κωδικός εξόφλησης έχει ήδη καταχωριστεί"));
        }
        BigDecimal beforeDebt = debt(agency);
        persistIntent(new AgencyCommitIntent(request.getRequestId(), "SETTLEMENT", request.getRequestId(),
                agency.getAgencyCode(), null, null, beforeDebt, beforeDebt.subtract(details.amount()),
                null, AgencyRequestType.SETTLEMENT.name(), details, request.getPriorityScore(),
                request.getReceivedAt(), List.of()), agency, null, request);
        applyWallet(agency, beforeDebt.subtract(details.amount()));     // υπερπληρωμή: αρνητική οφειλή = προπληρωμή
        settledReferences.add(refKey);
        AgencyRequestStatus prevReqStatus = request.getStatus();
        AgencyRequestResult accepted = AgencyRequestResult.accepted(request.getRequestId(), null,
                details.amount().negate(), debt(agency), now());
        persistIntent(new AgencyCommitIntent(request.getRequestId(), "SETTLEMENT", request.getRequestId(),
                agency.getAgencyCode(), null, null, beforeDebt, debt(agency), accepted,
                AgencyRequestType.SETTLEMENT.name(), details, request.getPriorityScore(), request.getReceivedAt(),
                List.of()), agency, null, request);
        Runnable rollback = () -> {
            request.setStatus(prevReqStatus);
            settledReferences.remove(refKey);
            try {
                agency.getWallet().setCurrentDebt(beforeDebt);
                daos.getAgencyDAO().save(agency.getAgencyCode(), agency);
            } catch (RuntimeException ignored) { }
            abortIntent(request.getRequestId());
        };
        try {
            request.setStatus(AgencyRequestStatus.ACCEPTED);
            daos.getAgencyRequestDAO().saveWithResult(request, accepted, false);
            daos.getAgencyRequestDAO().completeIntent(request.getRequestId());
        } catch (RuntimeException failure) {
            rollback.run();
            throw new CommitFailed(failure);
        }
        return new Outcome(accepted, true, rollback);
    }

    private static LocalDate syntheticBirthDate(PassengerCategory category, LocalDate departureDate) {
        return switch (category) {
            case INFANT -> departureDate.minusYears(1);
            case CHILD -> departureDate.minusYears(8);
            default -> departureDate.minusYears(30);
        };
    }

    // ---------------------------------------------------------------- έλεγχοι και ποσά

    /** Η αλυσίδα για αίτημα χωρίς δέσμευση του πρακτορείου: απορρίπτει με τον σωστό λόγο. */
    private AgencyRequestResult rejectedByChain(AgencyRequest request, AgencyRequestType type, Agency agency) {
        String reason = checks.check(facts(type, agency, false, false, 0, 0, BigDecimal.ZERO))
                .orElse("Η κράτηση δεν ανήκει στο πρακτορείο");
        return rejected(request, reason);
    }

    private static RequestFacts facts(AgencyRequestType type, Agency agency, boolean ownsBooking, boolean tripBookable,
            int seatsRequested, int seatsAvailable, BigDecimal amount) {
        BigDecimal credit = BigDecimal.ZERO;
        if (agency != null) {
            BigDecimal limit = agency.getWallet().getCreditLimit();
            credit = (limit == null ? BigDecimal.ZERO : limit).subtract(debt(agency));
        }
        return new RequestFacts(type, agency != null, ownsBooking, tripBookable, seatsRequested, seatsAvailable,
                amount, credit);
    }

    /** Οι επιβάτες και τα οχήματα του ISSUE πρέπει να χωρούν σε ό,τι δεσμεύτηκε στο RESERVE. */
    private static void requireFitsReservation(Reservation r, List<Passenger> passengers, List<Vehicle> vehicles) {
        if (passengers.stream().allMatch(p -> p.accommodationIndex() == null)) {
            throw new IllegalArgumentException("χρειάζεται τουλάχιστον ένας επιβάτης με θέση");
        }
        List<Accommodation> lines = r.reserved.accommodations();
        Set<Integer> indexes = new HashSet<>();
        Map<String, Integer> perUnit = new HashMap<>();       // "γραμμή" ή "γραμμή/καμπίνα" → επιβάτες
        int infants = 0;
        boolean hasAdult = false;
        for (Passenger p : passengers) {
            if (!indexes.add(p.index())) {
                throw new IllegalArgumentException("ο επιβάτης " + p.index() + " υπάρχει δύο φορές");
            }
            if (p.category() != PassengerCategory.INFANT && p.category() != PassengerCategory.CHILD) {
                hasAdult = true;
            }
            Integer line = p.accommodationIndex();
            if (line == null) {
                if (p.category() != PassengerCategory.INFANT) {
                    throw new IllegalArgumentException("μόνο βρέφος ταξιδεύει χωρίς θέση");
                }
                infants++;
                continue;
            }
            if (p.category() == PassengerCategory.INFANT) {
                throw new IllegalArgumentException("Τα βρέφη ταξιδεύουν χωρίς θέση ή κλίνη");
            }
            if (line < 0 || line >= lines.size()) {
                throw new IllegalArgumentException("ο επιβάτης " + p.index() + " δείχνει σε άγνωστη γραμμή θέσεων");
            }
            Accommodation reserved = lines.get(line);
            if (isCabin(reserved.category())) {
                if (p.cabinNo() == null || p.cabinNo() < 1 || p.cabinNo() > reserved.quantity()) {
                    throw new IllegalArgumentException("ο επιβάτης " + p.index() + " δείχνει σε άγνωστη καμπίνα");
                }
                if (perUnit.merge(line + "/" + p.cabinNo(), 1, Integer::sum) > reserved.occupantsPerCabin()) {
                    throw new IllegalArgumentException("η καμπίνα " + p.cabinNo() + " γέμισε");
                }
            } else if (perUnit.merge(String.valueOf(line), 1, Integer::sum) > reserved.quantity()) {
                throw new IllegalArgumentException("περισσότεροι επιβάτες από τις δεσμευμένες θέσεις");
            }
        }
        if (infants > 0 && !hasAdult) {
            throw new IllegalArgumentException("Βρέφος δεν ταξιδεύει χωρίς ενήλικο συνοδό");
        }
        if (infants > r.reserved.infantsWithoutSeat()) {
            throw new IllegalArgumentException("περισσότερα βρέφη χωρίς θέση από όσα δηλώθηκαν");
        }
        Map<VehicleCategory, Integer> reservedVehicles = new EnumMap<>(VehicleCategory.class);
        for (VehicleCount count : r.reserved.vehicleCounts()) {
            reservedVehicles.merge(count.category(), count.quantity(), Integer::sum);
        }
        Set<Integer> vehicleIndexes = new HashSet<>();
        for (Vehicle v : vehicles) {
            if (!vehicleIndexes.add(v.index())) {
                throw new IllegalArgumentException("το όχημα " + v.index() + " υπάρχει δύο φορές");
            }
            if (reservedVehicles.merge(v.category(), -1, Integer::sum) < 0) {
                throw new IllegalArgumentException("το όχημα " + v.plateNumber() + " δεν δεσμεύτηκε");
            }
            positionOf(passengers, v.driverIndex());
        }
    }

    /**
     * Ναύλος, έκπτωση και λιμενικά ανά εισιτήριο (επιβάτες και μετά οχήματα, όπως η κράτηση).
     * Η καμπίνα χρεώνεται μία φορά: ο ναύλος της μοιράζεται ισόποσα στους επιβάτες της, και κάθε
     * έκπτωση εφαρμόζεται στη «μερίδα» του επιβάτη (συνέντευξη εμπορικής διευθύντριας).
     */
    private static List<BigDecimal[]> agencyPrices(Reservation r, List<Passenger> passengers, PriceQuote quote) {
        Map<String, List<Integer>> cabinOccupants = new HashMap<>();
        for (int i = 0; i < passengers.size(); i++) {
            Passenger p = passengers.get(i);
            if (p.category() != PassengerCategory.INFANT && p.accommodationIndex() != null
                    && p.cabinNo() != null && isCabin(seatOf(r, p))) {
                cabinOccupants.computeIfAbsent(p.accommodationIndex() + "/" + p.cabinNo(), ignored -> new ArrayList<>())
                        .add(i);
            }
        }
        List<BigDecimal[]> prices = new ArrayList<>();
        for (int i = 0; i < passengers.size(); i++) {
            Passenger p = passengers.get(i);
            PriceQuote.PassengerPrice line = quote.passengers().get(i);
            if (p.category() == PassengerCategory.INFANT) {
                prices.add(new BigDecimal[] {BigDecimal.ZERO.setScale(2), BigDecimal.ZERO.setScale(2), line.portFee()});
            } else if (p.accommodationIndex() != null && p.cabinNo() != null && isCabin(seatOf(r, p))) {
                List<Integer> group = cabinOccupants.get(p.accommodationIndex() + "/" + p.cabinNo());
                BigDecimal share = BigDecimal.valueOf(group.size());
                BigDecimal fareEach = line.fare().divide(share, 2, RoundingMode.DOWN);
                BigDecimal discountEach = line.discount().divide(share, 2, RoundingMode.DOWN);
                boolean lastInCabin = group.get(group.size() - 1) == i;
                BigDecimal fare = lastInCabin
                        ? line.fare().subtract(fareEach.multiply(share.subtract(BigDecimal.ONE)))
                        : fareEach;
                BigDecimal discount = lastInCabin
                        ? line.discount().subtract(discountEach.multiply(share.subtract(BigDecimal.ONE)))
                        : discountEach;
                prices.add(new BigDecimal[] {fare, discount, line.portFee()});
            } else {
                prices.add(new BigDecimal[] {line.fare(), line.discount(), line.portFee()});
            }
        }
        for (PriceQuote.VehiclePrice vehicle : quote.vehicles()) {
            prices.add(new BigDecimal[] {vehicle.fare(), BigDecimal.ZERO, BigDecimal.ZERO});
        }
        return prices;
    }

    /** Προμήθεια: ποσοστό του πρακτορείου επί του εκπτωμένου ναύλου, χωρίς λιμενικά (κανόνας 18). */
    private static BigDecimal commission(Agency agency, List<BigDecimal[]> prices) {
        BigDecimal fares = BigDecimal.ZERO;
        for (BigDecimal[] price : prices) {
            fares = fares.add(price[0].subtract(price[1]));
        }
        return fares.multiply(rate(agency)).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Το ποσό που πιστώνεται για ένα εισιτήριο: η επιστροφή μείον η προμήθεια που αναλογεί στο
     * ναύλο της (το πρακτορείο κρατά προμήθεια μόνο για ό,τι μένει πληρωμένο).
     */
    private static BigDecimal net(Reservation r, Ticket ticket, BigDecimal refund) {
        BigDecimal refundedFare = refund.subtract(ticket.getPortFee()).max(BigDecimal.ZERO);
        return refund.subtract(refundedFare.multiply(rate(r.agency))).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal rate(Agency agency) {
        BigDecimal percent = agency.getCommissionRate();
        return percent == null ? BigDecimal.ZERO : percent.movePointLeft(2);          // 8.00 → 0.08
    }

    // ---------------------------------------------------------------- μονάδες αποθέματος

    /** Οι μονάδες του RESERVE: μία ανά θέση, καμπίνα (όχι ανά επιβάτη της) ή χώρο γκαράζ. */
    private static InventoryRequest unitsOf(AgencyRequestDetails details) {
        Map<SeatCategory, Integer> seats = new EnumMap<>(SeatCategory.class);
        for (Accommodation line : details.accommodations()) {
            seats.merge(line.category(), line.quantity(), Integer::sum);
        }
        List<VehicleRequest> vehicles = new ArrayList<>();
        for (VehicleCount count : details.vehicleCounts()) {
            for (int i = 0; i < count.quantity(); i++) {
                // Στη δέσμευση δεν υπάρχουν ακόμη πινακίδες: προσωρινή, ώσπου να έρθει το ISSUE.
                vehicles.add(new VehicleRequest(count.category(), details.agencyRef() + "-" + (vehicles.size() + 1), 0));
            }
        }
        return new InventoryRequest(seatRequests(seats), vehicles);
    }

    /** Οι μονάδες που χρησιμοποιούν τα δοσμένα εισιτήρια· κενό αν δεν μένει καμία. */
    private static Optional<InventoryRequest> unitsOf(Reservation r, List<Ticket> tickets) {
        Map<SeatCategory, Integer> seats = new EnumMap<>(SeatCategory.class);
        Set<String> cabins = new HashSet<>();
        List<VehicleRequest> vehicles = new ArrayList<>();
        for (Ticket ticket : tickets) {
            if (ticket instanceof VehicleTicket vehicle) {
                vehicles.add(new VehicleRequest(vehicle.getVehicleCategory(), vehicle.getLicensePlate(), 0));
            } else if (!r.withoutSeat.contains(ticket)) {
                PassengerTicket passenger = (PassengerTicket) ticket;
                String cabin = r.cabinOf.get(passenger);
                if (cabin == null || cabins.add(cabin)) {         // μια καμπίνα μετρά μία φορά
                    seats.merge(passenger.getSeatCategory(), 1, Integer::sum);
                }
            }
        }
        if (seats.isEmpty() && vehicles.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new InventoryRequest(seatRequests(seats), vehicles));
    }

    private static List<SeatRequest> seatRequests(Map<SeatCategory, Integer> seats) {
        List<SeatRequest> requests = new ArrayList<>();
        seats.forEach((category, count) -> requests.add(new SeatRequest(category, count)));
        return requests;
    }

    private static Map<VehicleCategory, Integer> countByCategory(List<VehicleRequest> vehicles) {
        Map<VehicleCategory, Integer> counts = new LinkedHashMap<>();
        for (VehicleRequest vehicle : vehicles) {
            counts.merge(vehicle.category(), 1, Integer::sum);
        }
        return counts;
    }

    // ---------------------------------------------------------------- βοηθητικά

    private Reservation find(Agency agency, String agencyRef) {
        return agency == null || agencyRef == null ? null : reservations.get(key(agency, agencyRef));
    }

    private static String key(Agency agency, String agencyRef) {
        return agency.getAgencyCode() + "/" + agencyRef;
    }

    /** Η κατηγορία θέσης του επιβάτη· το βρέφος χωρίς θέση γράφεται ως κατάστρωμα, χωρίς μονάδα. */
    private static SeatCategory seatOf(Reservation r, Passenger p) {
        return p.accommodationIndex() == null ? SeatCategory.DECK
                : r.reserved.accommodations().get(p.accommodationIndex()).category();
    }

    private static boolean isCabin(SeatCategory category) {
        return category == SeatCategory.CABIN_2_BED || category == SeatCategory.CABIN_4_BED;
    }

    /** Η θέση του επιβάτη με το δοσμένο index του πρακτορείου στη λίστα. */
    private static int positionOf(List<Passenger> passengers, int index) {
        for (int i = 0; i < passengers.size(); i++) {
            if (passengers.get(i).index() == index) {
                return i;
            }
        }
        throw new IllegalArgumentException("ο οδηγός " + index + " δεν είναι επιβάτης");
    }

    private static List<Ticket> active(Reservation r) {
        return r.booking.getTickets().stream().filter(t -> t.getStatus() == TicketStatus.ACTIVE).toList();
    }

    private static List<Ticket> selected(Reservation r, AgencyRequestDetails details) {
        if (new HashSet<>(details.passengerIndexes()).size() != details.passengerIndexes().size()
                || new HashSet<>(details.vehicleIndexes()).size() != details.vehicleIndexes().size()) {
            throw new IllegalArgumentException("το ίδιο εισιτήριο ζητήθηκε δύο φορές");
        }
        List<Ticket> tickets = new ArrayList<>();
        for (int index : details.passengerIndexes()) {
            tickets.add(activeOrFail(r.passengers.get(index), "επιβάτη " + index));
        }
        for (int index : details.vehicleIndexes()) {
            tickets.add(activeOrFail(r.vehicles.get(index), "οχήματος " + index));
        }
        // Η καμπίνα ακυρώνεται ολόκληρη (κανόνας 15): μαζί και οι συνεπιβάτες της.
        for (Map.Entry<PassengerTicket, String> cabin : r.cabinOf.entrySet()) {
            boolean sameCabin = tickets.stream().anyMatch(t -> cabin.getValue().equals(r.cabinOf.get(t)));
            if (sameCabin && !tickets.contains(cabin.getKey()) && cabin.getKey().getStatus() == TicketStatus.ACTIVE) {
                tickets.add(cabin.getKey());
            }
        }
        return tickets;
    }

    private static Ticket activeOrFail(Ticket ticket, String what) {
        if (ticket == null || ticket.getStatus() != TicketStatus.ACTIVE) {
            throw new IllegalArgumentException("δεν υπάρχει ενεργό εισιτήριο " + what);
        }
        return ticket;
    }

    private void releaseQuietly(Reservation r) {
        try {
            inventory.release(r.hold.holdId());
        } catch (BookingException e) {
            // είχε ήδη λήξει: οι θέσεις είναι ήδη ελεύθερες
        }
        discardHold(r);
    }

    private void discardHold(Reservation r) {
        reservations.values().remove(r);
        if (r.booking == null) {
            daos.getBookingDAO().deleteAgencyHold(r.bookingCode);
        }
    }

    private void addDebt(Agency agency, BigDecimal amount) {
        applyWallet(agency, debt(agency).add(amount));
    }

    private void applyWallet(Agency agency, BigDecimal after) {
        BigDecimal before = agency.getWallet().getCurrentDebt();
        agency.getWallet().setCurrentDebt(after);
        try {
            daos.getAgencyDAO().save(agency.getAgencyCode(), agency);    // με JSON DAO: το wallet γράφεται στο αρχείο
        } catch (RuntimeException e) {
            agency.getWallet().setCurrentDebt(before);                   // μνήμη και αρχείο μένουν ίδια
            throw e;
        }
    }

    /** Ποσότητες θετικές, επιβάτες καμπίνας από 1 ως τις κλίνες της, βρέφη χωρίς θέση όχι αρνητικά. */
    private static void requireValidReservation(AgencyRequestDetails details) {
        if (details.infantsWithoutSeat() < 0) {
            throw new IllegalArgumentException("αρνητικός αριθμός βρεφών");
        }
        for (Accommodation line : details.accommodations()) {
            int beds = line.category() == SeatCategory.CABIN_2_BED ? 2 : line.category() == SeatCategory.CABIN_4_BED ? 4 : 1;
            if (line.quantity() <= 0 || line.occupantsPerCabin() < 1 || line.occupantsPerCabin() > beds) {
                throw new IllegalArgumentException("μη έγκυρη γραμμή θέσεων " + line.category());
            }
        }
        for (VehicleCount count : details.vehicleCounts()) {
            if (count.quantity() <= 0) {
                throw new IllegalArgumentException("μη έγκυρος αριθμός οχημάτων " + count.category());
            }
        }
    }

    private static BigDecimal debt(Agency agency) {
        BigDecimal debt = agency.getWallet().getCurrentDebt();
        return debt == null ? BigDecimal.ZERO : debt;
    }

    private String newBookingCode() {
        var activeCodes = reservations.values().stream().map(reservation -> reservation.bookingCode).toList();
        String code;
        do {
            code = String.format("AG%04d", nextCode++);              // εξαψήφιος, π.χ. AG0001
        } while (activeCodes.contains(code) || daos.getBookingDAO().findById(code).isPresent());
        return code;
    }

    private static int minutesUntil(LocalDateTime expiry) {
        return (int) Math.max(1, Duration.between(now(), expiry).toMinutes());
    }

    private static AgencyRequestResult rejected(AgencyRequest request, String reason) {
        return AgencyRequestResult.rejected(request.getRequestId(), reason, now());
    }

    private static LocalDateTime now() {
        return SystemClock.getInstance().now();
    }

    private SystemConfig cancelConfig() {
        if (inventory instanceof TripInventoryService tripInventory) {
            return tripInventory.systemConfig();
        }
        return systemConfig == null ? DEFAULT_CONFIG : systemConfig;
    }

    private void persistIntent(AgencyCommitIntent intent, Agency agency, Booking booking, AgencyRequest request) {
        daos.getAgencyRequestDAO().saveIntent(intent);
        AgencyRequest stored = request;
        if (stored == null) {
            stored = daos.getAgencyRequestDAO().findById(intent.intentId()).orElseGet(() -> {
                AgencyRequestType type = intent.requestType() == null ? AgencyRequestType.CANCEL
                        : AgencyRequestType.valueOf(intent.requestType());
                AgencyRequest created = new AgencyRequest(intent.intentId(), type, intent.priorityScore(),
                        intent.receivedAt() == null ? now() : intent.receivedAt(), AgencyRequestStatus.RECEIVED);
                created.setDetails(intent.details());
                if (agency != null && !synthetic(intent.intentId())) {
                    agency.addRequest(created);
                }
                return created;
            });
        }
        stored.setStatus(AgencyRequestStatus.RECEIVED);
        if (intent.details() != null) {
            stored.setDetails(intent.details());
        }
        if (booking != null) {
            stored.setBooking(booking);
        }
        daos.getAgencyRequestDAO().save(intent.intentId(), stored);
    }

    private void abortIntent(String intentId) {
        daos.getAgencyRequestDAO().deleteIntent(intentId);
        daos.getAgencyRequestDAO().findById(intentId).ifPresent(stored -> {
            if (stored.getStatus() == AgencyRequestStatus.RECEIVED) {
                daos.getAgencyRequestDAO().delete(intentId);
            }
        });
    }

    private AgencyCommitIntent intent(String intentId) {
        for (AgencyCommitIntent pending : daos.getAgencyRequestDAO().intents()) {
            if (intentId.equals(pending.intentId())) {
                return enrich(pending);
            }
        }
        return daos.getAgencyRequestDAO().findById(intentId)
                .filter(stored -> stored.getStatus() == AgencyRequestStatus.RECEIVED)
                .map(this::intentFromStored)
                .orElse(null);
    }

    private AgencyCommitIntent enrich(AgencyCommitIntent pending) {
        if (pending == null) {
            return null;
        }
        String bookingCode = pending.bookingCode();
        if (bookingCode == null && pending.agencyRef() != null && pending.agencyCode() != null) {
            Agency agency = daos.getAgencyDAO().findById(pending.agencyCode()).orElse(null);
            if (agency != null) {
                Reservation reservation = reservations.get(key(agency, pending.agencyRef()));
                if (reservation != null) {
                    bookingCode = reservation.bookingCode;
                }
            }
            if (bookingCode == null) {
                for (BookingDAO.AgencyHold hold : daos.getBookingDAO().agencyHolds()) {
                    if (pending.agencyCode().equals(hold.agencyCode())
                            && hold.details() != null
                            && pending.agencyRef().equals(hold.details().agencyRef())) {
                        bookingCode = hold.bookingCode();
                        break;
                    }
                }
            }
            if (bookingCode == null) {
                for (Booking booking : daos.getBookingDAO().findAll()) {
                    if (booking.getAgency() != null
                            && pending.agencyCode().equals(booking.getAgency().getAgencyCode())
                            && daos.getBookingDAO().agencyRecovery(booking.getBookingCode())
                                    .map(BookingDAO.AgencyRecovery::agencyRef)
                                    .filter(pending.agencyRef()::equals)
                                    .isPresent()) {
                        bookingCode = booking.getBookingCode();
                        break;
                    }
                }
            }
        }
        BigDecimal after = pending.walletAfter();
        if (after == null || (pending.priorityScore() != null && after.compareTo(pending.priorityScore()) == 0
                && pending.walletBefore() != null && after.compareTo(pending.walletBefore()) != 0
                && pending.result() == null && !synthetic(pending.intentId()))) {
            AgencyRequest stored = pending.requestId() == null ? null
                    : daos.getAgencyRequestDAO().findById(pending.requestId()).orElse(null);
            if (stored != null) {
                after = walletAfterOf(pending.kind(), stored, pending.walletBefore(), bookingCode,
                        pending.agencyCode());
            } else if ("ISSUE".equals(pending.kind()) && bookingCode != null && pending.walletBefore() != null
                    && pending.agencyCode() != null) {
                Booking booking = daos.getBookingDAO().findById(bookingCode).orElse(null);
                Agency agency = daos.getAgencyDAO().findById(pending.agencyCode()).orElse(null);
                if (booking != null && agency != null) {
                    after = pending.walletBefore().add(chargeOf(booking, agency));
                }
            } else if ("SETTLEMENT".equals(pending.kind()) && pending.walletBefore() != null
                    && pending.details() != null && pending.details().amount() != null) {
                after = pending.walletBefore().subtract(pending.details().amount());
            } else if ("RESERVE".equals(pending.kind()) || "BOOK".equals(pending.kind())) {
                after = pending.walletBefore();
            }
        }
        if (Objects.equals(bookingCode, pending.bookingCode()) && Objects.equals(after, pending.walletAfter())) {
            return pending;
        }
        return new AgencyCommitIntent(pending.intentId(), pending.kind(), pending.requestId(), pending.agencyCode(),
                bookingCode, pending.agencyRef(), pending.walletBefore(), after, pending.result(),
                pending.requestType(), pending.details(), pending.priorityScore(), pending.receivedAt(),
                pending.ticketNumbers());
    }

    private AgencyCommitIntent intentFromStored(AgencyRequest stored) {
        BigDecimal before = daos.getAgencyRequestDAO().commitWalletBefore(stored.getRequestId()).orElse(null);
        Agency agency = agencyOf(null, stored);
        String agencyCode = agency == null ? null : agency.getAgencyCode();
        String bookingCode = stored.getBooking() == null ? null : stored.getBooking().getBookingCode();
        if (bookingCode == null && stored.getDetails() != null && stored.getDetails().agencyRef() != null
                && agency != null) {
            Reservation reservation = reservations.get(key(agency, stored.getDetails().agencyRef()));
            if (reservation != null) {
                bookingCode = reservation.bookingCode;
            }
        }
        String agencyRef = stored.getDetails() == null ? null : stored.getDetails().agencyRef();
        String kind = synthetic(stored.getRequestId())
                ? stored.getRequestId().startsWith("~NO_SHOW~") ? "NO_SHOW" : "TRIP_CANCEL"
                : stored.getRequestType() == null ? "REQUEST" : stored.getRequestType().name();
        BigDecimal after = synthetic(stored.getRequestId()) ? stored.getPriorityScore()
                : walletAfterOf(kind, stored, before, bookingCode, agencyCode);
        return new AgencyCommitIntent(stored.getRequestId(), kind, stored.getRequestId(), agencyCode, bookingCode,
                agencyRef, before, after, null,
                stored.getRequestType() == null ? null : stored.getRequestType().name(),
                stored.getDetails(), stored.getPriorityScore(), stored.getReceivedAt(), List.of());
    }

    private BigDecimal walletAfterOf(String kind, AgencyRequest stored, BigDecimal before, String bookingCode,
            String agencyCode) {
        Agency agency = agencyOf(agencyCode, stored);
        if (before == null) {
            return agency == null ? null : debt(agency);
        }
        if ("SETTLEMENT".equals(kind) && stored.getDetails() != null && stored.getDetails().amount() != null) {
            return before.subtract(stored.getDetails().amount());
        }
        if ("RESERVE".equals(kind) || "BOOK".equals(kind)) {
            return before;
        }
        if ("ISSUE".equals(kind) && bookingCode != null) {
            Booking booking = daos.getBookingDAO().findById(bookingCode).orElse(null);
            if (booking != null && agency != null) {
                return before.add(chargeOf(booking, agency));
            }
        }
        if ("CANCEL".equals(kind) && bookingCode != null && agency != null) {
            Booking booking = daos.getBookingDAO().findById(bookingCode).orElse(null);
            Reservation reservation = stored.getDetails() == null || stored.getDetails().agencyRef() == null
                    ? null : reservations.get(key(agency, stored.getDetails().agencyRef()));
            if (booking != null && reservation != null) {
                BigDecimal credit = BigDecimal.ZERO;
                for (Ticket ticket : booking.getTickets()) {
                    if (ticket.getStatus() != TicketStatus.ACTIVE) {
                        credit = credit.add(net(reservation, ticket, refunds.refund(ticket, reservation.trip, now())));
                    }
                }
                if (credit.signum() > 0) {
                    return before.subtract(credit);
                }
            }
        }
        if (agency != null && debt(agency).compareTo(before) != 0) {
            return debt(agency);
        }
        return before;
    }

    private Agency agencyOf(String agencyCode, AgencyRequest stored) {
        if (agencyCode != null) {
            Agency found = daos.getAgencyDAO().findById(agencyCode).orElse(null);
            if (found != null) {
                return found;
            }
        }
        if (stored != null && stored.getAgency() != null) {
            return stored.getAgency();
        }
        if (stored != null && stored.getBooking() != null && stored.getBooking().getAgency() != null) {
            return stored.getBooking().getAgency();
        }
        if (stored != null) {
            for (Agency agency : daos.getAgencyDAO().findAll()) {
                for (AgencyRequest request : agency.getRequests()) {
                    if (stored.getRequestId().equals(request.getRequestId())) {
                        return agency;
                    }
                }
            }
        }
        return null;
    }

    private static BigDecimal chargeOf(Booking booking, Agency agency) {
        BigDecimal charge = BigDecimal.ZERO;
        BigDecimal fares = BigDecimal.ZERO;
        for (Ticket ticket : booking.getTickets()) {
            charge = charge.add(ticket.getFare().subtract(ticket.getDiscountAmount()).add(ticket.getPortFee()));
            fares = fares.add(ticket.getFare().subtract(ticket.getDiscountAmount()));
        }
        return charge.subtract(fares.multiply(rate(agency)).setScale(2, RoundingMode.HALF_UP))
                .setScale(2, RoundingMode.HALF_UP);
    }

    private void recoverPendingCommits(boolean completeRequests) {
        if (inventory instanceof TripInventoryService service) {
            for (Booking booking : daos.getBookingDAO().findAll()) {
                if (booking.getAgency() != null && daos.getBookingDAO().agencyRecovery(booking.getBookingCode())
                        .map(saved -> !reservations.containsKey(key(booking.getAgency(), saved.agencyRef())))
                        .orElse(false)) {
                    daos.getBookingDAO().agencyRecovery(booking.getBookingCode())
                            .ifPresent(saved -> recover(service, booking, saved));
                }
            }
        }
        List<AgencyCommitIntent> pending = new ArrayList<>();
        for (AgencyCommitIntent intent : daos.getAgencyRequestDAO().intents()) {
            pending.add(enrich(intent));
        }
        for (AgencyRequest stored : daos.getAgencyRequestDAO().findAll()) {
            if (stored.getStatus() == AgencyRequestStatus.RECEIVED
                    && pending.stream().noneMatch(intent -> stored.getRequestId().equals(intent.intentId()))) {
                pending.add(intentFromStored(stored));
            }
        }
        for (AgencyCommitIntent intent : pending) {
            if (intent.requestId() != null && !synthetic(intent.requestId())) {
                AgencyRequest stored = daos.getAgencyRequestDAO().findById(intent.requestId()).orElse(null);
                if (stored != null && (stored.getStatus() == AgencyRequestStatus.ACCEPTED
                        || stored.getStatus() == AgencyRequestStatus.REJECTED)) {
                    if (stored.getStatus() == AgencyRequestStatus.ACCEPTED) {
                        daos.getAgencyRequestDAO().completeIntent(intent.intentId());
                    } else {
                        daos.getAgencyRequestDAO().deleteIntent(intent.intentId());
                    }
                    continue;
                }
            }
            recoverIntent(intent, completeRequests);
        }
        if (inventory instanceof TripInventoryService service) {
            for (Booking booking : daos.getBookingDAO().findAll()) {
                if (booking.getAgency() != null && !reservations.containsKey(
                        key(booking.getAgency(), daos.getBookingDAO().agencyRecovery(booking.getBookingCode())
                                .map(BookingDAO.AgencyRecovery::agencyRef).orElse("")))) {
                    daos.getBookingDAO().agencyRecovery(booking.getBookingCode())
                            .ifPresent(saved -> recover(service, booking, saved));
                }
            }
        }
    }

    private void recoverIntent(AgencyCommitIntent intent, boolean completeRequests) {
        if (intent == null || intent.kind() == null) {
            return;
        }
        Agency agency = intent.agencyCode() == null ? null
                : daos.getAgencyDAO().findById(intent.agencyCode()).orElse(null);
        switch (intent.kind()) {
            case "NO_SHOW" -> recoverNoShow(intent, agency);
            case "TRIP_CANCEL" -> recoverTripCancel(intent, agency);
            case "RESERVE", "BOOK" -> recoverReserve(intent, agency, completeRequests);
            case "ISSUE" -> recoverIssue(intent, agency, completeRequests);
            case "CANCEL" -> recoverCancel(intent, agency, completeRequests);
            case "SETTLEMENT" -> recoverSettlement(intent, agency, completeRequests);
            default -> {
            }
        }
    }

    private void recoverNoShow(AgencyCommitIntent intent, Agency agency) {
        Booking booking = intent.bookingCode() == null ? null
                : daos.getBookingDAO().findById(intent.bookingCode()).orElse(null);
        if (booking != null) {
            boolean changed = false;
            for (Ticket ticket : booking.getTickets()) {
                if (ticket.getStatus() == TicketStatus.ACTIVE
                        && (intent.ticketNumbers().isEmpty() || intent.ticketNumbers().contains(ticket.getTicketNumber()))
                        && !ticket.isPresent()) {
                    ticket.restoreStatus(TicketStatus.NO_SHOW);
                    changed = true;
                }
            }
            if (changed) {
                daos.getBookingDAO().save(booking.getBookingCode(), booking);
            }
        }
        if (agency != null && intent.walletAfter() != null) {
            applyWallet(agency, intent.walletAfter());
        }
        daos.getAgencyRequestDAO().completeIntent(intent.intentId());
        deleteSynthetic(intent.intentId());
    }

    private void recoverTripCancel(AgencyCommitIntent intent, Agency agency) {
        Booking booking = intent.bookingCode() == null ? null
                : daos.getBookingDAO().findById(intent.bookingCode()).orElse(null);
        if (booking != null && booking.getStatus() == BookingStatus.CONFIRMED) {
            booking.tripCancelled();
            daos.getBookingDAO().save(booking.getBookingCode(), booking);
        }
        if (agency != null && intent.walletAfter() != null) {
            applyWallet(agency, intent.walletAfter());
        }
        Reservation reservation = agency == null || intent.agencyRef() == null ? null
                : reservations.get(key(agency, intent.agencyRef()));
        if (reservation != null && reservation.booking != null
                && reservation.booking.getStatus() == BookingStatus.CONFIRMED) {
            reservation.booking.tripCancelled();
            save(reservation);
        }
        daos.getAgencyRequestDAO().completeIntent(intent.intentId());
        deleteSynthetic(intent.intentId());
    }

    private void recoverReserve(AgencyCommitIntent intent, Agency agency, boolean completeRequests) {
        if (agency != null) {
            repairWallet(agency, intent);
        }
        if (completeRequests) {
            completeRequest(intent, agency);
        }
    }

    private void recoverIssue(AgencyCommitIntent intent, Agency agency, boolean completeRequests) {
        if (agency != null && issueApplied(intent)) {
            repairWallet(agency, intent);
        }
        if (completeRequests && issueApplied(intent)) {
            completeRequest(intent, agency);
        }
    }

    private void recoverCancel(AgencyCommitIntent intent, Agency agency, boolean completeRequests) {
        if (agency != null && cancelApplied(intent)) {
            repairWallet(agency, intent);
        }
        if (completeRequests && cancelApplied(intent)) {
            completeRequest(intent, agency);
        }
    }

    private void recoverSettlement(AgencyCommitIntent intent, Agency agency, boolean completeRequests) {
        if (agency != null) {
            repairWallet(agency, intent);
            rememberSettlement(intent, agency);
        }
        if (completeRequests) {
            completeRequest(intent, agency);
        }
    }

    private AgencyRequestResult resumeIfPending(AgencyRequest request) {
        AgencyCommitIntent pending = intent(request.getRequestId());
        if (pending == null) {
            return null;
        }
        Agency agency = request.getAgency();
        recoverIntent(pending, false);
        AgencyCommitIntent current = intent(request.getRequestId());
        if (current == null) {
            current = intentFromStored(request);
        }
        final AgencyCommitIntent resume = current;
        if ("ISSUE".equals(resume.kind()) && !issueApplied(resume)) {
            return null;
        }
        if (("RESERVE".equals(resume.kind()) || "BOOK".equals(resume.kind()))
                && daos.getBookingDAO().agencyHolds().stream()
                        .noneMatch(hold -> matchesHold(resume, hold))
                && (resume.bookingCode() == null
                        || daos.getBookingDAO().findById(resume.bookingCode()).isEmpty())) {
            abortIntent(request.getRequestId());
            return null;
        }
        if ("CANCEL".equals(resume.kind()) && !cancelApplied(resume)
                && resume.bookingCode() != null) {
            if (daos.getBookingDAO().findById(resume.bookingCode()).isPresent()) {
                return null;
            }
            reservations.values().stream().filter(r -> r.booking == null && matchesReservation(resume, r))
                    .toList().forEach(this::releaseQuietly);
            daos.getBookingDAO().agencyHolds().stream().filter(hold -> matchesHold(resume, hold))
                    .forEach(hold -> daos.getBookingDAO().deleteAgencyHold(hold.bookingCode()));
        }
        repairWallet(agency, resume);
        if ("SETTLEMENT".equals(resume.kind())) {
            rememberSettlement(resume, agency);
        }
        AgencyRequestResult result = resume.result() != null ? resume.result()
                : AgencyRequestResult.accepted(request.getRequestId(), resume.bookingCode(),
                        resume.walletAfter() == null || resume.walletBefore() == null ? null
                                : resume.walletAfter().subtract(resume.walletBefore()),
                        resume.walletAfter() == null ? debt(agency) : resume.walletAfter(), now());
        request.setStatus(AgencyRequestStatus.ACCEPTED);
        if (resume.bookingCode() != null) {
            daos.getBookingDAO().findById(resume.bookingCode()).ifPresent(request::setBooking);
        }
        daos.getAgencyRequestDAO().saveWithResult(request, result, false);
        daos.getAgencyRequestDAO().completeIntent(request.getRequestId());
        if ("ISSUE".equals(resume.kind()) && resume.bookingCode() != null) {
            daos.getBookingDAO().deleteAgencyHold(resume.bookingCode());
        }
        return result;
    }

    private void completeRequest(AgencyCommitIntent intent, Agency agency) {
        if (intent.requestId() == null || synthetic(intent.requestId())) {
            return;
        }
        AgencyRequest stored = daos.getAgencyRequestDAO().findById(intent.requestId()).orElse(null);
        if (stored == null) {
            return;
        }
        AgencyRequestResult result = intent.result() != null ? intent.result()
                : AgencyRequestResult.accepted(intent.requestId(), intent.bookingCode(),
                        intent.walletAfter() == null || intent.walletBefore() == null ? null
                                : intent.walletAfter().subtract(intent.walletBefore()),
                        intent.walletAfter(), now());
        stored.setStatus(AgencyRequestStatus.ACCEPTED);
        daos.getAgencyRequestDAO().saveWithResult(stored, result, false);
        daos.getAgencyRequestDAO().completeIntent(intent.intentId());
        processed.add(intent.requestId());
        if (agency != null && stored.getAgency() == null) {
            agency.addRequest(stored);
        }
    }

    private void repairWallet(Agency agency, AgencyCommitIntent intent) {
        if (agency == null || intent.walletAfter() == null) {
            return;
        }
        if (intent.walletBefore() != null && debt(agency).compareTo(intent.walletBefore()) == 0
                && intent.walletAfter().compareTo(intent.walletBefore()) != 0
                && !walletAlreadyMoved(intent)) {
            applyWallet(agency, intent.walletAfter());
            return;
        }
        if (debt(agency).compareTo(intent.walletAfter()) != 0 && walletAlreadyMoved(intent)) {
            applyWallet(agency, intent.walletAfter());
        } else if (debt(agency).compareTo(intent.walletBefore() == null ? debt(agency) : intent.walletBefore()) != 0) {
            applyWallet(agency, intent.walletAfter());
        } else if (intent.walletBefore() != null && debt(agency).compareTo(intent.walletBefore()) == 0
                && operationAlreadyVisible(intent)) {
            applyWallet(agency, intent.walletAfter());
        }
    }

    private boolean walletAlreadyMoved(AgencyCommitIntent intent) {
        Agency agency = intent.agencyCode() == null ? null
                : daos.getAgencyDAO().findById(intent.agencyCode()).orElse(null);
        return agency != null && intent.walletBefore() != null
                && debt(agency).compareTo(intent.walletBefore()) != 0;
    }

    private boolean operationAlreadyVisible(AgencyCommitIntent intent) {
        return issueApplied(intent) || cancelApplied(intent)
                || "SETTLEMENT".equals(intent.kind())
                || "RESERVE".equals(intent.kind()) || "BOOK".equals(intent.kind());
    }

    private boolean issueApplied(AgencyCommitIntent intent) {
        return intent.bookingCode() != null && daos.getBookingDAO().findById(intent.bookingCode()).isPresent();
    }

    private static boolean matchesReservation(AgencyCommitIntent intent, Reservation reservation) {
        return matchesReservationIdentity(intent, reservation.agency.getAgencyCode(), reservation.bookingCode,
                reservation.agencyRef);
    }

    private static boolean matchesHold(AgencyCommitIntent intent, BookingDAO.AgencyHold hold) {
        return matchesReservationIdentity(intent, hold.agencyCode(), hold.bookingCode(),
                hold.details() == null ? null : hold.details().agencyRef());
    }

    private static boolean matchesReservationIdentity(AgencyCommitIntent intent, String agencyCode, String bookingCode,
            String agencyRef) {
        if (intent.agencyCode() == null || !intent.agencyCode().equals(agencyCode)) {
            return false;
        }
        return intent.bookingCode() != null ? intent.bookingCode().equals(bookingCode)
                : intent.agencyRef() != null && intent.agencyRef().equals(agencyRef);
    }

    private boolean cancelApplied(AgencyCommitIntent intent) {
        if (intent.agencyCode() == null || (intent.bookingCode() == null && intent.agencyRef() == null)) {
            return false;
        }
        Booking booking = intent.bookingCode() == null ? null
                : daos.getBookingDAO().findById(intent.bookingCode()).orElse(null);
        if (booking == null) {
            return reservations.values().stream().noneMatch(r -> r.booking == null && matchesReservation(intent, r))
                    && daos.getBookingDAO().agencyHolds().stream().noneMatch(hold -> matchesHold(intent, hold));
        }
        if (booking.getAgency() == null || !intent.agencyCode().equals(booking.getAgency().getAgencyCode())) {
            return false;
        }
        if (intent.ticketNumbers() == null || intent.ticketNumbers().isEmpty()) {
            return booking.getTickets().stream().noneMatch(ticket -> ticket.getStatus() == TicketStatus.ACTIVE);
        }
        return intent.ticketNumbers().stream().allMatch(number -> booking.getTickets().stream()
                .anyMatch(ticket -> number.equals(ticket.getTicketNumber())
                        && ticket.getStatus() != TicketStatus.ACTIVE));
    }

    private void rememberSettlement(AgencyCommitIntent intent, Agency agency) {
        if (agency == null || intent.details() == null) {
            return;
        }
        String ref = intent.details().paymentReference();
        settledReferences.add(agency.getAgencyCode() + "/"
                + (ref == null || ref.isBlank() ? intent.requestId() : ref.strip()));
    }

    private void deleteSynthetic(String requestId) {
        if (synthetic(requestId)) {
            daos.getAgencyRequestDAO().delete(requestId);
        }
    }

    private static boolean synthetic(String requestId) {
        return requestId != null && requestId.startsWith("~");
    }

    private static String tripCancelIntentId(String bookingCode) {
        return "~TRIP_CANCEL~" + bookingCode;
    }

    private static String noShowIntentId(String bookingCode) {
        return "~NO_SHOW~" + bookingCode;
    }

    private static boolean commitFailure(Exception e) {
        return e instanceof IllegalStateException
                || e instanceof java.io.UncheckedIOException
                || e instanceof CommitFailed;
    }

    private static final class CommitFailed extends RuntimeException {
        CommitFailed(Exception cause) {
            super(cause);
        }

        RuntimeException unwrap() {
            return getCause() instanceof RuntimeException runtime ? runtime : this;
        }
    }
}
