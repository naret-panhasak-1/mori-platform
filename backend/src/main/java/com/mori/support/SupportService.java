package com.mori.support;

import com.mori.common.AppException;
import com.mori.common.RateLimiter;
import com.mori.support.SupportDtos.ContactDto;
import com.mori.support.SupportDtos.CreateTicketRequest;
import com.mori.support.SupportDtos.FaqDto;
import com.mori.support.SupportDtos.MessageDto;
import com.mori.support.SupportDtos.TicketDetailDto;
import com.mori.support.SupportDtos.TicketSummaryDto;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Customer side of support: help content, tickets and their conversation. */
@Service
public class SupportService {

    static final int MAX_OPEN_TICKETS = 10;

    private final JdbcTemplate jdbc;
    private final RateLimiter rateLimiter;

    public SupportService(JdbcTemplate jdbc, RateLimiter rateLimiter) {
        this.jdbc = jdbc;
        this.rateLimiter = rateLimiter;
    }

    @Transactional(readOnly = true)
    public List<FaqDto> faq() {
        return jdbc.query("select id, question, answer from faq_items where active = true "
                + "order by sort_order asc, question asc", (rs, i) -> new FaqDto(rs.getObject("id", UUID.class),
                rs.getString("question"), rs.getString("answer")));
    }

    @Transactional(readOnly = true)
    public ContactDto contact() {
        List<ContactDto> rows = jdbc.query("select value->>'phone' as phone, value->>'email' as email, "
                + "value->>'hours' as hours from app_config where key = 'support.contact'",
                (rs, i) -> new ContactDto(nullToEmpty(rs.getString("phone")), nullToEmpty(rs.getString("email")),
                        nullToEmpty(rs.getString("hours"))));
        return rows.isEmpty() ? new ContactDto("", "", "") : rows.get(0);
    }

    @Transactional(readOnly = true)
    public List<TicketSummaryDto> list(UUID userId) {
        return jdbc.query("select t.id, t.ticket_number, t.category, t.subject, t.status, o.order_number, "
                + "t.created_at, t.updated_at from support_tickets t left join orders o on o.id = t.order_id "
                + "where t.user_id = ? order by t.updated_at desc limit 100", (rs, i) -> new TicketSummaryDto(
                        rs.getObject("id", UUID.class), rs.getString("ticket_number"),
                        SupportCategory.valueOf(rs.getString("category")), rs.getString("subject"),
                        SupportStatus.valueOf(rs.getString("status")), rs.getString("order_number"),
                        rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("updated_at").toInstant()),
                userId);
    }

    @Transactional(readOnly = true)
    public TicketDetailDto get(UUID userId, UUID ticketId) {
        return detail(ticketId, userId);
    }

    @Transactional
    public TicketDetailDto create(UUID userId, CreateTicketRequest req) {
        rateLimiter.hit("support-ticket:" + userId, 5, Duration.ofHours(1), "SUPPORT_RATE_LIMITED");
        Long open = jdbc.queryForObject("select count(*) from support_tickets where user_id = ? "
                + "and status in ('OPEN', 'IN_PROGRESS')", Long.class, userId);
        if (open != null && open >= MAX_OPEN_TICKETS) {
            throw AppException.conflict("SUPPORT_TOO_MANY_OPEN",
                    "You have " + MAX_OPEN_TICKETS + " open requests. Please wait for a reply before sending more.");
        }
        if (req.orderId() != null) {
            Long owned = jdbc.queryForObject("select count(*) from orders where id = ? and user_id = ?",
                    Long.class, req.orderId(), userId);
            if (owned == null || owned == 0) {
                throw AppException.badRequest("ORDER_NOT_FOUND", "That order was not found on your account");
            }
        }
        Long sequence = jdbc.queryForObject("select nextval('support_ticket_seq')", Long.class);
        UUID ticketId = jdbc.queryForObject("insert into support_tickets (ticket_number, user_id, order_id, "
                + "category, subject) values (?, ?, ?, ?, ?) returning id", UUID.class, "T" + sequence, userId,
                req.orderId(), req.category().name(), req.subject().trim());
        addMessage(ticketId, userId, "CUSTOMER", req.message().trim());
        return detail(ticketId, userId);
    }

    @Transactional
    public TicketDetailDto reply(UUID userId, UUID ticketId, String body) {
        rateLimiter.hit("support-reply:" + userId, 30, Duration.ofHours(1), "SUPPORT_RATE_LIMITED");
        SupportStatus status = lockedStatus(ticketId, userId);
        if (status == SupportStatus.CLOSED) {
            throw AppException.conflict("TICKET_CLOSED", "This request is closed. Please open a new one.");
        }
        addMessage(ticketId, userId, "CUSTOMER", body.trim());
        // A customer reply reopens a ticket that staff had marked resolved.
        jdbc.update("update support_tickets set status = case when status = 'RESOLVED' then 'OPEN' else status end, "
                + "updated_at = now() where id = ?", ticketId);
        return detail(ticketId, userId);
    }

    @Transactional
    public TicketDetailDto close(UUID userId, UUID ticketId) {
        lockedStatus(ticketId, userId);
        jdbc.update("update support_tickets set status = 'CLOSED', updated_at = now() where id = ?", ticketId);
        return detail(ticketId, userId);
    }

    // ------------------------------------------------------------------ helpers

    private SupportStatus lockedStatus(UUID ticketId, UUID userId) {
        List<String> rows = jdbc.query("select status from support_tickets where id = ? and user_id = ? for update",
                (rs, i) -> rs.getString(1), ticketId, userId);
        if (rows.isEmpty()) {
            throw AppException.notFound("TICKET_NOT_FOUND", "Request not found");
        }
        return SupportStatus.valueOf(rows.get(0));
    }

    private void addMessage(UUID ticketId, UUID authorId, String authorType, String body) {
        jdbc.update("insert into support_messages (ticket_id, author_id, author_type, body) values (?, ?, ?, ?)",
                ticketId, authorId, authorType, body);
    }

    private TicketDetailDto detail(UUID ticketId, UUID userId) {
        List<TicketDetailDto> rows = jdbc.query("select t.id, t.ticket_number, t.category, t.subject, t.status, "
                + "t.order_id, o.order_number, t.created_at, t.updated_at from support_tickets t "
                + "left join orders o on o.id = t.order_id where t.id = ? and t.user_id = ?",
                (rs, i) -> new TicketDetailDto(rs.getObject("id", UUID.class), rs.getString("ticket_number"),
                        SupportCategory.valueOf(rs.getString("category")), rs.getString("subject"),
                        SupportStatus.valueOf(rs.getString("status")), rs.getObject("order_id", UUID.class),
                        rs.getString("order_number"), rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("updated_at").toInstant(), messages(rs.getObject("id", UUID.class))),
                ticketId, userId);
        if (rows.isEmpty()) {
            throw AppException.notFound("TICKET_NOT_FOUND", "Request not found");
        }
        return rows.get(0);
    }

    /** Conversation of a ticket, oldest first. Shared with the back-office view. */
    List<MessageDto> messages(UUID ticketId) {
        return jdbc.query("select id, author_type, body, created_at from support_messages where ticket_id = ? "
                + "order by created_at asc, id asc", (rs, i) -> new MessageDto(rs.getObject("id", UUID.class),
                rs.getString("author_type"), rs.getString("body"), rs.getTimestamp("created_at").toInstant()),
                ticketId);
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
