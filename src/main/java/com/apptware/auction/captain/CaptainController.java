package com.apptware.auction.captain;

import com.apptware.auction.auction.AuctionViews;
import com.apptware.auction.bid.BidApplicationService;
import com.apptware.auction.bid.BidCommand;
import com.apptware.auction.bid.BidResult;
import com.apptware.auction.common.ApiResponse;
import com.apptware.auction.common.BusinessException;
import com.apptware.auction.common.PageResponse;
import com.apptware.auction.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/captain")
public class CaptainController {

    private final CaptainQueryService captainQueryService;
    private final BidApplicationService bidApplicationService;

    public CaptainController(CaptainQueryService captainQueryService, BidApplicationService bidApplicationService) {
        this.captainQueryService = captainQueryService;
        this.bidApplicationService = bidApplicationService;
    }

    @GetMapping("/dashboard")
    public ApiResponse<CaptainViews.CaptainDashboard> dashboard(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(captainQueryService.dashboard(principal));
    }

    @GetMapping("/team")
    public ApiResponse<CaptainViews.CaptainTeam> team(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(captainQueryService.team(principal));
    }

    @GetMapping("/budget")
    public ApiResponse<AuctionViews.TeamBudgetResponse> budget(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(captainQueryService.budget(principal));
    }

    @GetMapping("/players")
    public ApiResponse<List<AuctionViews.PurchasedPlayerResponse>> players(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(captainQueryService.players(principal));
    }

    @GetMapping("/bids")
    public ApiResponse<PageResponse<AuctionViews.BidActivityResponse>> bids(
            @PageableDefault(size = 20) Pageable pageable,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(captainQueryService.bids(principal, pageable));
    }

    @PostMapping("/bids")
    public ApiResponse<com.apptware.auction.realtime.AuctionMessage> bid(@RequestParam Long auctionId,
                                                                        @Valid @RequestBody BidCommand command,
                                                                        @AuthenticationPrincipal UserPrincipal principal) {
        BidResult result = bidApplicationService.placeBid(auctionId, command, principal);
        if (!result.accepted()) {
            throw new BusinessException(result.errorCode(), result.message());
        }
        return ApiResponse.ok("Bid accepted.", result.payload());
    }
}
