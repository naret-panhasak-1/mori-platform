package com.mori.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.mori.config.AppProperties;
import com.mori.user.User;
import com.mori.user.UserRole;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-that-is-at-least-32-bytes-long";

    private JwtService service(long ttl) {
        return new JwtService(new AppProperties(
                new AppProperties.Jwt(SECRET, ttl, 3600), null, null, null, null));
    }

    @Test
    void roundTripsSubjectAndRole() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setRole(UserRole.ADMIN);
        JwtService service = service(900);

        Claims claims = service.parse(service.generateAccessToken(user));

        assertEquals(user.getId().toString(), claims.getSubject());
        assertEquals("ADMIN", claims.get("role", String.class));
    }

    @Test
    void rejectsTamperedToken() {
        User user = new User();
        user.setId(UUID.randomUUID());
        JwtService service = service(900);
        String token = service.generateAccessToken(user);

        assertThrows(JwtException.class, () -> service.parse(token + "x"));
    }

    @Test
    void rejectsShortSecret() {
        assertThrows(IllegalStateException.class, () -> new JwtService(new AppProperties(
                new AppProperties.Jwt("short", 900, 3600), null, null, null, null)));
    }
}
