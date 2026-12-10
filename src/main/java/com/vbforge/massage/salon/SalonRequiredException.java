package com.vbforge.massage.salon;

/** The logged-in owner has not created a salon yet. */
public class SalonRequiredException extends RuntimeException {
    public SalonRequiredException() {
        super("Salon is required");
    }
}