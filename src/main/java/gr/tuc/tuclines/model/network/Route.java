package gr.tuc.tuclines.model.network;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;

public class Route {

    private final String routeCode;
    private LocalTime departureTime;
    private Duration duration;
    private String daysOfWeek;
    private LocalDate validFrom;
    private LocalDate validTo;
    private Boolean isActive;

    public Route(String routeCode, LocalTime departureTime, Duration duration, String daysOfWeek,
            LocalDate validFrom, LocalDate validTo, Boolean isActive) {
        this.routeCode = routeCode;
        this.departureTime = departureTime;
        this.duration = duration;
        this.daysOfWeek = daysOfWeek;
        this.validFrom = validFrom;
        this.validTo = validTo;
        this.isActive = isActive;
    }

    public String getRouteCode() {
        return routeCode;
    }

    public LocalTime getDepartureTime() {
        return departureTime;
    }

    public void setDepartureTime(LocalTime departureTime) {
        this.departureTime = departureTime;
    }

    public Duration getDuration() {
        return duration;
    }

    public void setDuration(Duration duration) {
        this.duration = duration;
    }

    public String getDaysOfWeek() {
        return daysOfWeek;
    }

    public void setDaysOfWeek(String daysOfWeek) {
        this.daysOfWeek = daysOfWeek;
    }

    public LocalDate getValidFrom() {
        return validFrom;
    }

    public void setValidFrom(LocalDate validFrom) {
        this.validFrom = validFrom;
    }

    public LocalDate getValidTo() {
        return validTo;
    }

    public void setValidTo(LocalDate validTo) {
        this.validTo = validTo;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean isActive) {
        this.isActive = isActive;
    }
}
