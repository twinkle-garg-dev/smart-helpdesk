package com.smarthelpdesk.ticket.auth;

/** The {@code user_type} claim of the Supabase JWT (profiles.user_type). */
public enum UserType {
    CUSTOMER,
    STAFF;

    /** Maps the claim value ("customer" / "staff") to the enum; null for anything else. */
    static UserType fromClaim(String claim) {
        if ("customer".equals(claim)) {
            return CUSTOMER;
        }
        if ("staff".equals(claim)) {
            return STAFF;
        }
        return null;
    }
}
