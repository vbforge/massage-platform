package com.vbforge.massage.reservation;

public enum BookingError {
    NOT_SUBSCRIBED("Subscribe to this salon first."),
    SLOT_UNAVAILABLE("That time is no longer available. Please pick another one."),
    TOO_MANY_PENDING("You already have 3 pending requests in this salon. Wait for an answer or cancel one."),
    PAST("This session time has already passed."),
    TOO_LATE("A confirmed booking can only be cancelled up to 24 hours before. Please call the salon."),
    INVALID_STATE("This booking can no longer be changed.");

    private final String message;

    BookingError(String message) {
        this.message = message;
    }

    public String getMessage() {
        return message;
    }

    /** Safe lookup for a code coming from a URL parameter; unknown codes give null. */
    public static String messageFor(String code) {
        if (code == null) {
            return null;
        }
        try {
            return valueOf(code).message;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}