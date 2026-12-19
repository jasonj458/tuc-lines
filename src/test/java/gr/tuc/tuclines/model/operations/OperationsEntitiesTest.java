package gr.tuc.tuclines.model.operations;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

/** F2.4: πεδία, validators και equals/hashCode των οντοτήτων operations. */
class OperationsEntitiesTest {

    private static final LocalDateTime T = LocalDateTime.of(2027, 7, 6, 14, 0);

    @Test
    void notificationFields() {
        Notification n = new Notification("N1", ChannelType.EMAIL, "message", NotificationStatus.PENDING);
        assertEquals("N1", n.getNotificationId());
        assertEquals(ChannelType.EMAIL, n.getChannel());
        assertEquals("message", n.getMessage());
        assertEquals(NotificationStatus.PENDING, n.getStatus());
        assertNull(n.getSentAt());

        n.setMessage("updated");
        n.setSentAt(T);
        n.setStatus(NotificationStatus.SENT);
        assertEquals("updated", n.getMessage());
        assertEquals(T, n.getSentAt());
        assertEquals(NotificationStatus.SENT, n.getStatus());
        assertThrows(IllegalArgumentException.class, () -> n.setMessage(""));
    }

    @Test
    void pendingServiceCallFields() {
        PendingServiceCall call = new PendingServiceCall("C1", ExternalService.WEATHER_SERVICE,
                "FETCH", "{}", 0, T, ServiceCallStatus.PENDING);
        assertEquals("C1", call.getCallId());
        assertEquals(ExternalService.WEATHER_SERVICE, call.getTargetService());
        assertEquals("FETCH", call.getOperationType());
        assertEquals("{}", call.getPayload());
        assertEquals(0, call.getRetryCount());
        assertEquals(T, call.getLastAttemptAt());
        assertEquals(ServiceCallStatus.PENDING, call.getStatus());

        call.setRetryCount(2);
        call.setLastAttemptAt(T.plusHours(1));
        call.setStatus(ServiceCallStatus.RETRYING);
        assertEquals(2, call.getRetryCount());
        assertEquals(T.plusHours(1), call.getLastAttemptAt());
        assertEquals(ServiceCallStatus.RETRYING, call.getStatus());
        assertThrows(IllegalArgumentException.class, () -> call.setRetryCount(-1));
    }

    @Test
    void companyPolicyFields() {
        CompanyPolicy policy = new CompanyPolicy("P1", PolicyType.WEATHER, "{}", true);
        assertEquals("P1", policy.getPolicyId());
        assertEquals(PolicyType.WEATHER, policy.getPolicyType());
        assertEquals("{}", policy.getParameters());
        assertTrue(policy.isActive());

        policy.setParameters("{\"wind\":8}");
        policy.setActive(false);
        assertEquals("{\"wind\":8}", policy.getParameters());
        assertFalse(policy.isActive());
    }

    @Test
    void systemConfigFields() {
        SystemConfig config = new SystemConfig(20, 24, 30, T);
        assertEquals(20, config.getReservationHoldMinutes());
        assertEquals(24, config.getCheckInOpenHoursBefore());
        assertEquals(30, config.getCheckInCloseMinutesBefore());
        assertEquals(T, config.getCurrentSimulationTime());
        assertThrows(IllegalArgumentException.class, () -> config.setReservationHoldMinutes(-1));
        assertThrows(IllegalArgumentException.class, () -> config.setCheckInOpenHoursBefore(-1));
        assertThrows(IllegalArgumentException.class, () -> config.setCheckInCloseMinutesBefore(-1));
        config.setCurrentSimulationTime(T.plusHours(1));
        assertEquals(T.plusHours(1), config.getCurrentSimulationTime());
    }

    @Test
    void equalityUsesStableIds() {
        assertEquals(new Notification("N1", ChannelType.EMAIL, "a", NotificationStatus.PENDING),
                new Notification("N1", ChannelType.SMS, "b", NotificationStatus.SENT));
        assertEquals(new PendingServiceCall("C1", ExternalService.AGENCY_SERVICE, "OP", "", 0, T,
                ServiceCallStatus.PENDING),
                new PendingServiceCall("C1", ExternalService.PAYMENT_GATEWAY, "OTHER", "{}", 3,
                        T.plusHours(1), ServiceCallStatus.SUCCEEDED));
        assertEquals(new CompanyPolicy("P1", PolicyType.WEATHER, "{}", true),
                new CompanyPolicy("P1", PolicyType.AGENCY_PRIORITY, "[]", false));
    }
}
