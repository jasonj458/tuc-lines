package gr.tuc.tuclines.dao.json;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.interfaces.AgencyCommitIntent;
import gr.tuc.tuclines.interfaces.AgencyDAO;
import gr.tuc.tuclines.interfaces.AgencyRequestDAO;
import gr.tuc.tuclines.interfaces.AgencyRequestResult;
import gr.tuc.tuclines.interfaces.BookingDAO;
import gr.tuc.tuclines.model.users.AgencyRequest;
import gr.tuc.tuclines.model.users.AgencyRequestDetails;
import gr.tuc.tuclines.model.users.AgencyRequestStatus;
import gr.tuc.tuclines.model.users.AgencyRequestType;

/** Μόνιμη αποθήκευση αιτημάτων πρακτορείων σε JSON για idempotency και αποφυγή διπλής εξόφλησης. */
final class JsonAgencyRequestDAO implements AgencyRequestDAO {
    private final JsonSnapshots<Snapshot> file;
    private final JsonSnapshots<AgencyCommitIntent> intents;
    private final AgencyDAO agencies;
    private final AgencyRequestDAO runtime = new InMemoryDAOFactory().getAgencyRequestDAO();

    JsonAgencyRequestDAO(Path path, AgencyDAO agencies, BookingDAO bookings) {
        this.agencies = agencies;
        file = new JsonSnapshots<>(path, Snapshot.class, Snapshot::requestId);
        intents = new JsonSnapshots<>(path.resolveSibling("agency-intents.json"), AgencyCommitIntent.class,
                AgencyCommitIntent::intentId);
        for (Snapshot entry : file.findAll()) {
            var request = new AgencyRequest(entry.requestId(), entry.requestType(), entry.priorityScore(),
                    entry.receivedAt(), entry.status());
            request.setDetails(entry.details());
            if (entry.bookingCode() != null) {
                bookings.findById(entry.bookingCode()).ifPresent(request::setBooking);
            }
            if (entry.agencyCode() != null && !synthetic(entry.requestId())) {
                agencies.findById(entry.agencyCode()).ifPresent(agency -> agency.addRequest(request));
            }
            runtime.save(entry.requestId(), request);
        }
    }

    @Override
    public Optional<AgencyRequest> findById(String requestId) {
        return runtime.findById(requestId);
    }

    @Override
    public List<AgencyRequest> findAll() {
        return runtime.findAll();
    }

    @Override
    public synchronized void save(String requestId, AgencyRequest request) {
        Snapshot existing = file.findById(requestId).orElse(null);
        BigDecimal storedBefore = existing == null ? null : existing.walletBefore();
        final BigDecimal walletBefore = request.getStatus() == AgencyRequestStatus.RECEIVED
                ? (storedBefore != null ? storedBefore : currentDebt(request))
                : storedBefore;
        saveSnapshot(request, existing == null ? null : existing.result(),
                existing != null && existing.resultPosted(), walletBefore);
        if (request.getStatus() == AgencyRequestStatus.RECEIVED) {
            AgencyCommitIntent existingIntent = intents.findById(requestId).orElse(null);
            AgencyCommitIntent created = intentFrom(request, walletBefore);
            if (existingIntent == null) {
                intents.save(requestId, created);
            } else if ((existingIntent.bookingCode() == null && created.bookingCode() != null)
                    || (existingIntent.agencyCode() == null && created.agencyCode() != null)) {
                intents.save(requestId, new AgencyCommitIntent(existingIntent.intentId(), existingIntent.kind(),
                        existingIntent.requestId(),
                        existingIntent.agencyCode() == null ? created.agencyCode() : existingIntent.agencyCode(),
                        created.bookingCode() == null ? existingIntent.bookingCode() : created.bookingCode(),
                        existingIntent.agencyRef() == null ? created.agencyRef() : existingIntent.agencyRef(),
                        existingIntent.walletBefore() == null ? created.walletBefore() : existingIntent.walletBefore(),
                        existingIntent.walletAfter(), existingIntent.result(), existingIntent.requestType(),
                        existingIntent.details() == null ? created.details() : existingIntent.details(),
                        existingIntent.priorityScore(), existingIntent.receivedAt(), existingIntent.ticketNumbers()));
            }
        }
    }

    @Override
    public synchronized void saveWithResult(AgencyRequest request, AgencyRequestResult result, boolean posted) {
        Snapshot existing = file.findById(request.getRequestId()).orElse(null);
        saveSnapshot(request, result, posted, existing == null ? null : existing.walletBefore());
        if (request.getStatus() == AgencyRequestStatus.ACCEPTED) {
            completeIntent(request.getRequestId());
        } else if (request.getStatus() == AgencyRequestStatus.REJECTED) {
            deleteIntent(request.getRequestId());
        }
    }

    @Override
    public synchronized List<AgencyRequestResult> pendingResults() {
        List<AgencyRequestResult> pending = new ArrayList<>();
        for (Snapshot entry : file.findAll()) {
            if (entry.result() != null && !entry.resultPosted() && !synthetic(entry.requestId())) {
                pending.add(entry.result());
            }
        }
        return pending;
    }

    @Override
    public synchronized void markResultsPosted(Collection<String> requestIds) {
        if (requestIds == null || requestIds.isEmpty()) {
            return;
        }
        for (String id : requestIds) {
            file.findById(id).ifPresent(entry -> {
                if (entry.result() != null && !entry.resultPosted()) {
                    file.save(id, new Snapshot(entry.requestId(), entry.requestType(), entry.priorityScore(),
                            entry.receivedAt(), entry.status(), entry.agencyCode(), entry.bookingCode(),
                            entry.details(), entry.result(), true, entry.walletBefore()));
                }
            });
        }
    }

    @Override
    public synchronized void saveIntent(AgencyCommitIntent intent) {
        if (intent != null && intent.intentId() != null) {
            intents.save(intent.intentId(), intent);
        }
    }

    @Override
    public synchronized List<AgencyCommitIntent> intents() {
        return intents.findAll().stream().filter(intent -> !intent.archived()).toList();
    }

    @Override
    public synchronized List<AgencyCommitIntent> walletHistory() {
        return intents.findAll().stream().filter(AgencyCommitIntent::archived).toList();
    }

    @Override
    public synchronized void completeIntent(String intentId) {
        intents.findById(intentId).filter(intent -> !intent.archived()).ifPresent(intent -> {
            if (intent.walletBefore() == null || intent.walletAfter() == null
                    || intent.walletBefore().compareTo(intent.walletAfter()) == 0) {
                intents.delete(intentId);
            } else {
                intents.save(intentId, intent.archive());
            }
        });
    }

    @Override
    public synchronized void deleteIntent(String intentId) {
        intents.delete(intentId);
    }

    @Override
    public synchronized Optional<BigDecimal> commitWalletBefore(String requestId) {
        Optional<BigDecimal> fromIntent = intents.findById(requestId).filter(intent -> !intent.archived())
                .map(AgencyCommitIntent::walletBefore);
        if (fromIntent.isPresent() && fromIntent.get() != null) {
            return fromIntent;
        }
        return file.findById(requestId).map(Snapshot::walletBefore);
    }

    private void saveSnapshot(AgencyRequest request, AgencyRequestResult result, boolean posted,
            BigDecimal walletBefore) {
        String requestId = request.getRequestId();
        String agencyCode = request.getAgency() == null ? null : request.getAgency().getAgencyCode();
        String bookingCode = request.getBooking() == null ? null : request.getBooking().getBookingCode();
        file.save(requestId, new Snapshot(requestId, request.getRequestType(),
                request.getPriorityScore(), request.getReceivedAt(), request.getStatus(),
                agencyCode, bookingCode, request.getDetails(), result, posted, walletBefore));
        runtime.save(requestId, request);
    }

    @Override
    public synchronized Optional<AgencyRequestResult> findResult(String requestId) {
        return file.findById(requestId).map(Snapshot::result);
    }

    @Override
    public synchronized void delete(String requestId) {
        file.delete(requestId);
        runtime.delete(requestId);
        intents.findById(requestId).filter(intent -> !intent.archived())
                .ifPresent(intent -> intents.delete(requestId));
    }

    private BigDecimal currentDebt(AgencyRequest request) {
        if (request.getAgency() != null && request.getAgency().getWallet() != null) {
            BigDecimal debt = request.getAgency().getWallet().getCurrentDebt();
            return debt == null ? BigDecimal.ZERO : debt;
        }
        if (request.getDetails() != null && request.getAgency() == null) {
            return null;
        }
        String agencyCode = request.getAgency() == null ? null : request.getAgency().getAgencyCode();
        if (agencyCode == null) {
            return null;
        }
        return agencies.findById(agencyCode)
                .map(agency -> agency.getWallet().getCurrentDebt() == null
                        ? BigDecimal.ZERO : agency.getWallet().getCurrentDebt())
                .orElse(null);
    }

    private static AgencyCommitIntent intentFrom(AgencyRequest request, BigDecimal walletBefore) {
        String agencyCode = request.getAgency() == null ? null : request.getAgency().getAgencyCode();
        String bookingCode = request.getBooking() == null ? null : request.getBooking().getBookingCode();
        String agencyRef = request.getDetails() == null ? null : request.getDetails().agencyRef();
        String kind = synthetic(request.getRequestId())
                ? request.getRequestId().startsWith("~NO_SHOW~") ? "NO_SHOW" : "TRIP_CANCEL"
                : request.getRequestType() == null ? "REQUEST" : request.getRequestType().name();
        BigDecimal walletAfter = synthetic(request.getRequestId()) ? request.getPriorityScore() : null;
        return new AgencyCommitIntent(request.getRequestId(), kind, request.getRequestId(), agencyCode, bookingCode,
                agencyRef, walletBefore, walletAfter, null,
                request.getRequestType() == null ? null : request.getRequestType().name(),
                request.getDetails(), request.getPriorityScore(), request.getReceivedAt(), List.of());
    }

    static boolean synthetic(String requestId) {
        return requestId != null && requestId.startsWith("~");
    }

    private record Snapshot(String requestId, AgencyRequestType requestType, BigDecimal priorityScore,
            LocalDateTime receivedAt, AgencyRequestStatus status, String agencyCode, String bookingCode,
            AgencyRequestDetails details, AgencyRequestResult result, boolean resultPosted,
            BigDecimal walletBefore) { }
}
