package com.apptware.auction.auction;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AuctionRepository extends JpaRepository<Auction, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Auction a where a.id = :id")
    Optional<Auction> lockById(@Param("id") Long id);

    List<Auction> findAllByOrderByCreatedAtDesc();

    Optional<Auction> findFirstByStatusInOrderByStartedAtDesc(List<AuctionStatus> statuses);
}
