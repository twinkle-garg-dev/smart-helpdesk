package com.smarthelpdesk.ticket.auth;

/**
 * The caller is authenticated but their role may not use this endpoint at all.
 * Answered with 403 FORBIDDEN (docs/API_SPEC.md). A resource that belongs to another tenant or
 * user is NOT this: that is a 404, so its existence is not leaked.
 */
public class ForbiddenException extends RuntimeException {

    public ForbiddenException(String message) {
        super(message);
    }
}
