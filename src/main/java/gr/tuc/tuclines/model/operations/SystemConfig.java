package gr.tuc.tuclines.model.operations;

import gr.tuc.tuclines.simulation.SystemClock;

import java.time.LocalDateTime;
import java.util.Objects;

/** Ρυθμίσεις συστήματος (Σχ. 8.4). */
public class SystemConfig {

    private int reservationHoldMinutes;
    private int checkInOpenHoursBefore;
    private int checkInCloseMinutesBefore;
    private LocalDateTime currentSimulationTime;

    public SystemConfig(int reservationHoldMinutes, int checkInOpenHoursBefore, int checkInCloseMinutesBefore) {
        this(reservationHoldMinutes, checkInOpenHoursBefore, checkInCloseMinutesBefore,
                SystemClock.getInstance().now());
    }

    public SystemConfig(int reservationHoldMinutes, int checkInOpenHoursBefore, int checkInCloseMinutesBefore,
            LocalDateTime currentSimulationTime) {
        setReservationHoldMinutes(reservationHoldMinutes);
        setCheckInOpenHoursBefore(checkInOpenHoursBefore);
        setCheckInCloseMinutesBefore(checkInCloseMinutesBefore);
        this.currentSimulationTime = Objects.requireNonNull(currentSimulationTime, "currentSimulationTime");
    }

    public int getReservationHoldMinutes() {
        return reservationHoldMinutes;
    }

    public void setReservationHoldMinutes(int reservationHoldMinutes) {
        if (reservationHoldMinutes < 0) {
            throw new IllegalArgumentException("reservationHoldMinutes must not be negative");
        }
        this.reservationHoldMinutes = reservationHoldMinutes;
    }

    public int getCheckInOpenHoursBefore() {
        return checkInOpenHoursBefore;
    }

    public void setCheckInOpenHoursBefore(int checkInOpenHoursBefore) {
        if (checkInOpenHoursBefore < 0) {
            throw new IllegalArgumentException("checkInOpenHoursBefore must not be negative");
        }
        this.checkInOpenHoursBefore = checkInOpenHoursBefore;
    }

    public int getCheckInCloseMinutesBefore() {
        return checkInCloseMinutesBefore;
    }

    public void setCheckInCloseMinutesBefore(int checkInCloseMinutesBefore) {
        if (checkInCloseMinutesBefore < 0) {
            throw new IllegalArgumentException("checkInCloseMinutesBefore must not be negative");
        }
        this.checkInCloseMinutesBefore = checkInCloseMinutesBefore;
    }

    public LocalDateTime getCurrentSimulationTime() {
        return currentSimulationTime;
    }

    public void setCurrentSimulationTime(LocalDateTime currentSimulationTime) {
        this.currentSimulationTime = Objects.requireNonNull(currentSimulationTime, "currentSimulationTime");
    }
}
