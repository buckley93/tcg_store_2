package com.tcgstore.job;

import com.tcgstore.service.JobStatusService;
import com.tcgstore.service.OrderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Releases stock held by checkouts that were never paid. */
@Component
public class UnpaidOrderCleanupJob {
    private static final Logger log = LoggerFactory.getLogger(UnpaidOrderCleanupJob.class);
    private final OrderService orders;
    private final JobStatusService status;
    public UnpaidOrderCleanupJob(OrderService orders, JobStatusService status) { this.orders = orders; this.status = status; }

    @Scheduled(fixedDelay = 600_000, initialDelay = 120_000)
    public void run() {
        try { orders.expireUnpaid(); status.record("unpaid-order-cleanup", true, "ok"); }
        catch (Exception e) { log.error("Unpaid order cleanup failed", e); status.record("unpaid-order-cleanup", false, e.getMessage()); }
    }
}
