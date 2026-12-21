package com.frontline.tickets.exception;

/** The event has already started, so its tickets can no longer be claimed. Mapped to 409. */
public class SalesClosedException extends RuntimeException {
    public SalesClosedException(String message) { super(message); }
}
