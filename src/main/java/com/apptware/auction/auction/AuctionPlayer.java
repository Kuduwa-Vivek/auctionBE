package com.apptware.auction.auction;

import com.apptware.auction.player.Player;
import com.apptware.auction.team.Team;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Getter
@Setter
@Entity
@Table(name = "auction_players")
public class AuctionPlayer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "auction_id", nullable = false)
    private Auction auction;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "player_id", nullable = false)
    private Player player;

    @Column(name = "base_price", nullable = false)
    private long basePrice;

    @Column(name = "current_bid")
    private Long currentBid;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "highest_bid_team_id")
    private Team highestBidTeam;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PlayerAuctionStatus status;

    @Column(name = "bidding_open", nullable = false)
    private boolean biddingOpen;

    @Column(name = "bidding_deadline_at")
    private OffsetDateTime biddingDeadlineAt;

    @Column(name = "paused_remaining_ms")
    private Long pausedRemainingMs;

    @Version
    private long version;

    @Column(name = "started_at")
    private OffsetDateTime startedAt;

    @Column(name = "closed_at")
    private OffsetDateTime closedAt;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = OffsetDateTime.now(ZoneOffset.UTC);
        }
    }
}
