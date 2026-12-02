package com.smarthelpdesk.ticket.events;

import java.util.List;
import java.util.UUID;

/**
 * Payload of notification.send v1 (shared/events/notification.send.v1.json). The recipient's details travel
 * inside the event, so Notification Service never has to look up a user.
 *
 * @param notificationType ticket_acknowledged | ai_replied | staff_replied | ticket_resolved
 * @param firstName        may be null: profiles.first_name is optional
 */
public record NotificationSendPayload(
        String notificationType,
        UUID userId,
        String email,
        String firstName,
        UUID ticketId,
        String title,
        String body,
        List<String> channels) {

    public static final String TICKET_ACKNOWLEDGED = "ticket_acknowledged";

    public static final String CHANNEL_IN_APP = "in_app";
    public static final String CHANNEL_EMAIL = "email";
}
