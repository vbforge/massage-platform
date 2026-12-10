package com.vbforge.massage.common;

public final class Patterns {

    private Patterns() {}

    /** Empty, or 5 to 30 characters: digits, +, spaces, dashes, parentheses. */
    public static final String PHONE = "^$|^[+0-9()\\-\\s]{5,30}$";
}