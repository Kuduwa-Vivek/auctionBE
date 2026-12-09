package com.apptware.auction.bid;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record BidCommand(
        @NotNull Long auctionPlayerId,
        @NotNull @Positive Long bidAmount,
        @NotBlank @Size(max = 64) String requestId
) {
}
