package com.smarthelpdesk.ticket.common;

/**
 * The resource does not exist, OR it exists but belongs to another tenant or user. Both are answered with
 * the same 404 so the API never reveals that someone else's resource exists (docs/API_SPEC.md).
 */
public class ResourceNotFoundException extends RuntimeException {

    private final String code;

    public ResourceNotFoundException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
