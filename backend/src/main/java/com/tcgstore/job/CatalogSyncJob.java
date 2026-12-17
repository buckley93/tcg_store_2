package com.tcgstore.job;

import com.tcgstore.service.CatalogSyncService;
import com.tcgstore.service.EmailService;
import com.tcgstore.service.JobStatusService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Daily: spot newly released sets, tell the owner, and keep downloading anything unfinished. */
@Component
public class CatalogSyncJob {
    private static final Logger log = LoggerFactory.getLogger(CatalogSyncJob.class);
    private final CatalogSyncService sync;
    private final JobStatusService status;
    private final EmailService email;

    public CatalogSyncJob(CatalogSyncService sync, JobStatusService status, EmailService email) { this.sync = sync; this.status = status; this.email = email; }

    @Scheduled(cron = "${app.catalog.cron}")
    public void run() {
        try {
            sync.dailySync();
            status.record("catalog-sync", true, sync.progress().message());
        } catch (Exception e) {
            log.error("Catalog sync failed", e);
            status.record("catalog-sync", false, e.getMessage());
            email.sendAlert("Card catalog sync failed", String.valueOf(e.getMessage()));
        }
    }
}
