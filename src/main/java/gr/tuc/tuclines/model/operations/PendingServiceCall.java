package gr.tuc.tuclines.model.operations;

import gr.tuc.tuclines.util.Require;

import java.time.LocalDateTime;

/** Εκκρεμής κλήση εξωτερικής υπηρεσίας (outbox, Σχ. 8.4). */
public class PendingServiceCall {

    private final String callId;
    private final ExternalService targetService;
    private final String operationType;
    private final String payload;
    private int retryCount;
    private LocalDateTime lastAttemptAt;
    private ServiceCallStatus status;

    public PendingServiceCall(String callId, ExternalService targetService, String operationType,
            String payload, int retryCount, LocalDateTime lastAttemptAt, ServiceCallStatus status) {
        this.callId = Require.text(callId, "callId");
        this.targetService = Require.present(targetService, "targetService");
        this.operationType = Require.text(operationType, "operationType");
        this.payload = Require.present(payload, "payload");
        if (retryCount < 0) {
            throw new IllegalArgumentException("retryCount must not be negative");
        }
        this.retryCount = retryCount;
        this.lastAttemptAt = lastAttemptAt;
        this.status = Require.present(status, "status");
    }

    public String getCallId() {
        return callId;
    }

    public ExternalService getTargetService() {
        return targetService;
    }

    public String getOperationType() {
        return operationType;
    }

    public String getPayload() {
        return payload;
    }

    public int getRetryCount() {
        return retryCount;
    }

    public void setRetryCount(int retryCount) {
        if (retryCount < 0) {
            throw new IllegalArgumentException("retryCount must not be negative");
        }
        this.retryCount = retryCount;
    }

    public LocalDateTime getLastAttemptAt() {
        return lastAttemptAt;
    }

    public void setLastAttemptAt(LocalDateTime lastAttemptAt) {
        this.lastAttemptAt = lastAttemptAt;
    }

    public ServiceCallStatus getStatus() {
        return status;
    }

    public void setStatus(ServiceCallStatus status) {
        this.status = Require.present(status, "status");
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        PendingServiceCall other = (PendingServiceCall) o;
        return callId.equals(other.callId);
    }

    @Override
    public int hashCode() {
        return callId.hashCode();
    }
}
