package com.apptware.auction.bid;

import com.apptware.auction.common.ErrorCode;
import com.apptware.auction.realtime.AuctionBroadcaster;
import com.apptware.auction.security.UserPrincipal;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
public class BidApplicationService {

    private final BidTransactionService bidTransactionService;
    private final BidRateLimiter bidRateLimiter;
    private final AuctionBroadcaster auctionBroadcaster;

    public BidApplicationService(BidTransactionService bidTransactionService,
                                 BidRateLimiter bidRateLimiter,
                                 AuctionBroadcaster auctionBroadcaster) {
        this.bidTransactionService = bidTransactionService;
        this.bidRateLimiter = bidRateLimiter;
        this.auctionBroadcaster = auctionBroadcaster;
    }

    public BidResult placeBid(Long auctionId, BidCommand command, UserPrincipal principal) {
        if (principal != null && !bidRateLimiter.allow(principal.id())) {
            BidResult rejected = BidResult.rejected(ErrorCode.RATE_LIMITED,
                    "Too many bid attempts. Wait a moment and try again.", command.requestId(), auctionId);
            auctionBroadcaster.toUser(principal.email(), rejected.payload());
            return rejected;
        }
        try {
            return bidTransactionService.placeBid(auctionId, command, principal);
        } catch (DataIntegrityViolationException ex) {
            if (!isDuplicateRequest(ex)) {
                throw ex;
            }
            BidResult rejected = BidResult.rejected(ErrorCode.DUPLICATE_REQUEST,
                    "This bid request was already processed.", command.requestId(), auctionId);
            if (principal != null) {
                auctionBroadcaster.toUser(principal.email(), rejected.payload());
            }
            return rejected;
        }
    }

    private boolean isDuplicateRequest(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            String text = current.getMessage();
            if (text != null && text.contains("uq_processed_request")) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
