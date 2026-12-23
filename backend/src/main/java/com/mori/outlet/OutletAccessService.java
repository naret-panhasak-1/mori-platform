package com.mori.outlet;

import com.mori.security.AuthUser;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Decides whether a back-office user may operate (view/advance orders for) an outlet. */
@Service
public class OutletAccessService {

    private final JdbcTemplate jdbc;

    public OutletAccessService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record OutletRef(UUID id, String name) {
    }

    /** Active outlets this user may operate: all for admins, only assigned ones for outlet staff. */
    public List<OutletRef> operableOutlets(AuthUser user) {
        String sql = switch (user.role()) {
            case "SUPER_ADMIN", "ADMIN" -> "select id, name from outlets where status = 'ACTIVE' order by name";
            case "OUTLET_MANAGER", "OUTLET_STAFF" -> "select o.id, o.name from outlets o join staff_outlets s "
                    + "on s.outlet_id = o.id where s.user_id = ? and o.status = 'ACTIVE' order by o.name";
            default -> null;
        };
        if (sql == null) {
            return List.of();
        }
        boolean scoped = sql.contains("?");
        return scoped
                ? jdbc.query(sql, (rs, i) -> new OutletRef(rs.getObject("id", UUID.class), rs.getString("name")),
                        user.id())
                : jdbc.query(sql, (rs, i) -> new OutletRef(rs.getObject("id", UUID.class), rs.getString("name")));
    }

    public boolean canOperate(AuthUser user, UUID outletId) {
        return switch (user.role()) {
            case "SUPER_ADMIN", "ADMIN" -> true;
            case "OUTLET_MANAGER", "OUTLET_STAFF" -> {
                Integer count = jdbc.queryForObject(
                        "select count(*) from staff_outlets where user_id = ? and outlet_id = ?",
                        Integer.class, user.id(), outletId);
                yield count != null && count > 0;
            }
            default -> false;
        };
    }
}
