package com.medilink.gateway;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.*;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.*;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import java.net.InetSocketAddress;
import java.time.Instant;
import java.util.Date;
import static org.junit.jupiter.api.Assertions.*;

class JwtValidationTest {
    @Test void validatesSignatureIssuerAudienceAndTime() throws Exception {
        RSAKey key = new RSAKeyGenerator(2048).keyID("test").generate();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/protocol/openid-connect/certs", exchange -> {
            byte[] body = new JWKSet(key.toPublicJWK()).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (var output = exchange.getResponseBody()) { output.write(body); }
        });
        server.start();
        try {
            String issuer = "http://127.0.0.1:" + server.getAddress().getPort();
            var decoder = new SecurityConfig().jwtDecoder(issuer);
            Instant now = Instant.now();
            assertNotNull(decoder.decode(token(key, issuer, "medilink-api", now.plusSeconds(300), now)).block());
            assertThrows(Exception.class, () -> decoder.decode(token(key, issuer, "other", now.plusSeconds(300), now)).block());
            assertThrows(Exception.class, () -> decoder.decode(token(key, "https://wrong.invalid", "medilink-api", now.plusSeconds(300), now)).block());
            assertThrows(Exception.class, () -> decoder.decode(token(key, issuer, "medilink-api", now.minusSeconds(300), now.minusSeconds(600))).block());
            assertThrows(Exception.class, () -> decoder.decode(token(key, issuer, "medilink-api", now.plusSeconds(600), now.plusSeconds(300))).block());
            RSAKey other = new RSAKeyGenerator(2048).keyID("test").generate();
            assertThrows(Exception.class, () -> decoder.decode(token(other, issuer, "medilink-api", now.plusSeconds(300), now)).block());
        } finally {
            server.stop(0);
        }
    }

    private String token(RSAKey key, String issuer, String audience, Instant expires, Instant notBefore) throws Exception {
        var claims = new JWTClaimsSet.Builder().issuer(issuer).subject("demo").audience(audience)
            .expirationTime(Date.from(expires)).notBeforeTime(Date.from(notBefore)).build();
        var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("test").build(), claims);
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }
}
