package com.smarthelpdesk.ticket.common;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Error body from docs/API_SPEC.md: {"error": {"code", "message", "correlation_id"}}. */
public record ApiError(Body error) {

    public record Body(String code, String message, @JsonProperty("correlation_id") String correlationId) {
    }

    public static ApiError of(String code, String message, String correlationId) {
        return new ApiError(new Body(code, message, correlationId));
    }
}
