package com.tcgstore.job;

import com.tcgstore.service.JobStatusService;
import com.tcgstore.service.OrderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Deletes fulfilled, cancelled and refunded orders older than the retention period (7 years) once a day. */
@Component
public class OrderRetentionJob {
    private static final Logger log = LoggerFactory.getLogger(OrderRetentionJob.class);
    private final OrderService orders;
    private final JobStatusService status;
    public OrderRetentionJob(OrderService orders, JobStatusService status) { this.orders = orders; this.status = status; }

    @Scheduled(cron = "0 30 3 * * *")
    public void run() {
        try {
            int n = orders.purgeExpired();
            status.record("order-retention", true, n + " orders deleted");
            if (n > 0) log.info("Order retention: deleted {} orders past the retention period", n);
        } catch (Exception e) { log.error("Order retention job failed", e); status.record("order-retention", false, e.getMessage()); }
    }
}
