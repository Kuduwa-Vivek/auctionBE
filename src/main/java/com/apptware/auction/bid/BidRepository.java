package com.apptware.auction.bid;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface BidRepository extends JpaRepository<Bid, Long> {

    @Query("select coalesce(max(b.bidSequence), 0) + 1 from Bid b where b.auctionPlayer.id = :auctionPlayerId")
    long nextSequence(@Param("auctionPlayerId") Long auctionPlayerId);

    long countByAuctionId(Long auctionId);

    @Query("""
            select b from Bid b
            join fetch b.team
            where b.auctionPlayer.id = :auctionPlayerId
            order by b.bidSequence desc
            """)
    List<Bid> recentForPlayer(@Param("auctionPlayerId") Long auctionPlayerId, Pageable pageable);

    @Query("""
            select b from Bid b
            join fetch b.team
            join fetch b.auctionPlayer ap
            join fetch ap.player
            where b.auction.id = :auctionId
            order by b.id desc
            """)
    List<Bid> recentForAuction(@Param("auctionId") Long auctionId, Pageable pageable);

    @Query(value = """
            select b from Bid b
            join fetch b.team
            join fetch b.auctionPlayer ap
            join fetch ap.player
            where b.captain.id = :captainId
            order by b.id desc
            """,
            countQuery = "select count(b) from Bid b where b.captain.id = :captainId")
    Page<Bid> findByCaptain(@Param("captainId") Long captainId, Pageable pageable);
}
