package com.apptware.auction.bid;

public final class BidCalculator {

    private BidCalculator() {
    }

    public static long nextBid(Long currentBid, long basePrice, long increment) {
        if (currentBid == null) {
            return basePrice;
        }
        return Math.addExact(currentBid, increment);
    }
}
