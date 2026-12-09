package com.apptware.auction.bid;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BidCalculatorTest {

    @Test
    void firstBidIsTheBasePrice() {
        assertEquals(500_000L, BidCalculator.nextBid(null, 500_000L, 100_000L));
    }

    @Test
    void laterBidsAddTheConfiguredIncrement() {
        assertEquals(600_000L, BidCalculator.nextBid(500_000L, 500_000L, 100_000L));
        assertEquals(700_000L, BidCalculator.nextBid(600_000L, 500_000L, 100_000L));
    }
}
