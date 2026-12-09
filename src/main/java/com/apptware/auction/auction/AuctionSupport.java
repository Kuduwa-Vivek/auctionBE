package com.apptware.auction.auction;

import com.apptware.auction.common.BusinessException;
import com.apptware.auction.common.ErrorCode;
import com.apptware.auction.common.EventJson;
import com.apptware.auction.realtime.AuctionMessage;
import com.apptware.auction.realtime.AuctionRealtimeEvent;
import com.apptware.auction.realtime.DomainEvents;
import com.apptware.auction.security.UserPrincipal;
import com.apptware.auction.user.Role;
import com.apptware.auction.user.User;
import com.apptware.auction.user.UserRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class AuctionSupport {

    private final AuctionRepository auctionRepository;
    private final AuctionEventRepository auctionEventRepository;
    private final UserRepository userRepository;
    private final EventJson eventJson;
    private final DomainEvents domainEvents;

    public AuctionSupport(AuctionRepository auctionRepository,
                          AuctionEventRepository auctionEventRepository,
                          UserRepository userRepository,
                          EventJson eventJson,
                          DomainEvents domainEvents) {
        this.auctionRepository = auctionRepository;
        this.auctionEventRepository = auctionEventRepository;
        this.userRepository = userRepository;
        this.eventJson = eventJson;
        this.domainEvents = domainEvents;
    }

    public void requireAdmin(UserPrincipal principal) {
        if (principal == null || principal.role() != Role.ADMIN) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Only an auction admin can perform this action.");
        }
    }

    public Auction requireAuction(Long id) {
        return auctionRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Auction was not found."));
    }

    public Auction lockAuction(Long id) {
        return auctionRepository.lockById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Auction was not found."));
    }

    public User actor(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED, "Authentication is required."));
    }

    public void record(Auction auction, AuctionPlayer player, String type, User actor, Map<String, Object> data) {
        AuctionEvent event = new AuctionEvent();
        event.setAuction(auction);
        event.setAuctionPlayer(player);
        event.setEventType(type);
        event.setActor(actor);
        event.setEventData(eventJson.write(data));
        auctionEventRepository.save(event);
    }

    public void publish(Long auctionId, String recipientEmail, AuctionMessage message, List<String> channels) {
        domainEvents.publish(new AuctionRealtimeEvent(auctionId, recipientEmail, message, channels));
    }

    public AuctionViews.AuctionResponse toResponse(Auction auction) {
        return new AuctionViews.AuctionResponse(
                auction.getId(),
                auction.getAuctionName(),
                auction.getStatus(),
                auction.getCurrency(),
                auction.getBudgetPerTeam(),
                auction.getBidIncrement(),
                auction.getCountdownSeconds(),
                auction.getStartedAt(),
                auction.getCompletedAt(),
                auction.getCreatedAt());
    }

    public void requireEditable(Auction auction) {
        if (auction.getStatus() != AuctionStatus.DRAFT && auction.getStatus() != AuctionStatus.READY) {
            throw new BusinessException(ErrorCode.AUCTION_NOT_EDITABLE, "Teams and players can only be changed before the auction starts.");
        }
    }
}
