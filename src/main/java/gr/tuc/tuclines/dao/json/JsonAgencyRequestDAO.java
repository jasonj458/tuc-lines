package gr.tuc.tuclines.dao.json;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.interfaces.AgencyDAO;
import gr.tuc.tuclines.interfaces.AgencyRequestDAO;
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
        String agencyCode = request.getAgency() == null ? null : request.getAgency().getAgencyCode();
        String bookingCode = request.getBooking() == null ? null : request.getBooking().getBookingCode();
        file.save(requestId, new Snapshot(request.getRequestId(), request.getRequestType(),
                request.getPriorityScore(), request.getReceivedAt(), request.getStatus(),
                agencyCode, bookingCode, request.getDetails()));
        runtime.save(requestId, request);
    }

    @Override
    public synchronized void delete(String requestId) {
        file.delete(requestId);
        runtime.delete(requestId);
    }

    private record Snapshot(String requestId, AgencyRequestType requestType, BigDecimal priorityScore,
            LocalDateTime receivedAt, AgencyRequestStatus status, String agencyCode, String bookingCode,
            AgencyRequestDetails details) { }
}
