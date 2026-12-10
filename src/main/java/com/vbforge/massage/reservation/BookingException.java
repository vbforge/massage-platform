package com.vbforge.massage.reservation;

public class BookingException extends RuntimeException {

    private final BookingError error;

    public BookingException(BookingError error) {
        super(error.getMessage());
        this.error = error;
    }

    public BookingError getError() {
        return error;
    }
}