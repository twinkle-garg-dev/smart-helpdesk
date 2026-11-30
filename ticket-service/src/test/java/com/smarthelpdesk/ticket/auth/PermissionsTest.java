package com.smarthelpdesk.ticket.auth;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class PermissionsTest {

    private final CurrentUser customer = new CurrentUser(UUID.randomUUID(), UUID.randomUUID(), UserType.CUSTOMER);
    private final CurrentUser staff = new CurrentUser(UUID.randomUUID(), UUID.randomUUID(), UserType.STAFF);

    @Test
    void customerPassesRequireCustomer() {
        assertThatCode(() -> Permissions.requireCustomer(customer)).doesNotThrowAnyException();
    }

    @Test
    void staffIsRejectedByRequireCustomer() {
        assertThatThrownBy(() -> Permissions.requireCustomer(staff)).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void staffPassesRequireStaff() {
        assertThatCode(() -> Permissions.requireStaff(staff)).doesNotThrowAnyException();
    }

    @Test
    void customerIsRejectedByRequireStaff() {
        assertThatThrownBy(() -> Permissions.requireStaff(customer)).isInstanceOf(ForbiddenException.class);
    }
}
