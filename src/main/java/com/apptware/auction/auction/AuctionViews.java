package com.apptware.auction.auction;

import com.apptware.auction.player.CricketRole;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

public final class AuctionViews {

    private AuctionViews() {
    }

    public record AuctionResponse(
            Long id,
            String auctionName,
            AuctionStatus status,
            String currency,
            long budgetPerTeam,
            long bidIncrement,
            int countdownSeconds,
            OffsetDateTime startedAt,
            OffsetDateTime completedAt,
            OffsetDateTime createdAt
    ) {
    }

    public record TeamBudgetResponse(
            Long teamId,
            String teamName,
            String shortName,
            String logoUrl,
            long totalBudget,
            long spentAmount,
            long remainingAmount,
            int purchasedPlayers
    ) {
    }

    public record LivePlayerResponse(
            Long auctionPlayerId,
            Long playerId,
            String playerName,
            int age,
            String country,
            CricketRole role,
            String battingStyle,
            String bowlingStyle,
            String photoUrl,
            long basePrice,
            Long currentBid,
            long nextBid,
            Long highestBidTeamId,
            String highestBidTeam,
            String highestBidTeamShortName,
            PlayerAuctionStatus status,
            boolean biddingOpen,
            OffsetDateTime biddingDeadlineAt,
            long bidSequence
    ) {
    }

    public record BidActivityResponse(
            Long bidId,
            Long auctionPlayerId,
            String playerName,
            Long teamId,
            String teamName,
            String teamShortName,
            long bidAmount,
            long bidSequence,
            OffsetDateTime createdAt
    ) {
    }

    public record CountsResponse(long totalPlayers, long sold, long unsold, long upcoming, long live) {
    }

    public record SnapshotResponse(
            OffsetDateTime serverTime,
            AuctionResponse auction,
            LivePlayerResponse livePlayer,
            List<TeamBudgetResponse> teams,
            List<BidActivityResponse> recentBids,
            CountsResponse counts
    ) {
    }

    public record PurchasedPlayerResponse(
            Long playerId,
            String playerName,
            CricketRole role,
            String country,
            String photoUrl,
            long purchasePrice,
            OffsetDateTime purchasedAt,
            String teamName
    ) {
    }

    public record TeamReportResponse(
            TeamBudgetResponse budget,
            List<PurchasedPlayerResponse> players,
            Map<String, Long> roleDistribution
    ) {
    }

    public record AuctionReportResponse(
            AuctionResponse auction,
            List<TeamReportResponse> teams,
            List<LivePlayerResponse> unsoldPlayers,
            Map<String, Long> roleDistribution
    ) {
    }

    public record AdminTeamResponse(
            Long teamId,
            String teamName,
            String shortName,
            String logoUrl,
            Long captainUserId,
            String captainName,
            String captainEmail,
            long totalBudget,
            long spentAmount,
            long remainingAmount
    ) {
    }
}
