package com.smarthelpdesk.ticket.events;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TicketEventsTest {

    private static final UUID EVENT_ID = UUID.fromString("0a1b2c3d-1111-4222-8333-444455556666");
    private static final UUID TENANT_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID CORRELATION_ID = UUID.fromString("c0ffee00-1111-4222-8333-444455556666");
    private static final UUID TICKET_ID = UUID.fromString("7a7a7a7a-1111-4222-8333-444455556666");
    private static final UUID CUSTOMER_ID = UUID.fromString("cccccccc-1111-4222-8333-444455556666");

    private static EventEnvelope<NotificationSendPayload> acknowledgement(Instant at) {
        return TicketEvents.ticketAcknowledged(EVENT_ID, at, TENANT_ID, CORRELATION_ID, CUSTOMER_ID,
                "riya@example.com", "Riya", TICKET_ID);
    }

    private static EventEnvelope<TicketCreatedPayload> created(String firstName) {
        TicketCreatedPayload payload = new TicketCreatedPayload(TICKET_ID, CUSTOMER_ID, firstName, "A title", "A long enough description",
                List.of(new TicketCreatedPayload.CategoryInfo("Other", null, false)));
        return TicketEvents.ticketCreated(EVENT_ID, Instant.parse("2026-12-01T10:15:30Z"), TENANT_ID, CORRELATION_ID, payload);
    }

    @Test
    void ticketCreatedCarriesTheEnvelopeFieldsItWasGiven() {
        EventEnvelope<TicketCreatedPayload> event = created("Riya");

        assertThat(event.eventId()).isEqualTo(EVENT_ID);   // equals the outbox row id: consumers dedupe on it
        assertThat(event.eventType()).isEqualTo("ticket.created");
        assertThat(event.eventVersion()).isEqualTo(1);
        assertThat(event.tenantId()).isEqualTo(TENANT_ID);
        assertThat(event.correlationId()).isEqualTo(CORRELATION_ID);
        assertThat(event.payload().ticketId()).isEqualTo(TICKET_ID);
    }

    @Test
    void theAcknowledgementIsATicketAcknowledgedNotificationForBothChannels() {
        EventEnvelope<NotificationSendPayload> event = acknowledgement(Instant.parse("2026-12-01T10:15:30Z"));

        assertThat(event.eventType()).isEqualTo("notification.send");
        assertThat(event.payload().notificationType()).isEqualTo("ticket_acknowledged");
        assertThat(event.payload().userId()).isEqualTo(CUSTOMER_ID);
        assertThat(event.payload().email()).isEqualTo("riya@example.com");
        assertThat(event.payload().firstName()).isEqualTo("Riya");
        assertThat(event.payload().ticketId()).isEqualTo(TICKET_ID);
        assertThat(event.payload().title()).isEqualTo("We received your ticket");
        assertThat(event.payload().body()).isEqualTo("Your ticket has been registered.");
        assertThat(event.payload().channels()).containsExactly("in_app", "email");
    }

    @Test
    void occurredAtIsTruncatedToMilliseconds() {
        EventEnvelope<NotificationSendPayload> event = acknowledgement(Instant.parse("2026-12-01T10:15:30.123456789Z"));

        assertThat(event.occurredAt()).isEqualTo(Instant.parse("2026-12-01T10:15:30.123Z"));
    }

    @Test
    void jsonUsesSnakeCaseNamesAndIsoUtcTimes() {
        JsonNode json = EventSchemas.parse(EventJson.toJson(acknowledgement(Instant.parse("2026-12-01T10:15:30.123Z"))));

        assertThat(json.get("event_id").asText()).isEqualTo(EVENT_ID.toString());
        assertThat(json.get("occurred_at").asText()).isEqualTo("2026-12-01T10:15:30.123Z");
        assertThat(json.get("event_version").isInt()).isTrue();
        assertThat(json.at("/payload/notification_type").asText()).isEqualTo("ticket_acknowledged");
        assertThat(json.at("/payload/channels").isArray()).isTrue();
    }

    @Test
    void everyJsonKeyIsSnakeCase() {
        for (JsonNode json : List.of(
                EventSchemas.parse(EventJson.toJson(created("Riya"))),
                EventSchemas.parse(EventJson.toJson(acknowledgement(Instant.now()))))) {
            assertThat(allKeys(json)).isNotEmpty().allMatch(key -> key.matches("[a-z][a-z0-9_]*"));
        }
    }

    @Test
    void aMissingFirstNameIsWrittenAsAnExplicitNullBecauseTheSchemaRequiresTheField() {
        JsonNode json = EventSchemas.parse(EventJson.toJson(created(null)));

        assertThat(json.at("/payload").has("customer_first_name")).isTrue();
        assertThat(json.at("/payload/customer_first_name").isNull()).isTrue();
        assertThat(json.at("/payload/categories/0").has("description")).isTrue();
        assertThat(json.at("/payload/categories/0/description").isNull()).isTrue();
    }

    @Test
    void theSameInputsGiveTheSameJsonSoARetryIsIdentical() {
        assertThat(EventJson.toJson(created("Riya"))).isEqualTo(EventJson.toJson(created("Riya")));
    }

    private static List<String> allKeys(JsonNode node) {
        List<String> keys = new ArrayList<>();
        if (node.isObject()) {
            Iterator<String> names = node.fieldNames();
            while (names.hasNext()) {
                String name = names.next();
                keys.add(name);
                keys.addAll(allKeys(node.get(name)));
            }
        } else if (node.isArray()) {
            node.forEach(child -> keys.addAll(allKeys(child)));
        }
        return keys;
    }
}
