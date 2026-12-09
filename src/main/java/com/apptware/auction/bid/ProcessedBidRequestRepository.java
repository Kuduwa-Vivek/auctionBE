package com.apptware.auction.bid;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedBidRequestRepository extends JpaRepository<ProcessedBidRequest, Long> {

    boolean existsByRequestId(String requestId);
}
