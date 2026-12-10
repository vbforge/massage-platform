package com.vbforge.massage.auth;

public final class AuthExceptions {

    private AuthExceptions() {}

    public static class EmailAlreadyUsedException extends RuntimeException {
        public EmailAlreadyUsedException() { super("Email is already registered"); }
    }

    public static class InvalidRefreshTokenException extends RuntimeException {
        public InvalidRefreshTokenException() { super("Invalid or expired refresh token"); }
    }

    public static class TooManyAttemptsException extends RuntimeException {
        public TooManyAttemptsException() { super("Too many failed attempts. Please try again in a few minutes."); }
    }
}