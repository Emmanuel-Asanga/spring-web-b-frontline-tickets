package com.frontline.tickets.exception;

/** Every ticket of the requested ticket type has been issued. Mapped to 409. */
public class SoldOutException extends RuntimeException {
    public SoldOutException(String message) { super(message); }
}
