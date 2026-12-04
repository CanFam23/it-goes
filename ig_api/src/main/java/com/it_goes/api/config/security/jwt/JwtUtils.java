package com.it_goes.api.config.security.jwt;

import com.it_goes.api.config.security.user.UserDetailsImpl;
import com.it_goes.api.jpa.model.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import io.jsonwebtoken.*;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

import java.security.Key;
import java.util.Date;

@Component
public class JwtUtils {
    private final Logger logger = LoggerFactory.getLogger(this.getClass().getName());

    @Value("${jwt.secret}")
    private String jwtSecret;

    @Value("${jwt.expirationMs}")
    private int jwtExpirationMs;

    /** Claim holding the user's session version; tokens without it count as version 0. */
    static final String SESSION_VERSION = "sv";

    public String generateJwtToken(Authentication authentication) {
        return generateJwtToken(((UserDetailsImpl) authentication.getPrincipal()).getUser());
    }

    public String generateJwtToken(User user) {
        return Jwts.builder()
                .setSubject(user.getUsername())
                .claim(SESSION_VERSION, user.getSessionVersion())
                .setIssuedAt(new Date())
                .setExpiration(new Date((new Date()).getTime() + jwtExpirationMs))
                .signWith(key(), SignatureAlgorithm.HS256)
                .compact();
    }

    private Key key() {
        return Keys.hmacShaKeyFor(Decoders.BASE64.decode(jwtSecret));
    }

    public String getUserNameFromJwtToken(String token) {
        return Jwts.parserBuilder().setSigningKey(key()).build()
                .parseClaimsJws(token).getBody().getSubject();
    }

    public int getSessionVersion(String token) {
        final Integer version = Jwts.parserBuilder().setSigningKey(key()).build()
                .parseClaimsJws(token).getBody().get(SESSION_VERSION, Integer.class);
        return version == null ? 0 : version;
    }

    /** The HTTP-only sign-in cookie; {@code secure} is off only for local HTTP dev. */
    public static ResponseCookie authCookie(String jwt, boolean secure) {
        return ResponseCookie.from("token", jwt)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Lax")
                .path("/")
                .maxAge(86400)
                .build();
    }

    public boolean validateJwtToken(String authToken) {
        try {
            Jwts.parserBuilder().setSigningKey(key()).build().parse(authToken);
            return true;
        } catch (ExpiredJwtException e) {
            logger.debug("Rejected expired JWT");
        } catch (JwtException | IllegalArgumentException e) {
            // Malformed, unsupported, or bad signature (e.g. signed with a rotated key).
            logger.warn("Rejected invalid JWT ({})", e.getClass().getSimpleName());
        }

        return false;
    }
}
