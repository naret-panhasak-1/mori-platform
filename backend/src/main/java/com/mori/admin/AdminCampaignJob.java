package com.mori.admin;

import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Sends scheduled campaigns when they fall due. */
@Component
public class AdminCampaignJob {

    private static final Logger log = LoggerFactory.getLogger(AdminCampaignJob.class);

    private final CampaignRepository campaigns;
    private final AdminCampaignService service;

    public AdminCampaignJob(CampaignRepository campaigns, AdminCampaignService service) {
        this.campaigns = campaigns;
        this.service = service;
    }

    @Scheduled(fixedDelay = 30_000, initialDelay = 30_000)
    public void sendDueCampaigns() {
        for (NotificationCampaign c : campaigns.findByStatusAndScheduledAtLessThanEqual(CampaignStatus.SCHEDULED,
                Instant.now())) {
            try {
                service.deliver(c.getId());
            } catch (RuntimeException e) {
                log.error("Campaign {} could not be delivered", c.getId(), e);
            }
        }
    }
}
