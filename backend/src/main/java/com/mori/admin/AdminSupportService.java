package com.mori.admin;

import com.mori.admin.AdminSupportDtos.AdminFaqDto;
import com.mori.admin.AdminSupportDtos.AdminTicketDetail;
import com.mori.admin.AdminSupportDtos.AdminTicketRow;
import com.mori.admin.AdminSupportDtos.ContactRequest;
import com.mori.admin.AdminSupportDtos.FaqRequest;
import com.mori.audit.AuditService;
import com.mori.common.AppException;
import com.mori.common.PageResponse;
import com.mori.notification.NotificationCategory;
import com.mori.notification.NotificationService;
import com.mori.support.SupportCategory;
import com.mori.support.SupportDtos.ContactDto;
import com.mori.support.SupportDtos.MessageDto;
import com.mori.support.SupportStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Back-office side of support: the ticket queue, replies, status changes, FAQ and contact details. */
@Service
public class AdminSupportService {

    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final NotificationService notifications;

    public AdminSupportService(JdbcTemplate jdbc, AuditService audit, NotificationService notifications) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.notifications = notifications;
    }

    // ------------------------------------------------------------------ tickets

    @Transactional(readOnly = true)
    public PageResponse<AdminTicketRow> search(SupportStatus status, SupportCategory category, String q, int page,
                                               int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        StringBuilder where = new StringBuilder(" where 1 = 1");
        List<Object> args = new ArrayList<>();
        if (status != null) {
            where.append(" and t.status = ?");
            args.add(status.name());
        }
        if (category != null) {
            where.append(" and t.category = ?");
            args.add(category.name());
        }
        if (q != null && !q.isBlank()) {
            where.append(" and (lower(t.ticket_number) like ? or lower(t.subject) like ? "
                    + "or lower(coalesce(u.full_name, '')) like ? or lower(coalesce(u.phone, '')) like ?)");
            String like = "%" + q.trim().toLowerCase() + "%";
            for (int i = 0; i < 4; i++) {
                args.add(like);
            }
        }
        String from = " from support_tickets t join users u on u.id = t.user_id";
        Long total = jdbc.queryForObject("select count(*)" + from + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(safeSize);
        pageArgs.add(safePage * safeSize);
        List<AdminTicketRow> rows = jdbc.query("select t.id, t.ticket_number, t.category, t.subject, t.status, "
                + "u.full_name, u.phone, t.created_at, t.updated_at" + from + where
                // Open work first, then the most recently active.
                + " order by case t.status when 'OPEN' then 0 when 'IN_PROGRESS' then 1 when 'RESOLVED' then 2 "
                + "else 3 end, t.updated_at desc limit ? offset ?", (rs, i) -> new AdminTicketRow(
                        rs.getObject("id", UUID.class), rs.getString("ticket_number"),
                        SupportCategory.valueOf(rs.getString("category")), rs.getString("subject"),
                        SupportStatus.valueOf(rs.getString("status")), rs.getString("full_name"),
                        rs.getString("phone"), rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("updated_at").toInstant()), pageArgs.toArray());
        return new PageResponse<>(rows, safePage, safeSize, total == null ? 0 : total);
    }

    @Transactional(readOnly = true)
    public AdminTicketDetail detail(UUID ticketId) {
        List<AdminTicketDetail> rows = jdbc.query("select t.id, t.ticket_number, t.category, t.subject, t.status, "
                + "t.user_id, u.full_name, u.phone, t.order_id, o.order_number, t.created_at, t.updated_at "
                + "from support_tickets t join users u on u.id = t.user_id "
                + "left join orders o on o.id = t.order_id where t.id = ?", (rs, i) -> new AdminTicketDetail(
                        rs.getObject("id", UUID.class), rs.getString("ticket_number"),
                        SupportCategory.valueOf(rs.getString("category")), rs.getString("subject"),
                        SupportStatus.valueOf(rs.getString("status")), rs.getObject("user_id", UUID.class),
                        rs.getString("full_name"), rs.getString("phone"), rs.getObject("order_id", UUID.class),
                        rs.getString("order_number"), rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("updated_at").toInstant(), messages(rs.getObject("id", UUID.class))),
                ticketId);
        if (rows.isEmpty()) {
            throw AppException.notFound("TICKET_NOT_FOUND", "Request not found");
        }
        return rows.get(0);
    }

    /** Staff answer. Moves a new ticket to IN_PROGRESS and tells the customer in their inbox. */
    @Transactional
    public AdminTicketDetail reply(UUID actor, UUID ticketId, String body) {
        Map<String, Object> ticket = lockTicket(ticketId);
        SupportStatus before = SupportStatus.valueOf((String) ticket.get("status"));
        if (before == SupportStatus.CLOSED) {
            throw AppException.conflict("TICKET_CLOSED", "This request is closed");
        }
        jdbc.update("insert into support_messages (ticket_id, author_id, author_type, body) "
                + "values (?, ?, 'STAFF', ?)", ticketId, actor, body.trim());
        jdbc.update("update support_tickets set status = case when status = 'OPEN' then 'IN_PROGRESS' else status end, "
                + "updated_at = now() where id = ?", ticketId);
        audit.record(actor, "SUPPORT_REPLY", "SupportTicket", ticketId, null,
                Map.of("ticketNumber", ticket.get("ticket_number")));
        notifications.create((UUID) ticket.get("user_id"), NotificationCategory.SYSTEM,
                "Reply to your request " + ticket.get("ticket_number"), preview(body),
                "mori://support/" + ticketId);
        return detail(ticketId);
    }

    @Transactional
    public AdminTicketDetail setStatus(UUID actor, UUID ticketId, SupportStatus status) {
        Map<String, Object> ticket = lockTicket(ticketId);
        SupportStatus before = SupportStatus.valueOf((String) ticket.get("status"));
        if (before == status) {
            return detail(ticketId);
        }
        jdbc.update("update support_tickets set status = ?, updated_at = now() where id = ?", status.name(), ticketId);
        audit.record(actor, "SUPPORT_STATUS", "SupportTicket", ticketId, Map.of("status", before),
                Map.of("status", status));
        if (status == SupportStatus.RESOLVED) {
            notifications.create((UUID) ticket.get("user_id"), NotificationCategory.SYSTEM,
                    "Request " + ticket.get("ticket_number") + " resolved",
                    "We marked your request as resolved. Reply in the app if you still need help.",
                    "mori://support/" + ticketId);
        }
        return detail(ticketId);
    }

    // ------------------------------------------------------------------ FAQ

    @Transactional(readOnly = true)
    public List<AdminFaqDto> faq() {
        return jdbc.query("select id, question, answer, sort_order, active from faq_items "
                + "order by sort_order asc, question asc", (rs, i) -> faqDto(rs));
    }

    @Transactional
    public AdminFaqDto createFaq(UUID actor, FaqRequest req) {
        UUID id = jdbc.queryForObject("insert into faq_items (question, answer, sort_order, active) "
                + "values (?, ?, ?, ?) returning id", UUID.class, req.question().trim(), req.answer().trim(),
                req.sortOrder(), req.active());
        AdminFaqDto created = getFaq(id);
        audit.record(actor, "FAQ_CREATE", "FaqItem", id, null, created);
        return created;
    }

    @Transactional
    public AdminFaqDto updateFaq(UUID actor, UUID id, FaqRequest req) {
        AdminFaqDto before = getFaq(id);
        jdbc.update("update faq_items set question = ?, answer = ?, sort_order = ?, active = ? where id = ?",
                req.question().trim(), req.answer().trim(), req.sortOrder(), req.active(), id);
        AdminFaqDto after = getFaq(id);
        audit.record(actor, "FAQ_UPDATE", "FaqItem", id, before, after);
        return after;
    }

    @Transactional
    public void deleteFaq(UUID actor, UUID id) {
        AdminFaqDto before = getFaq(id);
        jdbc.update("delete from faq_items where id = ?", id);
        audit.record(actor, "FAQ_DELETE", "FaqItem", id, before, null);
    }

    // ------------------------------------------------------------------ contact details

    @Transactional(readOnly = true)
    public ContactDto contact() {
        List<ContactDto> rows = jdbc.query("select value->>'phone' as phone, value->>'email' as email, "
                + "value->>'hours' as hours from app_config where key = 'support.contact'",
                (rs, i) -> new ContactDto(empty(rs.getString("phone")), empty(rs.getString("email")),
                        empty(rs.getString("hours"))));
        return rows.isEmpty() ? new ContactDto("", "", "") : rows.get(0);
    }

    @Transactional
    public ContactDto updateContact(UUID actor, ContactRequest req) {
        ContactDto before = contact();
        ContactDto after = new ContactDto(empty(req.phone()).trim(), empty(req.email()).trim(),
                empty(req.hours()).trim());
        jdbc.update("insert into app_config (key, value) values ('support.contact', jsonb_build_object("
                + "'phone', ?::text, 'email', ?::text, 'hours', ?::text)) on conflict (key) do update "
                + "set value = excluded.value, updated_at = now()", after.phone(), after.email(), after.hours());
        audit.record(actor, "SUPPORT_CONTACT_UPDATE", "AppConfig", "support.contact", before, after);
        return after;
    }

    // ------------------------------------------------------------------ helpers

    private Map<String, Object> lockTicket(UUID ticketId) {
        List<Map<String, Object>> rows = jdbc.queryForList("select user_id, ticket_number, status "
                + "from support_tickets where id = ? for update", ticketId);
        if (rows.isEmpty()) {
            throw AppException.notFound("TICKET_NOT_FOUND", "Request not found");
        }
        return rows.get(0);
    }

    private List<MessageDto> messages(UUID ticketId) {
        return jdbc.query("select id, author_type, body, created_at from support_messages where ticket_id = ? "
                + "order by created_at asc, id asc", (rs, i) -> new MessageDto(rs.getObject("id", UUID.class),
                rs.getString("author_type"), rs.getString("body"), rs.getTimestamp("created_at").toInstant()),
                ticketId);
    }

    private AdminFaqDto getFaq(UUID id) {
        List<AdminFaqDto> rows = jdbc.query("select id, question, answer, sort_order, active from faq_items "
                + "where id = ?", (rs, i) -> faqDto(rs), id);
        if (rows.isEmpty()) {
            throw AppException.notFound("FAQ_NOT_FOUND", "FAQ entry not found");
        }
        return rows.get(0);
    }

    private static AdminFaqDto faqDto(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new AdminFaqDto(rs.getObject("id", UUID.class), rs.getString("question"), rs.getString("answer"),
                rs.getInt("sort_order"), rs.getBoolean("active"));
    }

    private static String preview(String body) {
        String text = body.trim();
        return text.length() <= 200 ? text : text.substring(0, 197) + "...";
    }

    private static String empty(String value) {
        return value == null ? "" : value;
    }
}
