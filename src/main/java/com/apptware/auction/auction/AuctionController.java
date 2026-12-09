package com.apptware.auction.auction;

import com.apptware.auction.common.ApiResponse;
import com.apptware.auction.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/auctions")
public class AuctionController {

    private final AuctionSetupService auctionSetupService;
    private final AuctionLiveService auctionLiveService;
    private final AuctionQueryService auctionQueryService;

    public AuctionController(AuctionSetupService auctionSetupService,
                             AuctionLiveService auctionLiveService,
                             AuctionQueryService auctionQueryService) {
        this.auctionSetupService = auctionSetupService;
        this.auctionLiveService = auctionLiveService;
        this.auctionQueryService = auctionQueryService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AuctionViews.AuctionResponse> create(@Valid @RequestBody AuctionCommands.CreateAuctionRequest request,
                                                            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok("Auction created.", auctionSetupService.create(request, principal));
    }

    @GetMapping
    public ApiResponse<List<AuctionViews.AuctionResponse>> list() {
        return ApiResponse.ok(auctionQueryService.list());
    }

    @GetMapping("/{id}")
    public ApiResponse<AuctionViews.AuctionResponse> get(@PathVariable Long id) {
        return ApiResponse.ok(auctionQueryService.get(id));
    }

    @GetMapping("/{id}/state")
    public ApiResponse<AuctionViews.SnapshotResponse> state(@PathVariable Long id) {
        return ApiResponse.ok(auctionQueryService.snapshot(id));
    }

    @GetMapping("/{id}/teams")
    public ApiResponse<List<AuctionViews.AdminTeamResponse>> teams(@PathVariable Long id) {
        return ApiResponse.ok(auctionQueryService.adminTeams(id));
    }

    @GetMapping("/{id}/roster")
    public ApiResponse<List<AuctionViews.LivePlayerResponse>> roster(@PathVariable Long id) {
        return ApiResponse.ok(auctionQueryService.roster(id));
    }

    @PutMapping("/{id}")
    public ApiResponse<AuctionViews.AuctionResponse> update(@PathVariable Long id,
                                                            @Valid @RequestBody AuctionCommands.UpdateAuctionRequest request,
                                                            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok("Auction updated.", auctionSetupService.update(id, request, principal));
    }

    @PostMapping("/{id}/teams")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AuctionViews.AdminTeamResponse> addTeam(@PathVariable Long id,
                                                               @Valid @RequestBody AuctionCommands.AddTeamRequest request,
                                                               @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok("Team added.", auctionSetupService.addTeam(id, request, principal));
    }

    @DeleteMapping("/{id}/teams/{teamId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeTeam(@PathVariable Long id, @PathVariable Long teamId, @AuthenticationPrincipal UserPrincipal principal) {
        auctionSetupService.removeTeam(id, teamId, principal);
    }

    @PostMapping("/{id}/players")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<List<AuctionViews.LivePlayerResponse>> addPlayers(@PathVariable Long id,
                                                                         @Valid @RequestBody AuctionCommands.AddPlayersRequest request,
                                                                         @AuthenticationPrincipal UserPrincipal principal) {
        auctionSetupService.addPlayers(id, request, principal);
        return ApiResponse.ok("Players added to the auction.", auctionQueryService.roster(id));
    }

    @PutMapping("/{id}/players/{auctionPlayerId}")
    public ApiResponse<AuctionViews.SnapshotResponse> basePrice(@PathVariable Long id,
                                                                @PathVariable Long auctionPlayerId,
                                                                @Valid @RequestBody AuctionCommands.UpdateBasePriceRequest request,
                                                                @AuthenticationPrincipal UserPrincipal principal) {
        auctionSetupService.updateBasePrice(id, auctionPlayerId, request.basePrice(), principal);
        return ApiResponse.ok("Base price updated.", auctionQueryService.snapshot(id));
    }

    @PostMapping("/{id}/start")
    public ApiResponse<AuctionViews.AuctionResponse> start(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok("Auction started.", auctionLiveService.start(id, principal));
    }

    @PostMapping("/{id}/pause")
    public ApiResponse<AuctionViews.AuctionResponse> pause(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok("Auction paused.", auctionLiveService.pause(id, principal));
    }

    @PostMapping("/{id}/resume")
    public ApiResponse<AuctionViews.AuctionResponse> resume(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok("Auction resumed.", auctionLiveService.resume(id, principal));
    }

    @PostMapping("/{id}/next-player")
    public ApiResponse<AuctionViews.SnapshotResponse> nextPlayer(@PathVariable Long id,
                                                                 @RequestBody(required = false) AuctionCommands.NextPlayerRequest request,
                                                                 @AuthenticationPrincipal UserPrincipal principal) {
        auctionLiveService.nextPlayer(id, request, principal);
        return ApiResponse.ok("Player called.", auctionQueryService.snapshot(id));
    }

    @PostMapping("/{id}/sell")
    public ApiResponse<AuctionViews.SnapshotResponse> sell(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        auctionLiveService.sell(id, principal);
        return ApiResponse.ok("Player sold.", auctionQueryService.snapshot(id));
    }

    @PostMapping("/{id}/unsold")
    public ApiResponse<AuctionViews.SnapshotResponse> unsold(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        auctionLiveService.unsold(id, principal);
        return ApiResponse.ok("Player marked unsold.", auctionQueryService.snapshot(id));
    }

    @PostMapping("/{id}/complete")
    public ApiResponse<AuctionViews.AuctionResponse> complete(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok("Auction completed.", auctionLiveService.complete(id, principal));
    }

    @GetMapping("/{id}/report")
    public ApiResponse<AuctionViews.AuctionReportResponse> report(@PathVariable Long id) {
        return ApiResponse.ok(auctionQueryService.report(id));
    }

    @GetMapping(value = "/{id}/report.csv", produces = "text/csv")
    public ResponseEntity<String> reportCsv(@PathVariable Long id) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=auction-" + id + "-report.csv")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(auctionQueryService.reportCsv(id));
    }
}
