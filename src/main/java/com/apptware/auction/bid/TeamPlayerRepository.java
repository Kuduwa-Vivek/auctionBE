package com.apptware.auction.bid;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface TeamPlayerRepository extends JpaRepository<TeamPlayer, Long> {

    boolean existsByAuctionPlayerId(Long auctionPlayerId);

    @Query("""
            select tp from TeamPlayer tp
            join fetch tp.player
            join fetch tp.team
            where tp.auction.id = :auctionId
            order by tp.team.teamName, tp.purchasedAt
            """)
    List<TeamPlayer> findForAuction(@Param("auctionId") Long auctionId);

    @Query("""
            select tp from TeamPlayer tp
            join fetch tp.player
            where tp.auction.id = :auctionId and tp.team.id = :teamId
            order by tp.purchasedAt
            """)
    List<TeamPlayer> findForTeam(@Param("auctionId") Long auctionId, @Param("teamId") Long teamId);

    long countByAuctionIdAndTeamId(Long auctionId, Long teamId);
}
