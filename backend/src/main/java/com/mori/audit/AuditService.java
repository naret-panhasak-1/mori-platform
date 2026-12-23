package com.mori.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mori.common.PageResponse;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Writes the append-only audit trail (who, what, when, before, after, IP). Calls join the caller's
 * transaction, so an action and its audit row commit or roll back together.
 */
@Service
public class AuditService {

    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() { };

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public AuditService(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    @Transactional
    public void record(UUID actorId, String action, String entityType, Object entityId, Object before, Object after) {
        jdbc.update("insert into audit_logs (actor_id, action, entity_type, entity_id, before_state, after_state, "
                        + "ip_address) values (?, ?, ?, ?, ?::jsonb, ?::jsonb, ?)",
                actorId, action, entityType, entityId == null ? null : entityId.toString(), json(before),
                json(after), clientIp());
    }

    /** Plain-map copy of an entity for before/after states. Secrets are excluded by @JsonIgnore on the entities. */
    public Map<String, Object> snapshot(Object entity) {
        return entity == null ? null : new LinkedHashMap<>(mapper.convertValue(entity, MAP));
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditEntry> search(String entityType, String entityId, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);
        StringBuilder where = new StringBuilder(" where 1 = 1");
        java.util.ArrayList<Object> args = new java.util.ArrayList<>();
        if (entityType != null && !entityType.isBlank()) {
            where.append(" and entity_type = ?");
            args.add(entityType);
        }
        if (entityId != null && !entityId.isBlank()) {
            where.append(" and entity_id = ?");
            args.add(entityId);
        }
        Long total = jdbc.queryForObject("select count(*) from audit_logs" + where, Long.class, args.toArray());
        java.util.ArrayList<Object> pageArgs = new java.util.ArrayList<>(args);
        pageArgs.add(safeSize);
        pageArgs.add(safePage * safeSize);
        List<AuditEntry> rows = jdbc.query("select id, actor_id, action, entity_type, entity_id, "
                + "before_state::text as before_state, after_state::text as after_state, ip_address, created_at "
                + "from audit_logs" + where + " order by created_at desc limit ? offset ?", (rs, i) -> new AuditEntry(
                        rs.getObject("id", UUID.class), rs.getObject("actor_id", UUID.class), rs.getString("action"),
                        rs.getString("entity_type"), rs.getString("entity_id"), tree(rs.getString("before_state")),
                        tree(rs.getString("after_state")), rs.getString("ip_address"),
                        rs.getTimestamp("created_at").toInstant()), pageArgs.toArray());
        return PageResponse.of(new PageImpl<>(rows, PageRequest.of(safePage, safeSize), total == null ? 0 : total),
                e -> e);
    }

    public record AuditEntry(UUID id, UUID actorId, String action, String entityType, String entityId,
                             JsonNode before, JsonNode after, String ipAddress, Instant createdAt) {
    }

    private String json(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialize audit state", e);
        }
    }

    private JsonNode tree(String value) {
        if (value == null) {
            return null;
        }
        try {
            return mapper.readTree(value);
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    private static String clientIp() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest().getRemoteAddr();
        }
        return null;
    }
}
