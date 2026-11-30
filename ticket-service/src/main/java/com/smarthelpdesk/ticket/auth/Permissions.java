package com.smarthelpdesk.ticket.auth;

/**
 * Role checks from the permission matrix in docs/API_SPEC.md. Team-level rules (team admin vs
 * member) need the team_members table and arrive with the staff flows in M8.
 */
public final class Permissions {

    private Permissions() {
    }

    public static void requireCustomer(CurrentUser user) {
        if (user.userType() != UserType.CUSTOMER) {
            throw new ForbiddenException("Only customers can use this endpoint");
        }
    }

    public static void requireStaff(CurrentUser user) {
        if (user.userType() != UserType.STAFF) {
            throw new ForbiddenException("Only staff can use this endpoint");
        }
    }
}
