package com.apptware.auction.auction;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.scheduling", name = "enabled", havingValue = "true", matchIfMissing = true)
public class BiddingDeadlineScheduler {

    private final BiddingDeadlineService biddingDeadlineService;

    public BiddingDeadlineScheduler(BiddingDeadlineService biddingDeadlineService) {
        this.biddingDeadlineService = biddingDeadlineService;
    }

    @Scheduled(fixedDelayString = "${app.scheduling.fixed-delay-ms:1000}")
    public void closeExpiredBidding() {
        biddingDeadlineService.closeExpired();
    }
}
