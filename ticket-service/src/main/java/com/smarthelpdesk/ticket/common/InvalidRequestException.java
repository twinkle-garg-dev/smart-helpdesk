package com.smarthelpdesk.ticket.common;

/** The request is well formed but a value is not acceptable. Answered with 400 and the given error code. */
public class InvalidRequestException extends RuntimeException {

    private final String code;

    public InvalidRequestException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
