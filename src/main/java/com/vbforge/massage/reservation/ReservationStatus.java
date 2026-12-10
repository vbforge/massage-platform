package com.vbforge.massage.reservation;

public enum ReservationStatus {
    PENDING("Pending"), CONFIRMED("Confirmed"), DENIED("Denied"), CANCELLED("Cancelled");

    private final String label;

    ReservationStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}