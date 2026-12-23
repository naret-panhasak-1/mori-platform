package com.mori;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.core.type.TypeReference;
import com.mori.common.JsonCache;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Starts the whole backend against a real PostgreSQL and Redis (Docker is required) and checks what unit tests
 * cannot: the migrations, the Redis cache, and the permission rules on the real HTTP API.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class BackendIT {

    private static final String ROOT_EMAIL = "root@mori.test";
    private static final String ROOT_PASSWORD = "Bootstrap-Passw0rd";
    private static final String STAFF_PASSWORD = "Str0ngPassw0rd-x";

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("mori.jwt.secret", () -> "integration-test-secret-integration-test-secret-1234");
        registry.add("mori.payment.provider", () -> "mock");
        registry.add("mori.payment.webhook-secret", () -> "integration-webhook-secret");
        registry.add("mori.bootstrap-admin.email", () -> ROOT_EMAIL);
        registry.add("mori.bootstrap-admin.password", () -> ROOT_PASSWORD);
    }

    @Autowired
    TestRestTemplate http;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    JsonCache cache;

    @Test
    void allMigrationsApplyToAnEmptyDatabase() {
        Integer applied = jdbc.queryForObject("select count(*) from flyway_schema_history where success", Integer.class);
        assertNotNull(applied);
        assertTrue(applied >= 6, "expected V1..V6 to be applied but found " + applied);
        Integer permissionsColumn = jdbc.queryForObject(
                "select count(*) from information_schema.columns where table_name = 'users' and column_name = 'permissions'",
                Integer.class);
        assertEquals(1, permissionsColumn);
    }

    @Test
    void healthEndpointIsUp() {
        ResponseEntity<String> response = http.getForEntity("/actuator/health", String.class);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertTrue(response.getBody().contains("UP"));
    }

    @Test
    void theCacheServesFromRedisUntilItIsCleared() {
        String key = JsonCache.MENU + "it-" + UUID.randomUUID();
        AtomicInteger loads = new AtomicInteger();
        TypeReference<List<String>> type = new TypeReference<>() { };

        List<String> first = cache.get(key, Duration.ofMinutes(1), type, () -> {
            loads.incrementAndGet();
            return List.of("a", "b");
        });
        List<String> second = cache.get(key, Duration.ofMinutes(1), type, () -> {
            loads.incrementAndGet();
            return List.of("changed");
        });
        assertEquals(List.of("a", "b"), first);
        assertEquals(List.of("a", "b"), second);
        assertEquals(1, loads.get());

        cache.evictContent();
        List<String> third = cache.get(key, Duration.ofMinutes(1), type, () -> {
            loads.incrementAndGet();
            return List.of("fresh");
        });
        assertEquals(List.of("fresh"), third);
        assertEquals(2, loads.get());
    }

    /** Back-office endpoints added in V1.1: coupons, tiers, support, segments and reports. */
    private static final List<String> V11_ADMIN_PATHS = List.of("/api/v1/admin/coupons", "/api/v1/admin/loyalty/tiers",
            "/api/v1/admin/support/tickets", "/api/v1/admin/segments", "/api/v1/admin/reports/sales");

    @Test
    void adminPermissionsAreEnforcedOnTheApi() {
        String rootToken = login(ROOT_EMAIL, ROOT_PASSWORD);

        // An ADMIN with a custom permission list can see orders but nothing else.
        String limitedEmail = "limited-" + UUID.randomUUID() + "@mori.test";
        createStaff(rootToken, limitedEmail, "ADMIN", List.of("VIEW_ORDERS"));
        String limited = login(limitedEmail, STAFF_PASSWORD);
        assertEquals(HttpStatus.OK, get(limited, "/api/v1/admin/orders").getStatusCode());
        assertEquals(HttpStatus.FORBIDDEN, get(limited, "/api/v1/admin/outlets").getStatusCode());
        assertEquals(HttpStatus.FORBIDDEN, get(limited, "/api/v1/admin/users").getStatusCode());
        for (String path : V11_ADMIN_PATHS) {
            assertEquals(HttpStatus.FORBIDDEN, get(limited, path).getStatusCode(), path);
        }

        // An ADMIN without a custom list gets the role defaults: everything except managing admins.
        String defaultEmail = "default-" + UUID.randomUUID() + "@mori.test";
        createStaff(rootToken, defaultEmail, "ADMIN", null);
        String defaults = login(defaultEmail, STAFF_PASSWORD);
        assertEquals(HttpStatus.OK, get(defaults, "/api/v1/admin/outlets").getStatusCode());
        assertEquals(HttpStatus.FORBIDDEN, get(defaults, "/api/v1/admin/users").getStatusCode());
        for (String path : V11_ADMIN_PATHS) {
            assertEquals(HttpStatus.OK, get(defaults, path).getStatusCode(), path);
        }

        // The super admin can do everything, and no token means no access.
        assertEquals(HttpStatus.OK, get(rootToken, "/api/v1/admin/users").getStatusCode());
        assertEquals(HttpStatus.UNAUTHORIZED, http.getForEntity("/api/v1/admin/orders", String.class).getStatusCode());
    }

    private String login(String email, String password) {
        ResponseEntity<Map> response = http.postForEntity("/api/v1/auth/admin/login",
                Map.of("email", email, "password", password, "deviceId", "it-device"), Map.class);
        assertEquals(HttpStatus.OK, response.getStatusCode(), "login failed for " + email);
        return (String) response.getBody().get("accessToken");
    }

    private void createStaff(String token, String email, String role, List<String> permissions) {
        Map<String, Object> body = new java.util.HashMap<>();
        body.put("email", email);
        body.put("password", STAFF_PASSWORD);
        body.put("fullName", "Integration Test");
        body.put("role", role);
        if (permissions != null) {
            body.put("permissions", permissions);
        }
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        ResponseEntity<String> response = http.exchange("/api/v1/admin/users", HttpMethod.POST,
                new HttpEntity<>(body, headers), String.class);
        assertTrue(response.getStatusCode().is2xxSuccessful(), "create staff failed: " + response.getBody());
    }

    private ResponseEntity<String> get(String token, String path) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return http.exchange(path, HttpMethod.GET, new HttpEntity<>(headers), String.class);
    }
}
