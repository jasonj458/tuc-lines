package gr.tuc.tuclines.model.operations;

import gr.tuc.tuclines.simulation.SystemClock;

import java.time.LocalDateTime;
import java.util.Objects;

/** Ρυθμίσεις συστήματος (Σχ. 8.4). */
public class SystemConfig {

    private int reservationHoldMinutes;
    private int checkInOpenHoursBefore;
    private int checkInCloseMinutesBefore;
    private int passengerSalesCloseMinutes = 30;
    private int vehicleSalesCloseMinutes = 60;
    private int freeCancelDelayMinutes = 90;
    private int weatherCancelDelayHours = 3;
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

    public int getPassengerSalesCloseMinutes() {
        return passengerSalesCloseMinutes;
    }

    public void setPassengerSalesCloseMinutes(int passengerSalesCloseMinutes) {
        if (passengerSalesCloseMinutes < 0) {
            throw new IllegalArgumentException("passengerSalesCloseMinutes must not be negative");
        }
        this.passengerSalesCloseMinutes = passengerSalesCloseMinutes;
    }

    public int getVehicleSalesCloseMinutes() {
        return vehicleSalesCloseMinutes;
    }

    public void setVehicleSalesCloseMinutes(int vehicleSalesCloseMinutes) {
        if (vehicleSalesCloseMinutes < 0) {
            throw new IllegalArgumentException("vehicleSalesCloseMinutes must not be negative");
        }
        this.vehicleSalesCloseMinutes = vehicleSalesCloseMinutes;
    }

    public int getFreeCancelDelayMinutes() {
        return freeCancelDelayMinutes;
    }

    public void setFreeCancelDelayMinutes(int freeCancelDelayMinutes) {
        if (freeCancelDelayMinutes < 0) {
            throw new IllegalArgumentException("freeCancelDelayMinutes must not be negative");
        }
        this.freeCancelDelayMinutes = freeCancelDelayMinutes;
    }

    public int getWeatherCancelDelayHours() {
        return weatherCancelDelayHours;
    }

    public void setWeatherCancelDelayHours(int weatherCancelDelayHours) {
        if (weatherCancelDelayHours <= 0) {
            throw new IllegalArgumentException("weatherCancelDelayHours must be positive");
        }
        this.weatherCancelDelayHours = weatherCancelDelayHours;
    }
}
