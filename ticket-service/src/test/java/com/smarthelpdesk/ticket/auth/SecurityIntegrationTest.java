package com.smarthelpdesk.ticket.auth;

import static com.smarthelpdesk.ticket.auth.JwtTestSupport.token;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smarthelpdesk.testsupport.PostgresTestConfig;
import java.time.Duration;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * End-to-end security tests over real HTTP, with real signed tokens. The service verifies them against a
 * local JWKS server (JwtTestSupport) using the same JwtDecoder bean as production.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(PostgresTestConfig.class)
class SecurityIntegrationTest {

    private static final String WHOAMI = "/api/v1/_test/whoami";

    @DynamicPropertySource
    static void jwks(DynamicPropertyRegistry registry) {
        registry.add("app.security.jwks-url", JwtTestSupport::jwksUrl);
    }

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private ObjectMapper json;

    // --- happy path -----------------------------------------------------------------------------

    @Test
    void validTokenGivesTheControllerTheIdentityFromTheClaims() throws Exception {
        var jwt = token().staff();

        ResponseEntity<String> response = get(WHOAMI, jwt.es256());

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        JsonNode body = json.readTree(response.getBody());
        assertThat(body.get("user_id").asText()).isEqualTo(jwt.userId().toString());
        assertThat(body.get("tenant_id").asText()).isEqualTo(jwt.tenantId().toString());
        assertThat(body.get("user_type").asText()).isEqualTo("STAFF");
    }

    @Test
    void healthEndpointIsOpenWithoutAToken() {
        assertThat(get("/actuator/health", null).getStatusCode().value()).isEqualTo(200);
    }

    // --- 401: no token or a bad one ---------------------------------------------------------------

    @Test
    void missingTokenIsRejectedWithTheApiErrorFormatAndACorrelationId() throws Exception {
        ResponseEntity<String> response = get(WHOAMI, null);

        assertThat(response.getStatusCode().value()).isEqualTo(401);
        JsonNode error = json.readTree(response.getBody()).get("error");
        assertThat(error.get("code").asText()).isEqualTo("UNAUTHORIZED");
        String header = response.getHeaders().getFirst("X-Correlation-Id");
        assertThat(header).isNotBlank();
        assertThat(error.get("correlation_id").asText()).isEqualTo(header);
        assertThat(response.getHeaders().getFirst(HttpHeaders.WWW_AUTHENTICATE)).startsWith("Bearer");
    }

    static Stream<Arguments> rejectedTokens() {
        return Stream.of(
                arguments("expired", token().expiredAgo(Duration.ofMinutes(10)).es256()),
                arguments("signed with a different key (forged)", token().signedByOtherKey().es256()),
                arguments("wrong issuer", token().claim("iss", "http://evil").es256()),
                arguments("wrong audience", token().claim("aud", "anon").es256()),
                arguments("missing tenant_id claim", token().without("tenant_id").es256()),
                arguments("tenant_id is not a UUID", token().claim("tenant_id", "shopkart").es256()),
                arguments("missing user_type claim", token().without("user_type").es256()),
                arguments("unknown user_type", token().claim("user_type", "superadmin").es256()),
                arguments("sub is not a UUID", token().claim("sub", "riya").es256()),
                arguments("HS256 (anon / service_role style)", token().hs256()),
                arguments("alg none (unsigned)", token().unsigned()),
                arguments("garbage", "not-a-jwt"));
    }

    @ParameterizedTest(name = "{0} -> 401")
    @MethodSource("rejectedTokens")
    void badTokensAreRejected(String description, String token) throws Exception {
        ResponseEntity<String> response = get(WHOAMI, token);

        assertThat(response.getStatusCode().value()).isEqualTo(401);
        assertThat(json.readTree(response.getBody()).at("/error/code").asText()).isEqualTo("UNAUTHORIZED");
    }

    @Test
    void unknownRouteIsStill401WithoutATokenSoRoutesAreNotRevealed() {
        assertThat(get("/api/v1/does-not-exist", null).getStatusCode().value()).isEqualTo(401);
    }

    @Test
    void unknownRouteIs404ForAnAuthenticatedUser() {
        assertThat(get("/api/v1/does-not-exist", token().es256()).getStatusCode().value()).isEqualTo(404);
    }

    // --- golden rule 3: identity only from the JWT ----------------------------------------------

    @Test
    void identityInTheBodyQueryOrHeadersIsIgnored() throws Exception {
        var jwt = token(); // a customer of one tenant
        UUID otherTenant = UUID.randomUUID();
        UUID otherUser = UUID.randomUUID();

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(jwt.es256());
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.add("X-Tenant-Id", otherTenant.toString());
        headers.add("X-User-Id", otherUser.toString());
        headers.add("X-User-Type", "staff");
        String body = "{\"tenant_id\":\"" + otherTenant + "\",\"user_id\":\"" + otherUser + "\",\"user_type\":\"staff\"}";

        ResponseEntity<String> response = rest.exchange(
                "/api/v1/_test/echo?tenant_id=" + otherTenant + "&user_id=" + otherUser,
                HttpMethod.POST, new HttpEntity<>(body, headers), String.class);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        JsonNode result = json.readTree(response.getBody());
        assertThat(result.get("tenant_id").asText()).isEqualTo(jwt.tenantId().toString());
        assertThat(result.get("user_id").asText()).isEqualTo(jwt.userId().toString());
        assertThat(result.get("user_type").asText()).isEqualTo("CUSTOMER");
    }

    // --- 403: authenticated, wrong role -------------------------------------------------------------

    @Test
    void customerMayCallACustomerOnlyEndpoint() {
        assertThat(get("/api/v1/_test/customer-only", token().es256()).getStatusCode().value()).isEqualTo(200);
    }

    @Test
    void staffIsForbiddenOnACustomerOnlyEndpoint() throws Exception {
        ResponseEntity<String> response = get("/api/v1/_test/customer-only", token().staff().es256());

        assertThat(response.getStatusCode().value()).isEqualTo(403);
        JsonNode error = json.readTree(response.getBody()).get("error");
        assertThat(error.get("code").asText()).isEqualTo("FORBIDDEN");
        assertThat(error.get("correlation_id").asText())
                .isEqualTo(response.getHeaders().getFirst("X-Correlation-Id"));
    }

    // --- correlation id -----------------------------------------------------------------------------

    @Test
    void aValidIncomingCorrelationIdIsEchoed() {
        String id = UUID.randomUUID().toString();
        HttpHeaders headers = new HttpHeaders();
        headers.add("X-Correlation-Id", id);

        ResponseEntity<String> response = rest.exchange(
                WHOAMI, HttpMethod.GET, new HttpEntity<>(headers), String.class);

        assertThat(response.getHeaders().getFirst("X-Correlation-Id")).isEqualTo(id);
    }

    @Test
    void anInvalidIncomingCorrelationIdIsReplacedSoItCannotPolluteTheLogs() {
        HttpHeaders headers = new HttpHeaders();
        headers.add("X-Correlation-Id", "not-a-uuid fake-log-line level=ERROR");

        ResponseEntity<String> response = rest.exchange(
                WHOAMI, HttpMethod.GET, new HttpEntity<>(headers), String.class);

        String returned = response.getHeaders().getFirst("X-Correlation-Id");
        assertThat(UUID.fromString(returned)).isNotNull();
    }

    // --- helper -----------------------------------------------------------------------------------

    private ResponseEntity<String> get(String path, String bearerToken) {
        HttpHeaders headers = new HttpHeaders();
        if (bearerToken != null) {
            headers.setBearerAuth(bearerToken);
        }
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(headers), String.class);
    }
}
