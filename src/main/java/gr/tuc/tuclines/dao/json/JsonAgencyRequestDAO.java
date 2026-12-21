package gr.tuc.tuclines.dao.json;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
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
    private final AgencyRequestDAO runtime = new InMemoryDAOFactory().getAgencyRequestDAO();

    JsonAgencyRequestDAO(Path path, AgencyDAO agencies, BookingDAO bookings) {
        file = new JsonSnapshots<>(path, Snapshot.class, Snapshot::requestId);
        for (Snapshot entry : file.findAll()) {
            var request = new AgencyRequest(entry.requestId(), entry.requestType(), entry.priorityScore(),
                    entry.receivedAt(), entry.status());
            request.setDetails(entry.details());
            if (entry.bookingCode() != null) {
                bookings.findById(entry.bookingCode()).ifPresent(request::setBooking);
            }
            if (entry.agencyCode() != null) {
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
        saveSnapshot(request, existing == null ? null : existing.result(),
                existing != null && existing.resultPosted());
    }

    @Override
    public synchronized void saveWithResult(AgencyRequest request, AgencyRequestResult result, boolean posted) {
        saveSnapshot(request, result, posted);
    }

    @Override
    public synchronized List<AgencyRequestResult> pendingResults() {
        List<AgencyRequestResult> pending = new ArrayList<>();
        for (Snapshot entry : file.findAll()) {
            if (entry.result() != null && !entry.resultPosted()) {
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
                            entry.details(), entry.result(), true));
                }
            });
        }
    }

    private void saveSnapshot(AgencyRequest request, AgencyRequestResult result, boolean posted) {
        String requestId = request.getRequestId();
        String agencyCode = request.getAgency() == null ? null : request.getAgency().getAgencyCode();
        String bookingCode = request.getBooking() == null ? null : request.getBooking().getBookingCode();
        file.save(requestId, new Snapshot(requestId, request.getRequestType(),
                request.getPriorityScore(), request.getReceivedAt(), request.getStatus(),
                agencyCode, bookingCode, request.getDetails(), result, posted));
        runtime.save(requestId, request);
    }

    @Override
    public synchronized void delete(String requestId) {
        file.delete(requestId);
        runtime.delete(requestId);
    }

    private record Snapshot(String requestId, AgencyRequestType requestType, BigDecimal priorityScore,
            LocalDateTime receivedAt, AgencyRequestStatus status, String agencyCode, String bookingCode,
            AgencyRequestDetails details, AgencyRequestResult result, boolean resultPosted) { }
}
