package com.smarthelpdesk.ticket.events;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The contract test (golden rule 5): events built by our code must satisfy the JSON Schemas in shared/events,
 * and the schemas must reject what they are meant to reject. The AI Agent and Notification Service validate
 * with the same files.
 */
class EventContractTest {

    private static final String TICKET_CREATED = "ticket.created.v1.json";
    private static final String NOTIFICATION_SEND = "notification.send.v1.json";
    private static final String ENVELOPE = "envelope.v1.json";

    private static final UUID EVENT_ID = UUID.fromString("0a1b2c3d-1111-4222-8333-444455556666");
    private static final UUID TENANT_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID CORRELATION_ID = UUID.fromString("c0ffee00-1111-4222-8333-444455556666");
    private static final UUID TICKET_ID = UUID.fromString("7a7a7a7a-1111-4222-8333-444455556666");
    private static final UUID CUSTOMER_ID = UUID.fromString("cccccccc-1111-4222-8333-444455556666");
    private static final Instant NOW = Instant.parse("2026-12-01T10:15:30.123Z");

    // ---------------------------------------------------------------------------------- builders

    private static ObjectNode ticketCreated() {
        TicketCreatedPayload payload = new TicketCreatedPayload(
                TICKET_ID, CUSTOMER_ID, "Riya",
                "Payment deducted but order not confirmed",
                "I paid ₹2000 yesterday and my order is still not confirmed.",
                List.of(
                        new TicketCreatedPayload.CategoryInfo("Payment", "Payments, refunds, failed transactions", true),
                        new TicketCreatedPayload.CategoryInfo("Other", "Anything else", false)));
        return (ObjectNode) EventSchemas.parse(EventJson.toJson(
                TicketEvents.ticketCreated(EVENT_ID, NOW, TENANT_ID, CORRELATION_ID, payload)));
    }

    private static ObjectNode notification() {
        return (ObjectNode) EventSchemas.parse(EventJson.toJson(TicketEvents.ticketAcknowledged(
                EVENT_ID, NOW, TENANT_ID, CORRELATION_ID, CUSTOMER_ID, "riya@example.com", "Riya", TICKET_ID)));
    }

    private static ObjectNode payloadOf(ObjectNode event) {
        return (ObjectNode) event.get("payload");
    }

    private static ObjectNode firstCategory(ObjectNode event) {
        return (ObjectNode) payloadOf(event).get("categories").get(0);
    }

    private static ArrayNode array(String... values) {
        ArrayNode array = JsonNodeFactory.instance.arrayNode();
        for (String value : values) {
            array.add(value);
        }
        return array;
    }

    private record Case(String description, Consumer<ObjectNode> mutation) {
        @Override
        public String toString() {
            return description;
        }
    }

    private static Arguments rejects(String description, Consumer<ObjectNode> mutation) {
        return Arguments.of(new Case(description, mutation));
    }

    // ------------------------------------------------------------------------- the schemas themselves

    @Test
    void everySchemaFileIsAValidJsonSchema() {
        for (String file : List.of(ENVELOPE, TICKET_CREATED, NOTIFICATION_SEND)) {
            assertThat(EventSchemas.validateSchemaDocument(EventSchemas.read(file))).as(file).isEmpty();
        }
    }

    @Test
    void everyEventSchemaIsNamedAfterTheEventAndVersionItDescribes() {
        List<Path> files = EventSchemas.eventSchemaFiles();
        assertThat(files).isNotEmpty();
        for (Path file : files) {
            String name = file.getFileName().toString();                    // e.g. ticket.created.v1.json
            String eventType = name.replaceFirst("\\.v\\d+\\.json$", "");   // ticket.created
            int version = Integer.parseInt(name.replaceFirst(".*\\.v(\\d+)\\.json$", "$1"));
            JsonNode schema = EventSchemas.read(name);

            assertThat(schema.at("/properties/event_type/const").asText()).as(name).isEqualTo(eventType);
            assertThat(schema.at("/properties/event_version/const").asInt()).as(name).isEqualTo(version);
            assertThat(schema.get("$id").asText()).as(name).endsWith("/" + name);
        }
    }

    @Test
    void theEventSchemasMatchWhatTheProducerBuilds() {
        assertThat(EventSchemas.eventSchemaFiles()).extracting(p -> p.getFileName().toString())
                .contains(TICKET_CREATED, NOTIFICATION_SEND);
    }

    // ----------------------------------------------------------------------------- what we produce

    @Test
    void ticketCreatedBuiltByTheProducerIsValid() {
        assertThat(EventSchemas.validate(TICKET_CREATED, ticketCreated())).isEmpty();
        assertThat(EventSchemas.validate(ENVELOPE, ticketCreated())).isEmpty();
    }

    @Test
    void notificationSendBuiltByTheProducerIsValid() {
        assertThat(EventSchemas.validate(NOTIFICATION_SEND, notification())).isEmpty();
        assertThat(EventSchemas.validate(ENVELOPE, notification())).isEmpty();
    }

    // ------------------------------------------------------------- allowed variations (must stay valid)

    @Test
    void aMissingFirstNameAndACategoryWithoutDescriptionAreAllowed() {
        ObjectNode event = ticketCreated();
        payloadOf(event).putNull("customer_first_name");
        firstCategory(event).putNull("description");

        assertThat(EventSchemas.validate(TICKET_CREATED, event)).isEmpty();
    }

    @Test
    void consumersMustIgnoreUnknownFieldsSoNewFieldsDoNotBreakTheContract() {
        ObjectNode ticket = ticketCreated();
        ticket.put("added_later", 1);
        payloadOf(ticket).put("priority_hint", "high");
        firstCategory(ticket).put("colour", "red");
        ObjectNode notification = notification();
        payloadOf(notification).put("added_later", true);

        assertThat(EventSchemas.validate(TICKET_CREATED, ticket)).isEmpty();
        assertThat(EventSchemas.validate(NOTIFICATION_SEND, notification)).isEmpty();
    }

    @Test
    void titleAndDescriptionAreAcceptedAtTheirExactLimits() {
        for (int[] lengths : new int[][] {{3, 10}, {200, 5000}}) {
            ObjectNode event = ticketCreated();
            payloadOf(event).put("title", "t".repeat(lengths[0]));
            payloadOf(event).put("description", "d".repeat(lengths[1]));

            assertThat(EventSchemas.validate(TICKET_CREATED, event)).as("lengths " + lengths[0] + "/" + lengths[1]).isEmpty();
        }
    }

    @Test
    void anyAddressSupabaseAcceptsIsAcceptedEvenOnADomainAStrictEmailValidatorWouldRefuse() {
        for (String email : List.of("riya@example.test", "riya+tickets@mail.example.co.in", "a.b-c_d@sub.domain.test")) {
            ObjectNode event = notification();
            payloadOf(event).put("email", email);

            assertThat(EventSchemas.validate(NOTIFICATION_SEND, event)).as(email).isEmpty();
        }
    }

    @Test
    void everyNotificationTypeAndChannelCombinationInTheSpecIsAccepted() {
        for (String type : List.of("ticket_acknowledged", "ai_replied", "staff_replied", "ticket_resolved")) {
            ObjectNode event = notification();
            payloadOf(event).put("notification_type", type);
            assertThat(EventSchemas.validate(NOTIFICATION_SEND, event)).as(type).isEmpty();
        }
        for (List<String> channels : List.of(List.of("in_app"), List.of("email"), List.of("in_app", "email"))) {
            ObjectNode event = notification();
            payloadOf(event).set("channels", array(channels.toArray(String[]::new)));
            assertThat(EventSchemas.validate(NOTIFICATION_SEND, event)).as(channels.toString()).isEmpty();
        }
        ObjectNode noName = notification();
        payloadOf(noName).putNull("first_name");
        assertThat(EventSchemas.validate(NOTIFICATION_SEND, noName)).isEmpty();
    }

    // ------------------------------------------------------------------- ticket.created must reject

    static Stream<Arguments> invalidTicketCreated() {
        return Stream.of(
                // envelope
                rejects("missing event_id", e -> e.remove("event_id")),
                rejects("missing event_type", e -> e.remove("event_type")),
                rejects("missing event_version", e -> e.remove("event_version")),
                rejects("missing occurred_at", e -> e.remove("occurred_at")),
                rejects("missing tenant_id", e -> e.remove("tenant_id")),
                rejects("missing correlation_id", e -> e.remove("correlation_id")),
                rejects("missing payload", e -> e.remove("payload")),
                rejects("event_id is not a UUID", e -> e.put("event_id", "not-a-uuid")),
                rejects("tenant_id is not a UUID", e -> e.put("tenant_id", "shopkart")),
                rejects("correlation_id is empty", e -> e.put("correlation_id", "")),
                rejects("event_type belongs to another event", e -> e.put("event_type", "notification.send")),
                rejects("event_version is 2", e -> e.put("event_version", 2)),
                rejects("event_version is a string", e -> e.put("event_version", "1")),
                rejects("occurred_at is not a date", e -> e.put("occurred_at", "yesterday")),
                rejects("occurred_at has no time zone", e -> e.put("occurred_at", "2026-12-01T10:00:00")),
                // payload
                rejects("missing ticket_id", e -> payloadOf(e).remove("ticket_id")),
                rejects("missing customer_id", e -> payloadOf(e).remove("customer_id")),
                rejects("missing customer_first_name (null is allowed, absent is not)", e -> payloadOf(e).remove("customer_first_name")),
                rejects("missing title", e -> payloadOf(e).remove("title")),
                rejects("missing description", e -> payloadOf(e).remove("description")),
                rejects("missing categories", e -> payloadOf(e).remove("categories")),
                rejects("ticket_id is not a UUID", e -> payloadOf(e).put("ticket_id", "42")),
                rejects("customer_id is not a UUID", e -> payloadOf(e).put("customer_id", "riya")),
                rejects("customer_first_name is a number", e -> payloadOf(e).put("customer_first_name", 5)),
                rejects("title too short", e -> payloadOf(e).put("title", "ab")),
                rejects("title too long", e -> payloadOf(e).put("title", "t".repeat(201))),
                rejects("title is null", e -> payloadOf(e).putNull("title")),
                rejects("description too short", e -> payloadOf(e).put("description", "too short")),
                rejects("description too long", e -> payloadOf(e).put("description", "d".repeat(5001))),
                // categories
                rejects("categories is empty", e -> payloadOf(e).set("categories", JsonNodeFactory.instance.arrayNode())),
                rejects("categories is not an array", e -> payloadOf(e).put("categories", "Payment")),
                rejects("categories has no 'Other' (every tenant must have it)", e -> {
                    ArrayNode only = JsonNodeFactory.instance.arrayNode();
                    only.add(firstCategory(e).deepCopy());
                    payloadOf(e).set("categories", only);
                }),
                rejects("a category has no name", e -> firstCategory(e).remove("name")),
                rejects("a category name is empty", e -> firstCategory(e).put("name", "")),
                rejects("a category has no allow_auto_resolve", e -> firstCategory(e).remove("allow_auto_resolve")),
                rejects("allow_auto_resolve is not a boolean", e -> firstCategory(e).put("allow_auto_resolve", "yes")),
                rejects("a category has no description field", e -> firstCategory(e).remove("description")));
    }

    @ParameterizedTest(name = "ticket.created rejects: {0}")
    @MethodSource("invalidTicketCreated")
    void ticketCreatedSchemaRejects(Case invalid) {
        ObjectNode event = ticketCreated();
        invalid.mutation().accept(event);

        assertThat(EventSchemas.validate(TICKET_CREATED, event)).isNotEmpty();
    }

    // --------------------------------------------------------------- notification.send must reject

    static Stream<Arguments> invalidNotification() {
        return Stream.of(
                rejects("missing event_id", e -> e.remove("event_id")),
                rejects("missing payload", e -> e.remove("payload")),
                rejects("event_type belongs to another event", e -> e.put("event_type", "ticket.created")),
                rejects("event_version is 2", e -> e.put("event_version", 2)),
                rejects("missing notification_type", e -> payloadOf(e).remove("notification_type")),
                rejects("missing user_id", e -> payloadOf(e).remove("user_id")),
                rejects("missing email", e -> payloadOf(e).remove("email")),
                rejects("missing first_name (null is allowed, absent is not)", e -> payloadOf(e).remove("first_name")),
                rejects("missing ticket_id", e -> payloadOf(e).remove("ticket_id")),
                rejects("missing title", e -> payloadOf(e).remove("title")),
                rejects("missing body", e -> payloadOf(e).remove("body")),
                rejects("missing channels", e -> payloadOf(e).remove("channels")),
                rejects("unknown notification_type", e -> payloadOf(e).put("notification_type", "ticket_deleted")),
                rejects("user_id is not a UUID", e -> payloadOf(e).put("user_id", "riya")),
                rejects("ticket_id is not a UUID", e -> payloadOf(e).put("ticket_id", "1")),
                rejects("email is not an email", e -> payloadOf(e).put("email", "riya")),
                rejects("email has no domain", e -> payloadOf(e).put("email", "riya@")),
                rejects("first_name is a number", e -> payloadOf(e).put("first_name", 5)),
                rejects("title is empty", e -> payloadOf(e).put("title", "")),
                rejects("body is empty", e -> payloadOf(e).put("body", "")),
                rejects("channels is empty", e -> payloadOf(e).set("channels", JsonNodeFactory.instance.arrayNode())),
                rejects("channels repeats a channel", e -> payloadOf(e).set("channels", array("email", "email"))),
                rejects("channels has an unknown channel", e -> payloadOf(e).set("channels", array("sms"))),
                rejects("channels is a string", e -> payloadOf(e).put("channels", "email")));
    }

    @ParameterizedTest(name = "notification.send rejects: {0}")
    @MethodSource("invalidNotification")
    void notificationSendSchemaRejects(Case invalid) {
        ObjectNode event = notification();
        invalid.mutation().accept(event);

        assertThat(EventSchemas.validate(NOTIFICATION_SEND, event)).isNotEmpty();
    }

    // ------------------------------------------------------------------------------------- envelope

    @Test
    void theGenericEnvelopeRejectsAnEventWithoutAPayload() {
        ObjectNode event = ticketCreated();
        event.remove("payload");

        assertThat(EventSchemas.validate(ENVELOPE, event)).isNotEmpty();
    }
}
