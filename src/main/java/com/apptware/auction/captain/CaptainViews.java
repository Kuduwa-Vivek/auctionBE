package com.apptware.auction.captain;

import com.apptware.auction.auction.AuctionViews;

import java.util.List;

public final class CaptainViews {

    private CaptainViews() {
    }

    public record CaptainDashboard(
            Long teamId,
            String teamName,
            String shortName,
            String logoUrl,
            AuctionViews.SnapshotResponse auction,
            List<AuctionViews.PurchasedPlayerResponse> purchasedPlayers
    ) {
    }

    public record CaptainTeam(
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
}
