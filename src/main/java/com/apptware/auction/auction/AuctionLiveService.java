package com.apptware.auction.auction;

import com.apptware.auction.bid.TeamPlayer;
import com.apptware.auction.bid.TeamPlayerRepository;
import com.apptware.auction.common.BusinessException;
import com.apptware.auction.common.ErrorCode;
import com.apptware.auction.realtime.AuctionMessage;
import com.apptware.auction.security.UserPrincipal;
import com.apptware.auction.team.Team;
import com.apptware.auction.team.TeamPurse;
import com.apptware.auction.team.TeamPurseRepository;
import com.apptware.auction.user.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

@Service
public class AuctionLiveService {

    private final AuctionPlayerRepository auctionPlayerRepository;
    private final TeamPurseRepository teamPurseRepository;
    private final TeamPlayerRepository teamPlayerRepository;
    private final AuctionSupport support;
    private final Clock clock;

    public AuctionLiveService(AuctionPlayerRepository auctionPlayerRepository,
                              TeamPurseRepository teamPurseRepository,
                              TeamPlayerRepository teamPlayerRepository,
                              AuctionSupport support,
                              Clock clock) {
        this.auctionPlayerRepository = auctionPlayerRepository;
        this.teamPurseRepository = teamPurseRepository;
        this.teamPlayerRepository = teamPlayerRepository;
        this.support = support;
        this.clock = clock;
    }

    @Transactional
    public AuctionViews.AuctionResponse start(Long auctionId, UserPrincipal principal) {
        support.requireAdmin(principal);
        Auction auction = support.lockAuction(auctionId);
        if (auction.getStatus() != AuctionStatus.DRAFT && auction.getStatus() != AuctionStatus.READY) {
            throw new BusinessException(ErrorCode.CONFLICT, "Only a draft or ready auction can be started.");
        }
        if (teamPurseRepository.countByAuctionId(auctionId) < 1 || auctionPlayerRepository.countByAuctionId(auctionId) < 1) {
            throw new BusinessException(ErrorCode.AUCTION_NOT_READY, "Add at least one team and one player before starting.");
        }
        auction.setStatus(AuctionStatus.LIVE);
        auction.setStartedAt(OffsetDateTime.now(clock));
        User actor = support.actor(principal.id());
        support.record(auction, null, "AUCTION_STARTED", actor, Map.of());
        support.publish(auctionId, null, message("AUCTION_STARTED", auction, null, "Auction is live."), List.of("state"));
        return support.toResponse(auction);
    }

    @Transactional
    public AuctionViews.AuctionResponse pause(Long auctionId, UserPrincipal principal) {
        support.requireAdmin(principal);
        Auction auction = requireOperating(auctionId, AuctionStatus.LIVE, "Only a live auction can be paused.");
        auction.setStatus(AuctionStatus.PAUSED);
        auctionPlayerRepository.lockLive(auctionId).ifPresent(this::freezePlayer);
        User actor = support.actor(principal.id());
        support.record(auction, null, "AUCTION_PAUSED", actor, Map.of());
        support.publish(auctionId, null, message("AUCTION_PAUSED", auction, null, "Auction paused."), List.of("state", "timer"));
        return support.toResponse(auction);
    }

    @Transactional
    public AuctionViews.AuctionResponse resume(Long auctionId, UserPrincipal principal) {
        support.requireAdmin(principal);
        Auction auction = requireOperating(auctionId, AuctionStatus.PAUSED, "Only a paused auction can be resumed.");
        auction.setStatus(AuctionStatus.LIVE);
        auctionPlayerRepository.lockLive(auctionId).ifPresent(player -> reopen(auction, player));
        User actor = support.actor(principal.id());
        support.record(auction, null, "AUCTION_RESUMED", actor, Map.of());
        support.publish(auctionId, null, message("AUCTION_RESUMED", auction, null, "Auction resumed."), List.of("state", "timer"));
        return support.toResponse(auction);
    }

    @Transactional
    public void nextPlayer(Long auctionId, AuctionCommands.NextPlayerRequest request, UserPrincipal principal) {
        support.requireAdmin(principal);
        Auction auction = requireOperating(auctionId, AuctionStatus.LIVE, "Select the next player only while the auction is live.");
        if (auctionPlayerRepository.lockLive(auctionId).isPresent()) {
            throw new BusinessException(ErrorCode.LIVE_PLAYER_EXISTS, "Sell or mark the current player unsold before calling the next player.");
        }
        AuctionPlayer next = selectNext(auctionId, request);
        OffsetDateTime now = OffsetDateTime.now(clock);
        next.setStatus(PlayerAuctionStatus.LIVE);
        next.setBiddingOpen(true);
        next.setStartedAt(now);
        next.setCurrentBid(null);
        next.setHighestBidTeam(null);
        next.setPausedRemainingMs(null);
        next.setBiddingDeadlineAt(now.plusSeconds(auction.getCountdownSeconds()));
        User actor = support.actor(principal.id());
        support.record(auction, next, "PLAYER_SELECTED", actor, Map.of("playerId", next.getPlayer().getId(), "playerName", next.getPlayer().getPlayerName()));
        support.publish(auctionId, null, message("PLAYER_SELECTED", auction, next, next.getPlayer().getPlayerName() + " is up for auction."), List.of("player", "timer"));
    }

    @Transactional
    public void sell(Long auctionId, UserPrincipal principal) {
        support.requireAdmin(principal);
        Auction auction = support.lockAuction(auctionId);
        requireLiveOrPaused(auction);
        AuctionPlayer player = livePlayer(auctionId);
        if (player.getCurrentBid() == null || player.getHighestBidTeam() == null) {
            throw new BusinessException(ErrorCode.NO_WINNING_BID, "The player cannot be sold because there is no bid.");
        }
        if (teamPlayerRepository.existsByAuctionPlayerId(player.getId())) {
            throw new BusinessException(ErrorCode.PLAYER_ALREADY_CLOSED, "This player has already been allocated.");
        }
        Team winner = player.getHighestBidTeam();
        TeamPurse purse = teamPurseRepository.lockByAuctionAndTeam(auctionId, winner.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.TEAM_NOT_IN_AUCTION, "The winning team is not in this auction."));
        long price = player.getCurrentBid();
        if (purse.getRemainingAmount() < price) {
            throw new BusinessException(ErrorCode.INSUFFICIENT_BUDGET, "The winning team no longer has enough budget.");
        }
        purse.setSpentAmount(purse.getSpentAmount() + price);
        purse.setRemainingAmount(purse.getRemainingAmount() - price);
        savePurchase(auction, player, winner, price);
        closePlayer(player, PlayerAuctionStatus.SOLD);
        User actor = support.actor(principal.id());
        support.record(auction, player, "PLAYER_SOLD", actor, Map.of("teamId", winner.getId(), "price", price));
        support.publish(auctionId, null, message("PLAYER_SOLD", auction, player, player.getPlayer().getPlayerName() + " sold to " + winner.getTeamName() + "."), List.of("player", "teams"));
    }

    @Transactional
    public void unsold(Long auctionId, UserPrincipal principal) {
        support.requireAdmin(principal);
        Auction auction = support.lockAuction(auctionId);
        requireLiveOrPaused(auction);
        AuctionPlayer player = livePlayer(auctionId);
        closePlayer(player, PlayerAuctionStatus.UNSOLD);
        User actor = support.actor(principal.id());
        support.record(auction, player, "PLAYER_UNSOLD", actor, Map.of("playerName", player.getPlayer().getPlayerName()));
        support.publish(auctionId, null, message("PLAYER_UNSOLD", auction, player, player.getPlayer().getPlayerName() + " is unsold."), List.of("player"));
    }

    @Transactional
    public AuctionViews.AuctionResponse complete(Long auctionId, UserPrincipal principal) {
        support.requireAdmin(principal);
        Auction auction = support.lockAuction(auctionId);
        requireLiveOrPaused(auction);
        if (auctionPlayerRepository.lockLive(auctionId).isPresent()) {
            throw new BusinessException(ErrorCode.LIVE_PLAYER_EXISTS, "Close the current player before completing the auction.");
        }
        auction.setStatus(AuctionStatus.COMPLETED);
        auction.setCompletedAt(OffsetDateTime.now(clock));
        User actor = support.actor(principal.id());
        support.record(auction, null, "AUCTION_COMPLETED", actor, Map.of());
        support.publish(auctionId, null, message("AUCTION_COMPLETED", auction, null, "Auction completed."), List.of("state"));
        return support.toResponse(auction);
    }

    private Auction requireOperating(Long auctionId, AuctionStatus expected, String message) {
        Auction auction = support.lockAuction(auctionId);
        if (auction.getStatus() != expected) {
            throw new BusinessException(ErrorCode.CONFLICT, message);
        }
        return auction;
    }

    private void requireLiveOrPaused(Auction auction) {
        if (auction.getStatus() != AuctionStatus.LIVE && auction.getStatus() != AuctionStatus.PAUSED) {
            throw new BusinessException(ErrorCode.AUCTION_NOT_LIVE, "The auction is not open for player decisions.");
        }
    }

    private AuctionPlayer livePlayer(Long auctionId) {
        return auctionPlayerRepository.lockLive(auctionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PLAYER_NOT_LIVE, "No player is currently live."));
    }

    private AuctionPlayer selectNext(Long auctionId, AuctionCommands.NextPlayerRequest request) {
        if (request != null && request.auctionPlayerId() != null) {
            AuctionPlayer chosen = auctionPlayerRepository.lockByIdAndAuction(request.auctionPlayerId(), auctionId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Player is not in this auction."));
            if (chosen.getStatus() != PlayerAuctionStatus.UPCOMING) {
                throw new BusinessException(ErrorCode.CONFLICT, "Only an upcoming player can be called.");
            }
            return chosen;
        }
        AuctionPlayer upcoming = auctionPlayerRepository.findFirstByAuctionIdAndStatusOrderByIdAsc(auctionId, PlayerAuctionStatus.UPCOMING)
                .orElseThrow(() -> new BusinessException(ErrorCode.NO_UPCOMING_PLAYER, "There are no upcoming players left."));
        return auctionPlayerRepository.lockByIdAndAuction(upcoming.getId(), auctionId).orElseThrow();
    }

    private void freezePlayer(AuctionPlayer player) {
        if (!player.isBiddingOpen() || player.getBiddingDeadlineAt() == null) {
            player.setBiddingOpen(false);
            return;
        }
        long remaining = Duration.between(OffsetDateTime.now(clock), player.getBiddingDeadlineAt()).toMillis();
        player.setPausedRemainingMs(Math.max(remaining, 0));
        player.setBiddingOpen(false);
    }

    private void reopen(Auction auction, AuctionPlayer player) {
        if (player.getPausedRemainingMs() == null) {
            return;
        }
        long remaining = player.getPausedRemainingMs();
        player.setPausedRemainingMs(null);
        if (remaining <= 0) {
            player.setBiddingOpen(false);
            support.publish(auction.getId(), null, message("BIDDING_CLOSED", auction, player, "Bidding closed."), List.of("timer"));
            return;
        }
        player.setBiddingOpen(true);
        player.setBiddingDeadlineAt(OffsetDateTime.now(clock).plus(Duration.ofMillis(remaining)));
    }

    private void savePurchase(Auction auction, AuctionPlayer player, Team winner, long price) {
        TeamPlayer purchase = new TeamPlayer();
        purchase.setAuction(auction);
        purchase.setTeam(winner);
        purchase.setPlayer(player.getPlayer());
        purchase.setAuctionPlayer(player);
        purchase.setPurchasePrice(price);
        purchase.setPurchasedAt(OffsetDateTime.now(clock));
        teamPlayerRepository.save(purchase);
    }

    private void closePlayer(AuctionPlayer player, PlayerAuctionStatus status) {
        player.setStatus(status);
        player.setBiddingOpen(false);
        player.setPausedRemainingMs(null);
        player.setClosedAt(OffsetDateTime.now(clock));
    }

    private AuctionMessage message(String event, Auction auction, AuctionPlayer player, String text) {
        return new AuctionMessage(event, auction.getId(), player == null ? null : player.getId(),
                player == null ? null : player.getPlayer().getPlayerName(),
                player == null ? null : player.getCurrentBid(), null,
                player == null ? null : player.getBasePrice(),
                player != null && player.getHighestBidTeam() != null ? player.getHighestBidTeam().getTeamName() : null,
                player != null && player.getHighestBidTeam() != null ? player.getHighestBidTeam().getId() : null,
                player != null && player.getBiddingDeadlineAt() != null ? player.getBiddingDeadlineAt().toString() : null,
                null, auction.getStatus().name(), player == null ? null : player.getStatus().name(),
                null, text, null, player == null ? null : player.getPlayer().getPhotoUrl());
    }
}
