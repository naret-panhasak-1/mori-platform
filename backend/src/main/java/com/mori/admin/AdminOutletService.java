package com.mori.admin;

import com.mori.admin.AdminDtos.AdminOutletDto;
import com.mori.admin.AdminDtos.OutletRequest;
import com.mori.admin.AdminDtos.StaffDto;
import com.mori.admin.AdminDtos.TableAdminDto;
import com.mori.audit.AuditService;
import com.mori.common.AppException;
import com.mori.outlet.Outlet;
import com.mori.outlet.OutletRepository;
import com.mori.outlet.OutletTable;
import com.mori.outlet.OutletTableRepository;
import com.mori.user.User;
import com.mori.user.UserRepository;
import com.mori.user.UserRole;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminOutletService {

    private static final SecureRandom RNG = new SecureRandom();

    private final OutletRepository outlets;
    private final OutletTableRepository tables;
    private final UserRepository users;
    private final JdbcTemplate jdbc;
    private final AuditService audit;

    public AdminOutletService(OutletRepository outlets, OutletTableRepository tables, UserRepository users,
                              JdbcTemplate jdbc, AuditService audit) {
        this.outlets = outlets;
        this.tables = tables;
        this.users = users;
        this.jdbc = jdbc;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<AdminOutletDto> list() {
        return outlets.findAll(Sort.by("name")).stream().map(AdminOutletService::outletDto).toList();
    }

    @Transactional(readOnly = true)
    public AdminOutletDto get(UUID id) {
        return outletDto(load(id));
    }

    @Transactional
    public AdminOutletDto create(UUID actor, OutletRequest req) {
        Outlet o = new Outlet();
        apply(o, req);
        o = outlets.save(o);
        audit.record(actor, "OUTLET_CREATE", "Outlet", o.getId(), null, audit.snapshot(o));
        return outletDto(o);
    }

    @Transactional
    public AdminOutletDto update(UUID actor, UUID id, OutletRequest req) {
        Outlet o = load(id);
        Map<String, Object> before = audit.snapshot(o);
        apply(o, req);
        o = outlets.save(o);
        audit.record(actor, "OUTLET_UPDATE", "Outlet", id, before, audit.snapshot(o));
        return outletDto(o);
    }

    // ---------- tables (Self Order QR) ----------
    @Transactional(readOnly = true)
    public List<TableAdminDto> tables(UUID outletId) {
        load(outletId);
        return tables.findByOutletIdOrderByLabelAsc(outletId).stream().map(AdminOutletService::tableDto).toList();
    }

    @Transactional
    public TableAdminDto createTable(UUID actor, UUID outletId, String label) {
        load(outletId);
        String trimmed = label.trim();
        if (tables.existsByOutletIdAndLabel(outletId, trimmed)) {
            throw AppException.conflict("TABLE_LABEL_EXISTS", "This outlet already has a table with that label");
        }
        byte[] bytes = new byte[24];
        RNG.nextBytes(bytes);
        OutletTable t = new OutletTable();
        t.setOutletId(outletId);
        t.setLabel(trimmed);
        t.setQrToken(Base64.getUrlEncoder().withoutPadding().encodeToString(bytes));
        t = tables.save(t);
        audit.record(actor, "TABLE_CREATE", "OutletTable", t.getId(), null, audit.snapshot(t));
        return tableDto(t);
    }

    @Transactional
    public TableAdminDto setTableActive(UUID actor, UUID tableId, boolean active) {
        OutletTable t = tables.findById(tableId)
                .orElseThrow(() -> AppException.notFound("TABLE_NOT_FOUND", "Table not found"));
        Map<String, Object> before = audit.snapshot(t);
        t.setActive(active);
        t = tables.save(t);
        audit.record(actor, "TABLE_UPDATE", "OutletTable", tableId, before, audit.snapshot(t));
        return tableDto(t);
    }

    // ---------- staff assignment ----------
    @Transactional(readOnly = true)
    public List<StaffDto> staff(UUID outletId) {
        load(outletId);
        return jdbc.query("select u.id, u.full_name, u.email, u.role from staff_outlets s "
                + "join users u on u.id = s.user_id where s.outlet_id = ? order by u.full_name",
                (rs, i) -> new StaffDto(rs.getObject("id", UUID.class), rs.getString("full_name"),
                        rs.getString("email"), rs.getString("role")), outletId);
    }

    @Transactional
    public void assignStaff(UUID actor, UUID outletId, UUID userId) {
        load(outletId);
        User user = users.findById(userId)
                .orElseThrow(() -> AppException.notFound("USER_NOT_FOUND", "User not found"));
        if (user.getRole() != UserRole.OUTLET_MANAGER && user.getRole() != UserRole.OUTLET_STAFF) {
            throw AppException.badRequest("NOT_OUTLET_STAFF", "Only outlet managers and outlet staff can be assigned");
        }
        jdbc.update("insert into staff_outlets (user_id, outlet_id) values (?, ?) on conflict do nothing",
                userId, outletId);
        audit.record(actor, "STAFF_ASSIGN", "Outlet", outletId, null, Map.of("userId", userId));
    }

    @Transactional
    public void unassignStaff(UUID actor, UUID outletId, UUID userId) {
        load(outletId);
        int removed = jdbc.update("delete from staff_outlets where user_id = ? and outlet_id = ?", userId, outletId);
        if (removed > 0) {
            audit.record(actor, "STAFF_UNASSIGN", "Outlet", outletId, Map.of("userId", userId), null);
        }
    }

    private Outlet load(UUID id) {
        return outlets.findById(id).orElseThrow(() -> AppException.notFound("OUTLET_NOT_FOUND", "Outlet not found"));
    }

    private static void apply(Outlet o, OutletRequest req) {
        o.setName(req.name().trim());
        o.setAddress(req.address().trim());
        o.setCity(req.city());
        o.setDistrict(req.district());
        o.setLatitude(req.latitude());
        o.setLongitude(req.longitude());
        o.setPhone(req.phone());
        o.setOpeningHours(req.openingHours() == null ? new HashMap<>() : new HashMap<>(req.openingHours()));
        o.setStatus(req.status());
        o.setPickupEnabled(req.pickupEnabled());
        o.setSelfOrderEnabled(req.selfOrderEnabled());
        o.setPrepMinutes(req.prepMinutes());
    }

    private static AdminOutletDto outletDto(Outlet o) {
        return new AdminOutletDto(o.getId(), o.getName(), o.getAddress(), o.getCity(), o.getDistrict(),
                o.getLatitude(), o.getLongitude(), o.getPhone(), o.getOpeningHours(), o.getStatus(),
                o.isPickupEnabled(), o.isSelfOrderEnabled(), o.getPrepMinutes());
    }

    private static TableAdminDto tableDto(OutletTable t) {
        return new TableAdminDto(t.getId(), t.getOutletId(), t.getLabel(), t.getQrToken(), t.isActive());
    }
}
