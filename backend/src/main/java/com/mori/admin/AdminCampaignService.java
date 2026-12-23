package com.mori.admin;

import com.mori.admin.AdminDtos.CampaignDto;
import com.mori.admin.AdminDtos.CampaignRequest;
import com.mori.audit.AuditService;
import com.mori.common.AppException;
import com.mori.common.PageResponse;
import com.mori.notification.DeviceToken;
import com.mori.notification.DeviceTokenRepository;
import com.mori.notification.PushSender;
import com.mori.segment.SegmentQueryBuilder.Query;
import com.mori.segment.SegmentService;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Broadcast messages: inbox rows are inserted set-based; pushes go out in chunks. */
@Service
public class AdminCampaignService {

    private static final Logger log = LoggerFactory.getLogger(AdminCampaignService.class);
    private static final int PUSH_CHUNK = 500;
    private static final String MEMBER_FILTER =
            " and exists (select 1 from membership_cards m where m.user_id = u.id and m.status = 'ACTIVE')";

    private final CampaignRepository campaigns;
    private final DeviceTokenRepository devices;
    private final PushSender pushSender;
    private final SegmentService segments;
    private final JdbcTemplate jdbc;
    private final AuditService audit;

    public AdminCampaignService(CampaignRepository campaigns, DeviceTokenRepository devices, PushSender pushSender,
                                SegmentService segments, JdbcTemplate jdbc, AuditService audit) {
        this.campaigns = campaigns;
        this.devices = devices;
        this.pushSender = pushSender;
        this.segments = segments;
        this.jdbc = jdbc;
        this.audit = audit;
    }

    /** No scheduledAt means "send now". */
    @Transactional
    public CampaignDto create(UUID actor, CampaignRequest req) {
        Instant now = Instant.now();
        if (req.scheduledAt() != null && req.scheduledAt().isBefore(now.minus(Duration.ofMinutes(1)))) {
            throw AppException.badRequest("SCHEDULE_IN_PAST", "The scheduled time is in the past");
        }
        if (req.audience() == CampaignAudience.SEGMENT) {
            if (req.segmentId() == null || !segments.isActive(req.segmentId())) {
                throw AppException.badRequest("SEGMENT_REQUIRED", "Choose an active segment for this campaign");
            }
        } else if (req.segmentId() != null) {
            throw AppException.badRequest("SEGMENT_NOT_ALLOWED", "A segment can only be used with the segment audience");
        }
        NotificationCampaign c = new NotificationCampaign();
        c.setTitle(req.title().trim());
        c.setBody(req.body().trim());
        c.setCategory(req.category());
        c.setDeepLink(req.deepLink());
        c.setAudience(req.audience());
        c.setSegmentId(req.segmentId());
        c.setScheduledAt(req.scheduledAt() == null ? now : req.scheduledAt());
        c.setCreatedBy(actor);
        c = campaigns.saveAndFlush(c);
        audit.record(actor, "CAMPAIGN_CREATE", "Campaign", c.getId(), null, audit.snapshot(c));
        if (req.scheduledAt() == null) {
            deliver(c.getId());
        }
        return CampaignDto.from(campaigns.findById(c.getId()).orElseThrow());
    }

    @Transactional(readOnly = true)
    public PageResponse<CampaignDto> list(int page, int size) {
        return PageResponse.of(campaigns.findAllByOrderByCreatedAtDesc(PageRequest.of(Math.max(page, 0),
                Math.min(Math.max(size, 1), 100))), CampaignDto::from);
    }

    @Transactional
    public CampaignDto cancel(UUID actor, UUID id) {
        NotificationCampaign c = campaigns.findByIdForUpdate(id)
                .orElseThrow(() -> AppException.notFound("CAMPAIGN_NOT_FOUND", "Campaign not found"));
        if (c.getStatus() != CampaignStatus.SCHEDULED) {
            throw AppException.conflict("CAMPAIGN_NOT_CANCELLABLE", "Only scheduled campaigns can be cancelled");
        }
        c.setStatus(CampaignStatus.CANCELLED);
        c = campaigns.save(c);
        audit.record(actor, "CAMPAIGN_CANCEL", "Campaign", id, Map.of("status", CampaignStatus.SCHEDULED),
                Map.of("status", CampaignStatus.CANCELLED));
        return CampaignDto.from(c);
    }

    /** Delivers a due campaign exactly once: the row is locked and the whole send commits or rolls back together. */
    @Transactional
    public void deliver(UUID campaignId) {
        NotificationCampaign c = campaigns.findByIdForUpdate(campaignId).orElse(null);
        if (c == null || c.getStatus() != CampaignStatus.SCHEDULED) {
            return;
        }
        Query filter = audienceFilter(c);
        List<Object> args = new ArrayList<>();
        args.add(c.getCategory().name());
        args.add(c.getTitle());
        args.add(c.getBody());
        args.add(c.getDeepLink());
        args.addAll(filter.args());
        int recipients = jdbc.update("insert into notifications (user_id, category, title, body, deep_link) "
                + "select u.id, cast(? as varchar), cast(? as varchar), cast(? as varchar), cast(? as varchar) "
                + "from users u where u.role = 'CUSTOMER' and u.status = 'ACTIVE'" + filter.sql(), args.toArray());
        push(c, filter);
        c.setStatus(CampaignStatus.SENT);
        c.setSentAt(Instant.now());
        c.setRecipientCount(recipients);
        campaigns.save(c);
        audit.record(c.getCreatedBy(), "CAMPAIGN_SENT", "Campaign", campaignId, null,
                Map.of("recipients", recipients));
    }

    /** Extra SQL (and its parameters) that narrows "every active customer" to the campaign's audience. */
    private Query audienceFilter(NotificationCampaign c) {
        return switch (c.getAudience()) {
            case ALL -> new Query("", List.of());
            case MEMBERS -> new Query(MEMBER_FILTER, List.of());
            case SEGMENT -> segments.campaignFilter(c.getSegmentId());
        };
    }

    private void push(NotificationCampaign c, Query filter) {
        List<UUID> tokenIds = jdbc.queryForList("select d.id from device_tokens d join users u on u.id = d.user_id "
                + "where u.role = 'CUSTOMER' and u.status = 'ACTIVE'" + filter.sql(), UUID.class,
                filter.args().toArray());
        for (int i = 0; i < tokenIds.size(); i += PUSH_CHUNK) {
            List<DeviceToken> chunk = devices.findAllById(tokenIds.subList(i, Math.min(i + PUSH_CHUNK, tokenIds.size())));
            try {
                pushSender.send(chunk, c.getTitle(), c.getBody(), c.getDeepLink());
            } catch (RuntimeException e) {
                log.warn("Push chunk failed for campaign {}: {}", c.getId(), e.getMessage());
            }
        }
    }
}
