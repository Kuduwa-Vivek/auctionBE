package com.apptware.auction.auction;

import com.apptware.auction.common.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/public/auctions")
public class PublicAuctionController {

    private final AuctionQueryService auctionQueryService;

    public PublicAuctionController(AuctionQueryService auctionQueryService) {
        this.auctionQueryService = auctionQueryService;
    }

    @GetMapping("/active")
    public ApiResponse<Long> active() {
        return ApiResponse.ok(auctionQueryService.activeAuctionId());
    }

    @GetMapping("/{id}/state")
    public ApiResponse<AuctionViews.SnapshotResponse> state(@PathVariable Long id) {
        return ApiResponse.ok(auctionQueryService.snapshot(id));
    }

    @GetMapping("/{id}/teams")
    public ApiResponse<List<AuctionViews.TeamBudgetResponse>> teams(@PathVariable Long id) {
        return ApiResponse.ok(auctionQueryService.teams(id));
    }

    @GetMapping("/{id}/players/sold")
    public ApiResponse<List<AuctionViews.LivePlayerResponse>> sold(@PathVariable Long id) {
        return ApiResponse.ok(auctionQueryService.playersByStatus(id, PlayerAuctionStatus.SOLD));
    }

    @GetMapping("/{id}/results")
    public ApiResponse<AuctionViews.AuctionReportResponse> results(@PathVariable Long id) {
        return ApiResponse.ok(auctionQueryService.report(id));
    }
}
