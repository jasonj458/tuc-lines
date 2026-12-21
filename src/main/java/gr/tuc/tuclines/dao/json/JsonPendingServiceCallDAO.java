package gr.tuc.tuclines.dao.json;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.interfaces.PendingServiceCallDAO;
import gr.tuc.tuclines.model.operations.ExternalService;
import gr.tuc.tuclines.model.operations.PendingServiceCall;
import gr.tuc.tuclines.model.operations.ServiceCallStatus;

/** Μόνιμη αποθήκευση εκκρεμών κλήσεων εξωτερικών υπηρεσιών (FR-43). */
final class JsonPendingServiceCallDAO implements PendingServiceCallDAO {
    private final JsonSnapshots<Snapshot> file;
    private final PendingServiceCallDAO runtime = new InMemoryDAOFactory().getPendingServiceCallDAO();

    JsonPendingServiceCallDAO(Path path) {
        this.file = new JsonSnapshots<>(path, Snapshot.class, Snapshot::callId);
        for (Snapshot entry : file.findAll()) {
            runtime.save(entry.callId(), new PendingServiceCall(entry.callId(), entry.targetService(),
                    entry.operationType(), entry.payload(), entry.retryCount(), entry.lastAttemptAt(),
                    entry.status()));
        }
    }

    @Override
    public Optional<PendingServiceCall> findById(String callId) {
        return runtime.findById(callId);
    }

    @Override
    public List<PendingServiceCall> findAll() {
        return runtime.findAll();
    }

    @Override
    public synchronized void save(String callId, PendingServiceCall call) {
        file.save(callId, new Snapshot(call.getCallId(), call.getTargetService(), call.getOperationType(),
                call.getPayload(), call.getRetryCount(), call.getLastAttemptAt(), call.getStatus()));
        runtime.save(callId, call);
    }

    @Override
    public synchronized void delete(String callId) {
        file.delete(callId);
        runtime.delete(callId);
    }

    private record Snapshot(String callId, ExternalService targetService, String operationType,
            String payload, int retryCount, LocalDateTime lastAttemptAt, ServiceCallStatus status) { }
}
