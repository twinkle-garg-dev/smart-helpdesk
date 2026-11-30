package com.smarthelpdesk.ticket.ticket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.smarthelpdesk.ticket.common.InvalidRequestException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TicketCursorTest {

    @Test
    void roundTripsWithMicrosecondPrecision() {
        TicketCursor original = new TicketCursor(Instant.parse("2026-11-30T10:15:30.123456Z"), UUID.randomUUID());

        TicketCursor decoded = TicketCursor.decode(original.encode());

        assertThat(decoded).isEqualTo(original);
    }

    @Test
    void isUrlSafe() {
        String encoded = new TicketCursor(Instant.now(), UUID.randomUUID()).encode();

        assertThat(encoded).matches("[A-Za-z0-9_-]+");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "garbage", "!!!not-base64!!!", "bm90LWEtY3Vyc29y"})
    void rejectsGarbage(String cursor) {
        assertThatThrownBy(() -> TicketCursor.decode(cursor))
                .isInstanceOf(InvalidRequestException.class)
                .extracting(e -> ((InvalidRequestException) e).getCode())
                .isEqualTo("INVALID_CURSOR");
    }

    @Test
    void rejectsValidBase64WithTheWrongContent() {
        String badTime = encode("not-a-time|" + UUID.randomUUID());
        String badId = encode(Instant.now() + "|not-a-uuid");
        String tooManyParts = encode(Instant.now() + "|" + UUID.randomUUID() + "|extra");

        assertThatThrownBy(() -> TicketCursor.decode(badTime)).isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> TicketCursor.decode(badId)).isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> TicketCursor.decode(tooManyParts)).isInstanceOf(InvalidRequestException.class);
    }

    private static String encode(String raw) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }
}
