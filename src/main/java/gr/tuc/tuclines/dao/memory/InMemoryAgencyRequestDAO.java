package gr.tuc.tuclines.dao.memory;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import gr.tuc.tuclines.interfaces.AgencyCommitIntent;
import gr.tuc.tuclines.interfaces.AgencyRequestDAO;
import gr.tuc.tuclines.interfaces.AgencyRequestResult;
import gr.tuc.tuclines.model.users.AgencyRequest;
import gr.tuc.tuclines.model.users.AgencyRequestStatus;

/** In-memory {@link AgencyRequestDAO}. */
final class InMemoryAgencyRequestDAO extends InMemoryDAO<AgencyRequest> implements AgencyRequestDAO {

    private final Map<String, AgencyCommitIntent> intents = new LinkedHashMap<>();
    private final Map<String, BigDecimal> walletBefore = new LinkedHashMap<>();

    @Override
    public synchronized void delete(String requestId) {
        AgencyRequest request = findById(requestId).orElse(null);
        if (request == null) {
            return;
        }
        super.delete(requestId);
        request.moveToDetached();
        walletBefore.remove(requestId);
        intents.remove(requestId);
    }

    @Override
    public synchronized void save(String requestId, AgencyRequest request) {
        AgencyRequest existing = findById(requestId).orElse(null);
        super.save(requestId, request);
        if (existing != null && existing != request) {
            existing.moveToDetached();
        }
        if (request.getStatus() == AgencyRequestStatus.RECEIVED && request.getAgency() != null
                && request.getAgency().getWallet() != null) {
            walletBefore.putIfAbsent(requestId, debt(request));
            intents.putIfAbsent(requestId, intentFrom(request, walletBefore.get(requestId)));
        } else if (request.getStatus() == AgencyRequestStatus.ACCEPTED
                || request.getStatus() == AgencyRequestStatus.REJECTED) {
            walletBefore.remove(requestId);
        }
    }

    @Override
    public synchronized void saveWithResult(AgencyRequest request, AgencyRequestResult result, boolean posted) {
        save(request.getRequestId(), request);
        if (request.getStatus() == AgencyRequestStatus.ACCEPTED
                || request.getStatus() == AgencyRequestStatus.REJECTED) {
            intents.remove(request.getRequestId());
            walletBefore.remove(request.getRequestId());
        }
    }

    @Override
    public synchronized void saveIntent(AgencyCommitIntent intent) {
        if (intent != null && intent.intentId() != null) {
            intents.put(intent.intentId(), intent);
            if (intent.walletBefore() != null) {
                walletBefore.put(intent.intentId(), intent.walletBefore());
            }
        }
    }

    @Override
    public synchronized List<AgencyCommitIntent> intents() {
        return List.copyOf(intents.values());
    }

    @Override
    public synchronized void deleteIntent(String intentId) {
        intents.remove(intentId);
        walletBefore.remove(intentId);
    }

    @Override
    public synchronized Optional<BigDecimal> commitWalletBefore(String requestId) {
        return Optional.ofNullable(walletBefore.get(requestId));
    }

    private static BigDecimal debt(AgencyRequest request) {
        BigDecimal debt = request.getAgency().getWallet().getCurrentDebt();
        return debt == null ? BigDecimal.ZERO : debt;
    }

    private static AgencyCommitIntent intentFrom(AgencyRequest request, BigDecimal before) {
        String agencyCode = request.getAgency() == null ? null : request.getAgency().getAgencyCode();
        String bookingCode = request.getBooking() == null ? null : request.getBooking().getBookingCode();
        String agencyRef = request.getDetails() == null ? null : request.getDetails().agencyRef();
        String kind = request.getRequestType() == null ? "REQUEST" : request.getRequestType().name();
        return new AgencyCommitIntent(request.getRequestId(), kind, request.getRequestId(), agencyCode, bookingCode,
                agencyRef, before, null, null,
                request.getRequestType() == null ? null : request.getRequestType().name(),
                request.getDetails(), request.getPriorityScore(), request.getReceivedAt(), List.of());
    }
}
