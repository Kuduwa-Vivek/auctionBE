package com.apptware.auction.realtime;

public record AuctionMessage(
        String event,
        Long auctionId,
        Long auctionPlayerId,
        String playerName,
        Long currentBid,
        Long nextBid,
        Long basePrice,
        String highestBidTeam,
        Long highestBidTeamId,
        String biddingDeadlineAt,
        Long bidSequence,
        String auctionStatus,
        String playerStatus,
        String reasonCode,
        String message,
        String requestId,
        String photoUrl
) {
}
