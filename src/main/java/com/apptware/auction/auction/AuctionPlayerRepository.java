package com.apptware.auction.auction;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface AuctionPlayerRepository extends JpaRepository<AuctionPlayer, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select ap from AuctionPlayer ap where ap.id = :id and ap.auction.id = :auctionId")
    Optional<AuctionPlayer> lockByIdAndAuction(@Param("id") Long id, @Param("auctionId") Long auctionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select ap from AuctionPlayer ap where ap.auction.id = :auctionId and ap.status = com.apptware.auction.auction.PlayerAuctionStatus.LIVE")
    Optional<AuctionPlayer> lockLive(@Param("auctionId") Long auctionId);

    Optional<AuctionPlayer> findByAuctionIdAndStatus(Long auctionId, PlayerAuctionStatus status);

    Optional<AuctionPlayer> findFirstByAuctionIdAndStatusOrderByIdAsc(Long auctionId, PlayerAuctionStatus status);

    List<AuctionPlayer> findByAuctionIdOrderByIdAsc(Long auctionId);

    long countByAuctionId(Long auctionId);

    long countByAuctionIdAndStatus(Long auctionId, PlayerAuctionStatus status);

    boolean existsByPlayerIdAndStatusIn(Long playerId, List<PlayerAuctionStatus> statuses);

    void deleteByPlayerIdAndStatus(Long playerId, PlayerAuctionStatus status);

    @Query(value = """
            SELECT ap.id
            FROM auction_players ap
            JOIN auctions a ON a.id = ap.auction_id
            WHERE ap.status = 'LIVE'
              AND ap.bidding_open = TRUE
              AND ap.bidding_deadline_at IS NOT NULL
              AND ap.bidding_deadline_at <= :now
              AND a.status = 'LIVE'
            FOR UPDATE OF ap SKIP LOCKED
            """, nativeQuery = true)
    List<Long> lockExpiredIds(@Param("now") OffsetDateTime now);
}
