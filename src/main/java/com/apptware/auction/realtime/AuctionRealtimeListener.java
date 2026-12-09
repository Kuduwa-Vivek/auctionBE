package com.apptware.auction.realtime;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class AuctionRealtimeListener {

    private final AuctionBroadcaster auctionBroadcaster;

    public AuctionRealtimeListener(AuctionBroadcaster auctionBroadcaster) {
        this.auctionBroadcaster = auctionBroadcaster;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onAuctionEvent(AuctionRealtimeEvent event) {
        auctionBroadcaster.broadcast(event);
    }
}
