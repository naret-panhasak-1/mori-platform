package com.mori.admin;

import com.mori.admin.AdminTierDtos.AdminTierDto;
import com.mori.admin.AdminTierDtos.TierRequest;
import com.mori.audit.AuditService;
import com.mori.common.AppException;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Membership tier ladder. A tier is switched off rather than deleted. */
@Service
public class AdminTierService {

    private static final String SELECT = "select id, name, min_spend, bonus_points_percent, benefits, active "
            + "from membership_tiers";

    private final JdbcTemplate jdbc;
    private final AuditService audit;

    public AdminTierService(JdbcTemplate jdbc, AuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<AdminTierDto> list() {
        return jdbc.query(SELECT + " order by min_spend asc", (rs, i) -> new AdminTierDto(
                rs.getObject("id", UUID.class), rs.getString("name"), rs.getBigDecimal("min_spend"),
                rs.getInt("bonus_points_percent"), rs.getString("benefits"), rs.getBoolean("active")));
    }

    @Transactional
    public AdminTierDto create(UUID actor, TierRequest req) {
        requireUnique(req, null);
        UUID id = jdbc.queryForObject("insert into membership_tiers (name, min_spend, bonus_points_percent, "
                + "benefits, active) values (?, ?, ?, ?, ?) returning id", UUID.class, req.name().trim(),
                req.minSpend(), req.bonusPointsPercent(), blankToNull(req.benefits()), req.active());
        AdminTierDto created = get(id);
        audit.record(actor, "TIER_CREATE", "MembershipTier", id, null, created);
        return created;
    }

    @Transactional
    public AdminTierDto update(UUID actor, UUID id, TierRequest req) {
        AdminTierDto before = get(id);
        requireUnique(req, id);
        jdbc.update("update membership_tiers set name = ?, min_spend = ?, bonus_points_percent = ?, benefits = ?, "
                + "active = ? where id = ?", req.name().trim(), req.minSpend(), req.bonusPointsPercent(),
                blankToNull(req.benefits()), req.active(), id);
        AdminTierDto after = get(id);
        audit.record(actor, "TIER_UPDATE", "MembershipTier", id, before, after);
        return after;
    }

    private AdminTierDto get(UUID id) {
        return list().stream().filter(t -> t.id().equals(id)).findFirst()
                .orElseThrow(() -> AppException.notFound("TIER_NOT_FOUND", "Tier not found"));
    }

    /** Names are unique, and no two active tiers may start at the same spend (the tier would be ambiguous). */
    private void requireUnique(TierRequest req, UUID selfId) {
        UUID self = selfId == null ? new UUID(0, 0) : selfId;
        Long sameName = jdbc.queryForObject("select count(*) from membership_tiers where lower(name) = lower(?) "
                + "and id <> ?", Long.class, req.name().trim(), self);
        if (sameName != null && sameName > 0) {
            throw AppException.conflict("TIER_NAME_TAKEN", "Another tier already has this name");
        }
        if (req.active()) {
            Long sameSpend = jdbc.queryForObject("select count(*) from membership_tiers where active = true "
                    + "and min_spend = ? and id <> ?", Long.class, req.minSpend(), self);
            if (sameSpend != null && sameSpend > 0) {
                throw AppException.conflict("TIER_SPEND_TAKEN", "Another active tier starts at the same spend");
            }
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
