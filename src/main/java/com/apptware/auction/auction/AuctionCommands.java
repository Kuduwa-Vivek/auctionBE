package com.apptware.auction.auction;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class AuctionCommands {

    private AuctionCommands() {
    }

    public record CreateAuctionRequest(
            @NotBlank @Size(max = 200) String auctionName,
            @NotNull @Positive Long budgetPerTeam,
            @NotNull @Positive Long bidIncrement,
            @NotNull @Min(3) @Max(300) Integer countdownSeconds
    ) {
    }

    public record UpdateAuctionRequest(
            @Size(max = 200) String auctionName,
            @Positive Long budgetPerTeam,
            @Positive Long bidIncrement,
            @Min(3) @Max(300) Integer countdownSeconds
    ) {
    }

    public record CaptainRequest(
            @NotBlank @Size(max = 150) String fullName,
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(min = 8, max = 72) String password
    ) {
    }

    public record AddTeamRequest(
            @NotBlank @Size(max = 120) String teamName,
            @NotBlank @Size(min = 2, max = 10) String shortName,
            @Size(max = 500) String logoUrl,
            @Valid @NotNull CaptainRequest captain
    ) {
    }

    public record PlayerEntry(@NotNull Long playerId, @NotNull @Positive Long basePrice) {
    }

    public record AddPlayersRequest(@NotEmpty List<@Valid PlayerEntry> players) {
    }

    public record UpdateBasePriceRequest(@NotNull @Positive Long basePrice) {
    }

    public record NextPlayerRequest(Long auctionPlayerId) {
    }
}
