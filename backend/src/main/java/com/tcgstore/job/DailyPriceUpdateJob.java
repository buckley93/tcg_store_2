package com.tcgstore.job;

import com.tcgstore.service.EmailService;
import com.tcgstore.service.JobStatusService;
import com.tcgstore.service.PriceUpdateService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Runs the price check once a day (cron in application.yml: app.pricing.cron) and alerts the owner if it fails. */
@Component
public class DailyPriceUpdateJob {
    private static final Logger log = LoggerFactory.getLogger(DailyPriceUpdateJob.class);
    private final PriceUpdateService service;
    private final JobStatusService status;
    private final EmailService email;

    public DailyPriceUpdateJob(PriceUpdateService service, JobStatusService status, EmailService email) {
        this.service = service; this.status = status; this.email = email;
    }

    @Scheduled(cron = "${app.pricing.cron}")
    public void run() {
        try {
            PriceUpdateService.Result r = service.refreshAll();
            boolean ok = r.cards() == 0 || r.updated() > 0;   // cards exist but nothing priced = provider/key problem
            String msg = r.updated() + " prices updated, " + r.missing() + " without data, " + r.cards() + " cards checked";
            PriceUpdateService.Result slabs = service.refreshGraded();
            if (slabs.cards() > 0) {
                String slabMsg = slabs.updated() + " slab prices updated, " + slabs.missing() + " without data";
                status.record("slab-price-update", slabs.updated() > 0, slabMsg);
                msg += "; " + slabMsg;
                if (slabs.updated() == 0) email.sendAlert("Slab price update priced nothing", slabMsg + "\n\nCheck PRICECHARTING_API_KEY and that your PriceCharting subscription is active.");
            }
            status.record("price-update", ok, msg);
            if (!ok) {
                log.error("Daily price update priced nothing: {}", msg);
                email.sendAlert("Daily price update priced nothing", msg + "\n\nCheck PRICE_TRACKER_API_KEY, your plan's daily credits, and the provider's status.");
            }
        } catch (Exception e) {
            log.error("Daily price update failed", e);
            status.record("price-update", false, e.getMessage());
            email.sendAlert("Daily price update failed", String.valueOf(e.getMessage()));
        }
    }
}
