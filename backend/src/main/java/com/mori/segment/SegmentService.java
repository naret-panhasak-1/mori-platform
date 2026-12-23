package com.mori.segment;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mori.audit.AuditService;
import com.mori.common.AppException;
import com.mori.common.PageResponse;
import com.mori.membership.TierResolver;
import com.mori.membership.TierService;
import com.mori.segment.SegmentDtos.PreviewDto;
import com.mori.segment.SegmentDtos.SegmentCustomerDto;
import com.mori.segment.SegmentDtos.SegmentDto;
import com.mori.segment.SegmentDtos.SegmentRequest;
import com.mori.segment.SegmentQueryBuilder.Query;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Saved customer segments. A segment is a set of rules evaluated live, so its members always reflect the
 * customers' latest orders. Segments are switched off rather than deleted because campaigns refer to them.
 */
@Service
public class SegmentService {

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final AuditService audit;
    private final TierService tiers;

    public SegmentService(JdbcTemplate jdbc, ObjectMapper mapper, AuditService audit, TierService tiers) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.audit = audit;
        this.tiers = tiers;
    }

    private record Stored(UUID id, String name, String description, SegmentRules rules, boolean active,
                          java.time.Instant createdAt) {
    }

    @Transactional(readOnly = true)
    public List<SegmentDto> list() {
        return jdbc.query("select id, name, description, rules::text as rules, active, created_at from "
                + "customer_segments order by active desc, lower(name) asc", (rs, i) -> stored(rs)).stream()
                .map(s -> dto(s, count(s.rules()))).toList();
    }

    /** How many customers a set of rules matches right now (used by the editor before saving). */
    @Transactional(readOnly = true)
    public PreviewDto preview(SegmentRules rules) {
        requireValid(rules);
        return new PreviewDto(count(rules));
    }

    @Transactional
    public SegmentDto create(UUID actor, SegmentRequest req) {
        requireValid(req.rules());
        requireNameFree(req.name(), null);
        UUID id = jdbc.queryForObject("insert into customer_segments (name, description, rules, active) "
                + "values (?, ?, ?::jsonb, ?) returning id", UUID.class, req.name().trim(),
                blankToNull(req.description()), json(req.rules()), req.active());
        SegmentDto created = get(id);
        audit.record(actor, "SEGMENT_CREATE", "CustomerSegment", id, null, created);
        return created;
    }

    @Transactional
    public SegmentDto update(UUID actor, UUID id, SegmentRequest req) {
        SegmentDto before = get(id);
        requireValid(req.rules());
        requireNameFree(req.name(), id);
        jdbc.update("update customer_segments set name = ?, description = ?, rules = ?::jsonb, active = ?, "
                + "updated_at = now() where id = ?", req.name().trim(), blankToNull(req.description()),
                json(req.rules()), req.active(), id);
        SegmentDto after = get(id);
        audit.record(actor, "SEGMENT_UPDATE", "CustomerSegment", id, before, after);
        return after;
    }

    /** Members of a segment with their order stats, biggest spenders first. */
    @Transactional(readOnly = true)
    public PageResponse<SegmentCustomerDto> customers(UUID id, int page, int size) {
        SegmentRules rules = load(id).rules();
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Query ids = SegmentQueryBuilder.customerIds(rules);
        List<Object> args = new ArrayList<>(ids.args());
        args.add(safeSize);
        args.add(safePage * safeSize);
        List<TierResolver.Tier> ladder = tiers.activeTiers();
        List<SegmentCustomerDto> rows = jdbc.query("select c.id, c.full_name, c.phone, s.orders, s.spend, "
                + "s.last_order from users c " + SegmentQueryBuilder.ORDER_STATS + " where c.id in (" + ids.sql()
                + ") order by s.spend desc, c.created_at desc limit ? offset ?", (rs, i) -> {
                    java.sql.Timestamp last = rs.getTimestamp("last_order");
                    var spend = rs.getBigDecimal("spend");
                    var tier = TierResolver.resolve(ladder, spend).current();
                    return new SegmentCustomerDto(rs.getObject("id", UUID.class), rs.getString("full_name"),
                            rs.getString("phone"), rs.getLong("orders"), spend,
                            last == null ? null : last.toInstant(), tier == null ? null : tier.name());
                }, args.toArray());
        return new PageResponse<>(rows, safePage, safeSize, count(rules));
    }

    /**
     * The extra SQL a campaign needs to reach only this segment's customers: " and u.id in (...)" plus its
     * parameters. Works whether or not the segment is still active, so a scheduled campaign still sends.
     */
    @Transactional(readOnly = true)
    public Query campaignFilter(UUID segmentId) {
        Query ids = SegmentQueryBuilder.customerIds(load(segmentId).rules());
        return new Query(" and u.id in (" + ids.sql() + ")", ids.args());
    }

    /** True when an active segment with this id exists (used to validate campaigns). */
    @Transactional(readOnly = true)
    public boolean isActive(UUID segmentId) {
        Long found = jdbc.queryForObject("select count(*) from customer_segments where id = ? and active = true",
                Long.class, segmentId);
        return found != null && found > 0;
    }

    // ------------------------------------------------------------------ helpers

    private SegmentDto get(UUID id) {
        Stored s = load(id);
        return dto(s, count(s.rules()));
    }

    private Stored load(UUID id) {
        List<Stored> rows = jdbc.query("select id, name, description, rules::text as rules, active, created_at "
                + "from customer_segments where id = ?", (rs, i) -> stored(rs), id);
        if (rows.isEmpty()) {
            throw AppException.notFound("SEGMENT_NOT_FOUND", "Segment not found");
        }
        return rows.get(0);
    }

    private Stored stored(java.sql.ResultSet rs) throws java.sql.SQLException {
        try {
            return new Stored(rs.getObject("id", UUID.class), rs.getString("name"), rs.getString("description"),
                    mapper.readValue(rs.getString("rules"), SegmentRules.class), rs.getBoolean("active"),
                    rs.getTimestamp("created_at").toInstant());
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored segment rules are not readable", e);
        }
    }

    private static SegmentDto dto(Stored s, long customerCount) {
        return new SegmentDto(s.id(), s.name(), s.description(), s.rules(), s.active(), customerCount,
                s.createdAt());
    }

    private long count(SegmentRules rules) {
        Query ids = SegmentQueryBuilder.customerIds(rules);
        Long total = jdbc.queryForObject("select count(*) from (" + ids.sql() + ") matched", Long.class,
                ids.args().toArray());
        return total == null ? 0 : total;
    }

    private void requireValid(SegmentRules rules) {
        String problem = rules.problem();
        if (problem != null) {
            throw AppException.badRequest("INVALID_SEGMENT_RULES", problem);
        }
        if (rules.tierIds() != null && !rules.tierIds().isEmpty()) {
            String placeholders = String.join(",", Collections.nCopies(rules.tierIds().size(), "?"));
            Long found = jdbc.queryForObject("select count(distinct id) from membership_tiers where id in ("
                    + placeholders + ")", Long.class, rules.tierIds().toArray());
            if (found == null || found != rules.tierIds().stream().distinct().count()) {
                throw AppException.badRequest("TIER_NOT_FOUND", "One or more tiers do not exist");
            }
        }
        if (rules.orderedAtOutletId() != null) {
            Long found = jdbc.queryForObject("select count(*) from outlets where id = ?", Long.class,
                    rules.orderedAtOutletId());
            if (found == null || found == 0) {
                throw AppException.badRequest("OUTLET_NOT_FOUND", "The outlet does not exist");
            }
        }
    }

    private void requireNameFree(String name, UUID selfId) {
        UUID self = selfId == null ? new UUID(0, 0) : selfId;
        Long taken = jdbc.queryForObject("select count(*) from customer_segments where lower(name) = lower(?) "
                + "and id <> ?", Long.class, name.trim(), self);
        if (taken != null && taken > 0) {
            throw AppException.conflict("SEGMENT_NAME_TAKEN", "Another segment already has this name");
        }
    }

    private String json(SegmentRules rules) {
        try {
            return mapper.writeValueAsString(rules);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialise segment rules", e);
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
