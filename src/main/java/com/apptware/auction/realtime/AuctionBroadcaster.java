package com.apptware.auction.realtime;

import com.apptware.auction.auction.AuctionQueryService;
import com.apptware.auction.auction.AuctionViews;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Component
public class AuctionBroadcaster {

    private final AuctionQueryService auctionQueryService;
    private final org.springframework.messaging.simp.SimpMessagingTemplate messagingTemplate;

    public AuctionBroadcaster(AuctionQueryService auctionQueryService,
                              org.springframework.messaging.simp.SimpMessagingTemplate messagingTemplate) {
        this.auctionQueryService = auctionQueryService;
        this.messagingTemplate = messagingTemplate;
    }

    @Transactional(readOnly = true)
    public void broadcast(AuctionRealtimeEvent event) {
        try {
            AuctionViews.SnapshotResponse snapshot = auctionQueryService.snapshot(event.auctionId());
            messagingTemplate.convertAndSend("/topic/auction/" + event.auctionId() + "/state", snapshot);
            for (String channel : event.channels()) {
                messagingTemplate.convertAndSend("/topic/auction/" + event.auctionId() + "/" + channel, event.message());
            }
            toUser(event.recipientEmail(), event.message());
        } catch (RuntimeException ex) {
            log.error("Failed to broadcast auction event auction={}", event.auctionId(), ex);
        }
    }

    public void toUser(String email, AuctionMessage message) {
        if (email == null || email.isBlank() || message == null) {
            return;
        }
        messagingTemplate.convertAndSendToUser(email, "/queue/bid-result", message);
    }

    public void snapshotToUser(String username, Long auctionId) {
        messagingTemplate.convertAndSendToUser(username, "/queue/snapshot", auctionQueryService.snapshot(auctionId));
    }
}
