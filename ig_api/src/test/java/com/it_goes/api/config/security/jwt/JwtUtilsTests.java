package com.it_goes.api.config.security.jwt;

import com.it_goes.api.jpa.model.User;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;

class JwtUtilsTests {
    private static final String SECRET = "dGVzdC1zZWNyZXQtdGhhdC1pcy1hdC1sZWFzdC0zMi1ieXRlcyE=";

    private static JwtUtils jwtUtils() {
        final JwtUtils utils = new JwtUtils();
        ReflectionTestUtils.setField(utils, "jwtSecret", SECRET);
        ReflectionTestUtils.setField(utils, "jwtExpirationMs", 60_000);
        return utils;
    }

    @Test
    void tokensCarryTheUsersSessionVersion() {
        final User user = new User("alice", "alice@example.com", "hash", "Alice", "Skier", null);
        user.endOtherSessions();
        user.endOtherSessions();

        final String token = jwtUtils().generateJwtToken(user);

        assertThat(jwtUtils().validateJwtToken(token)).isTrue();
        assertThat(jwtUtils().getUserNameFromJwtToken(token)).isEqualTo("alice");
        assertThat(jwtUtils().getSessionVersion(token)).isEqualTo(2);
    }

    @Test
    void tokensIssuedBeforeSessionVersionsCountAsVersionZero() {
        final String token = Jwts.builder().setSubject("alice").setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET)), SignatureAlgorithm.HS256).compact();

        assertThat(jwtUtils().getSessionVersion(token)).isZero();
    }

    @Test
    void theCookieIsHttpOnlyAndLax() {
        final String cookie = JwtUtils.authCookie("abc", true).toString();
        assertThat(cookie).startsWith("token=abc").contains("HttpOnly", "Secure", "SameSite=Lax", "Path=/");
    }
}
