package com.smarthelpdesk.ticket.me;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smarthelpdesk.testsupport.PostgresTestConfig;
import com.smarthelpdesk.ticket.auth.JwtTestSupport;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(PostgresTestConfig.class)
class MeApiTest {

    private static final String ME = "/api/v1/me";

    @DynamicPropertySource
    static void jwks(DynamicPropertyRegistry registry) {
        registry.add("app.security.jwks-url", JwtTestSupport::jwksUrl);
    }

    @Autowired
    private TestRestTemplate rest;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ObjectMapper json;

    private UUID shopkart;
    private UUID abcCollege;
    private UUID riya;      // customer of ShopKart
    private UUID priya;     // staff of ShopKart

    @BeforeEach
    void seed() {
        jdbc.execute("TRUNCATE tickets, categories, team_members, teams, profiles, tenants, auth.users CASCADE");
        shopkart = insertTenant("ShopKart", "shopkart");
        abcCollege = insertTenant("ABC College", "abc-college");
        riya = insertUser(shopkart, "customer", "Riya", "Sharma");
        priya = insertUser(shopkart, "staff", "Priya", "Nair");
    }

    @Test
    void aCustomerSeesTheirOwnProfileAndTenant() throws Exception {
        ResponseEntity<String> response = get(token(riya, shopkart));

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        JsonNode body = json.readTree(response.getBody());
        assertThat(body.get("user_id").asText()).isEqualTo(riya.toString());
        assertThat(body.get("first_name").asText()).isEqualTo("Riya");
        assertThat(body.get("last_name").asText()).isEqualTo("Sharma");
        assertThat(body.get("user_type").asText()).isEqualTo("customer");
        assertThat(body.at("/tenant/id").asText()).isEqualTo(shopkart.toString());
        assertThat(body.at("/tenant/slug").asText()).isEqualTo("shopkart");
        assertThat(body.at("/tenant/name").asText()).isEqualTo("ShopKart");
    }

    @Test
    void staffCanCallItToo() throws Exception {
        JsonNode body = json.readTree(get(token(priya, shopkart)).getBody());

        assertThat(body.get("user_type").asText()).isEqualTo("staff");
    }

    @Test
    void aTokenWhoseTenantDoesNotMatchTheProfileFindsNothing() throws Exception {
        // Riya's user id with ABC College's tenant id: the profile belongs to ShopKart, so 404 (no leak of ShopKart's data)
        ResponseEntity<String> response = get(token(riya, abcCollege));

        assertThat(response.getStatusCode().value()).isEqualTo(404);
        assertThat(json.readTree(response.getBody()).at("/error/code").asText()).isEqualTo("PROFILE_NOT_FOUND");
        assertThat(response.getBody()).doesNotContain("ShopKart").doesNotContain("Riya");
    }

    @Test
    void aValidTokenForAUserWithoutAProfileIs404() {
        ResponseEntity<String> response = get(token(UUID.randomUUID(), shopkart));

        assertThat(response.getStatusCode().value()).isEqualTo(404);
    }

    @Test
    void requiresAToken() {
        HttpHeaders headers = new HttpHeaders();

        ResponseEntity<String> response = rest.exchange(ME, HttpMethod.GET, new HttpEntity<>(headers), String.class);

        assertThat(response.getStatusCode().value()).isEqualTo(401);
    }

    private ResponseEntity<String> get(String bearer) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(bearer);
        return rest.exchange(ME, HttpMethod.GET, new HttpEntity<>(headers), String.class);
    }

    private static String token(UUID user, UUID tenant) {
        return JwtTestSupport.token().claim("sub", user.toString()).claim("tenant_id", tenant.toString()).es256();
    }

    private UUID insertTenant(String name, String slug) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO tenants (id, name, slug) VALUES (?, ?, ?)", id, name, slug);
        return id;
    }

    private UUID insertUser(UUID tenant, String userType, String firstName, String lastName) {
        UUID id = UUID.randomUUID();
        String email = id + "@example.test";
        jdbc.update("INSERT INTO auth.users (id, email) VALUES (?, ?)", id, email);
        jdbc.update("INSERT INTO profiles (id, tenant_id, email, first_name, last_name, user_type)"
                + " VALUES (?, ?, ?, ?, ?, ?::user_type)", id, tenant, email, firstName, lastName, userType);
        return id;
    }
}
