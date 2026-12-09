package com.apptware.auction.player;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class PlayerDtos {

    private PlayerDtos() {
    }

    public record PlayerRequest(
            @NotBlank @Size(max = 150) String playerName,
            @NotNull @Min(15) @Max(55) Integer age,
            @NotBlank @Size(max = 80) String country,
            @NotNull CricketRole role,
            @Size(max = 40) String battingStyle,
            @Size(max = 40) String bowlingStyle
    ) {
    }

    public record PlayerResponse(
            Long id,
            String playerName,
            int age,
            String country,
            CricketRole role,
            String battingStyle,
            String bowlingStyle,
            String photoUrl
    ) {
    }
}
