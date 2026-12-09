package com.apptware.auction.auction;

import com.apptware.auction.realtime.AuctionMessage;
import com.apptware.auction.user.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

@Service
public class BiddingDeadlineService {

    private final AuctionPlayerRepository auctionPlayerRepository;
    private final AuctionSupport support;
    private final Clock clock;

    public BiddingDeadlineService(AuctionPlayerRepository auctionPlayerRepository, AuctionSupport support, Clock clock) {
        this.auctionPlayerRepository = auctionPlayerRepository;
        this.support = support;
        this.clock = clock;
    }

    @Transactional
    public int closeExpired() {
        List<Long> ids = auctionPlayerRepository.lockExpiredIds(OffsetDateTime.now(clock));
        int closed = 0;
        for (Long id : ids) {
            if (closeOne(id)) {
                closed++;
            }
        }
        return closed;
    }

    private boolean closeOne(Long id) {
        AuctionPlayer player = auctionPlayerRepository.findById(id).orElse(null);
        if (player == null || !player.isBiddingOpen() || player.getStatus() != PlayerAuctionStatus.LIVE) {
            return false;
        }
        player.setBiddingOpen(false);
        player.setPausedRemainingMs(null);
        Auction auction = player.getAuction();
        User actor = null;
        support.record(auction, player, "BIDDING_CLOSED", actor, Map.of("auctionPlayerId", player.getId()));
        support.publish(auction.getId(), null, new AuctionMessage(
                "BIDDING_CLOSED", auction.getId(), player.getId(), player.getPlayer().getPlayerName(),
                player.getCurrentBid(), null, player.getBasePrice(),
                player.getHighestBidTeam() == null ? null : player.getHighestBidTeam().getTeamName(),
                player.getHighestBidTeam() == null ? null : player.getHighestBidTeam().getId(),
                player.getBiddingDeadlineAt() == null ? null : player.getBiddingDeadlineAt().toString(),
                null, auction.getStatus().name(), player.getStatus().name(), null,
                "Bidding is closed. Waiting for the auctioneer.", null, player.getPlayer().getPhotoUrl()),
                List.of("timer", "player"));
        return true;
    }
}
