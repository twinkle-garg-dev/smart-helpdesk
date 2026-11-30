package com.smarthelpdesk.ticket.auth;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.text.ParseException;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Test helper that plays Supabase: it owns an EC (P-256) key pair, serves the public key as a JWKS on a
 * local port (the app under test fetches it exactly as it would from Supabase) and mints tokens.
 * Because the real JwtDecoder bean is used, these tests also cover the production configuration.
 */
public final class JwtTestSupport {

    static final String ISSUER = "http://test-issuer";   // matches application-test.yml
    static final String AUDIENCE = "authenticated";
    static final String KID = "test-key";

    private static final ECKey SIGNING_KEY = newKey();
    private static final ECKey OTHER_KEY = newKey();        // same kid, different key: a forged signature
    private static final HttpServer JWKS_SERVER = startJwksServer();

    private JwtTestSupport() {
    }

    public static String jwksUrl() {
        return "http://127.0.0.1:" + JWKS_SERVER.getAddress().getPort() + "/jwks";
    }

    /** A token Supabase would issue to a customer, valid for an hour. Adjust it with the builder methods. */
    public static Token token() {
        return new Token();
    }

    public static final class Token {
        private final Map<String, Object> claims = new LinkedHashMap<>();
        private ECKey signingKey = SIGNING_KEY;

        private Token() {
            long now = Instant.now().getEpochSecond();
            claims.put("iss", ISSUER);
            claims.put("aud", AUDIENCE);
            claims.put("sub", UUID.randomUUID().toString());
            claims.put("tenant_id", UUID.randomUUID().toString());
            claims.put("user_type", "customer");
            claims.put("role", "authenticated");
            claims.put("iat", now);
            claims.put("exp", now + 3600);
        }

        public Token claim(String name, Object value) {
            claims.put(name, value);
            return this;
        }

        public Token without(String name) {
            claims.remove(name);
            return this;
        }

        public Token staff() {
            return claim("user_type", "staff");
        }

        /** Expired, beyond the decoder's 60 second clock-skew allowance. */
        public Token expiredAgo(Duration age) {
            return claim("exp", Instant.now().minus(age).getEpochSecond());
        }

        public Token signedByOtherKey() {
            this.signingKey = OTHER_KEY;
            return this;
        }

        public UUID userId() {
            return UUID.fromString((String) claims.get("sub"));
        }

        public UUID tenantId() {
            return UUID.fromString((String) claims.get("tenant_id"));
        }

        /** A correctly formed ES256 token (the only kind the service accepts). */
        public String es256() {
            try {
                SignedJWT jwt = new SignedJWT(
                        new JWSHeader.Builder(JWSAlgorithm.ES256).keyID(KID).build(), claimsSet());
                jwt.sign(new ECDSASigner(signingKey));
                return jwt.serialize();
            } catch (JOSEException e) {
                throw new IllegalStateException(e);
            }
        }

        /** HS256 is what Supabase's public anon / service_role keys use; the service must refuse it. */
        public String hs256() {
            try {
                byte[] secret = new byte[32];
                new SecureRandom().nextBytes(secret);
                SignedJWT jwt = new SignedJWT(
                        new JWSHeader.Builder(JWSAlgorithm.HS256).keyID(KID).build(), claimsSet());
                jwt.sign(new MACSigner(secret));
                return jwt.serialize();
            } catch (JOSEException e) {
                throw new IllegalStateException(e);
            }
        }

        /** An unsigned token ("alg": "none"). */
        public String unsigned() {
            return new PlainJWT(claimsSet()).serialize();
        }

        private JWTClaimsSet claimsSet() {
            try {
                return JWTClaimsSet.parse(claims);
            } catch (ParseException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    private static ECKey newKey() {
        try {
            return new ECKeyGenerator(Curve.P_256).keyID(KID).generate();
        } catch (JOSEException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static HttpServer startJwksServer() {
        try {
            byte[] body = new JWKSet(SIGNING_KEY.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/jwks", exchange -> {
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                try (var out = exchange.getResponseBody()) {
                    out.write(body);
                }
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new ExceptionInInitializerError(e);
        }
    }
}
