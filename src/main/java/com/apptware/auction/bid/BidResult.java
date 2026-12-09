package com.apptware.auction.bid;

import com.apptware.auction.common.ErrorCode;
import com.apptware.auction.realtime.AuctionMessage;

public record BidResult(boolean accepted, ErrorCode errorCode, String message, AuctionMessage payload) {

    public static BidResult accepted(AuctionMessage payload) {
        return new BidResult(true, null, payload.message(), payload);
    }

    public static BidResult rejected(ErrorCode code, String message, String requestId, Long auctionId) {
        AuctionMessage payload = new AuctionMessage(
                "BID_REJECTED", auctionId, null, null, null, null, null, null, null,
                null, null, null, null, code.name(), message, requestId, null);
        return new BidResult(false, code, message, payload);
    }
}
