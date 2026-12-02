package com.smarthelpdesk.ticket.events;

/**
 * Kafka topics this service produces to (docs/EVENTS.md). The topics themselves, with their partition
 * counts, are created by the kafka-init job in docker-compose.yml. The event type of these two events
 * equals the topic name.
 */
public final class Topics {

    public static final String TICKET_CREATED = "ticket.created";
    public static final String NOTIFICATION_SEND = "notification.send";

    private Topics() {
    }
}
