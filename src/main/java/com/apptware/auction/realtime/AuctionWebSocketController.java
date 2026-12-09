package com.apptware.auction.realtime;

import com.apptware.auction.bid.BidApplicationService;
import com.apptware.auction.bid.BidCommand;
import com.apptware.auction.common.BusinessException;
import com.apptware.auction.common.ErrorCode;
import com.apptware.auction.security.UserPrincipal;
import com.apptware.auction.user.Role;
import jakarta.validation.Valid;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.validation.annotation.Validated;

import java.security.Principal;

@Controller
@Validated
public class AuctionWebSocketController {

    private final BidApplicationService bidApplicationService;
    private final AuctionBroadcaster auctionBroadcaster;

    public AuctionWebSocketController(BidApplicationService bidApplicationService, AuctionBroadcaster auctionBroadcaster) {
        this.bidApplicationService = bidApplicationService;
        this.auctionBroadcaster = auctionBroadcaster;
    }

    @MessageMapping("/auction/{auctionId}/bid")
    public void bid(@DestinationVariable Long auctionId, @Valid @Payload BidCommand command, Principal principal) {
        bidApplicationService.placeBid(auctionId, command, requireCaptain(principal));
    }

    @MessageMapping("/auction/{auctionId}/join")
    public void join(@DestinationVariable Long auctionId, Principal principal) {
        if (principal == null) {
            throw new BusinessException(ErrorCode.UNAUTHENTICATED, "A session is required to join the auction.");
        }
        auctionBroadcaster.snapshotToUser(principal.getName(), auctionId);
    }

    private UserPrincipal requireCaptain(Principal principal) {
        if (principal instanceof Authentication authentication && authentication.getPrincipal() instanceof UserPrincipal user
                && user.role() == Role.CAPTAIN) {
            return user;
        }
        throw new BusinessException(ErrorCode.FORBIDDEN, "Only a team captain can place a bid.");
    }
}
