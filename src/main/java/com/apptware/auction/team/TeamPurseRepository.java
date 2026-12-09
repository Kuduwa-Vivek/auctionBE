package com.apptware.auction.team;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TeamPurseRepository extends JpaRepository<TeamPurse, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from TeamPurse p where p.auction.id = :auctionId and p.team.id = :teamId")
    Optional<TeamPurse> lockByAuctionAndTeam(@Param("auctionId") Long auctionId, @Param("teamId") Long teamId);

    @Query("""
            select p from TeamPurse p
            join fetch p.team
            where p.auction.id = :auctionId
            order by p.team.teamName
            """)
    List<TeamPurse> findWithTeamByAuctionId(@Param("auctionId") Long auctionId);

    List<TeamPurse> findByAuctionId(Long auctionId);

    List<TeamPurse> findByTeamIdOrderByIdDesc(Long teamId);

    long countByAuctionId(Long auctionId);
}
