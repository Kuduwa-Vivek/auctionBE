package com.apptware.auction.realtime;

import java.util.List;

public record AuctionRealtimeEvent(
        Long auctionId,
        String recipientEmail,
        AuctionMessage message,
        List<String> channels
) {
}
