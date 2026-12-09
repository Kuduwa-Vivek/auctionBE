package com.apptware.auction.auction;

import com.apptware.auction.common.BusinessException;
import com.apptware.auction.common.ErrorCode;
import com.apptware.auction.player.Player;
import com.apptware.auction.player.PlayerService;
import com.apptware.auction.security.UserPrincipal;
import com.apptware.auction.team.Team;
import com.apptware.auction.team.TeamPurse;
import com.apptware.auction.team.TeamPurseRepository;
import com.apptware.auction.team.TeamRepository;
import com.apptware.auction.user.AuthService;
import com.apptware.auction.user.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Map;

@Service
public class AuctionSetupService {

    private final AuctionRepository auctionRepository;
    private final AuctionPlayerRepository auctionPlayerRepository;
    private final TeamRepository teamRepository;
    private final TeamPurseRepository teamPurseRepository;
    private final AuthService authService;
    private final PlayerService playerService;
    private final AuctionSupport support;

    public AuctionSetupService(AuctionRepository auctionRepository,
                               AuctionPlayerRepository auctionPlayerRepository,
                               TeamRepository teamRepository,
                               TeamPurseRepository teamPurseRepository,
                               AuthService authService,
                               PlayerService playerService,
                               AuctionSupport support) {
        this.auctionRepository = auctionRepository;
        this.auctionPlayerRepository = auctionPlayerRepository;
        this.teamRepository = teamRepository;
        this.teamPurseRepository = teamPurseRepository;
        this.authService = authService;
        this.playerService = playerService;
        this.support = support;
    }

    @Transactional
    public AuctionViews.AuctionResponse create(AuctionCommands.CreateAuctionRequest request, UserPrincipal principal) {
        support.requireAdmin(principal);
        Auction auction = new Auction();
        auction.setAuctionName(request.auctionName().trim());
        auction.setStatus(AuctionStatus.DRAFT);
        auction.setCurrency("INR");
        auction.setBudgetPerTeam(request.budgetPerTeam());
        auction.setBidIncrement(request.bidIncrement());
        auction.setCountdownSeconds(request.countdownSeconds());
        auction.setCreatedBy(support.actor(principal.id()));
        auctionRepository.save(auction);
        support.record(auction, null, "AUCTION_CREATED", auction.getCreatedBy(), Map.of("auctionName", auction.getAuctionName()));
        return support.toResponse(auction);
    }

    @Transactional
    public AuctionViews.AuctionResponse update(Long auctionId, AuctionCommands.UpdateAuctionRequest request, UserPrincipal principal) {
        support.requireAdmin(principal);
        Auction auction = support.lockAuction(auctionId);
        boolean live = auction.getStatus() == AuctionStatus.LIVE || auction.getStatus() == AuctionStatus.PAUSED;
        if (auction.getStatus() == AuctionStatus.COMPLETED) {
            throw new BusinessException(ErrorCode.AUCTION_NOT_EDITABLE, "A completed auction cannot be changed.");
        }
        applyUpdate(auction, request, live);
        return support.toResponse(auction);
    }

    @Transactional
    public AuctionViews.AdminTeamResponse addTeam(Long auctionId, AuctionCommands.AddTeamRequest request, UserPrincipal principal) {
        support.requireAdmin(principal);
        Auction auction = support.lockAuction(auctionId);
        support.requireEditable(auction);
        User captain = authService.resolveCaptain(request.captain().fullName(), request.captain().email(), request.captain().password());
        if (teamRepository.existsByCaptainId(captain.getId())) {
            throw new BusinessException(ErrorCode.CONFLICT, "This captain is already assigned to a team.");
        }
        Team team = new Team();
        team.setTeamName(request.teamName().trim());
        team.setShortName(request.shortName().trim().toUpperCase(Locale.ROOT));
        team.setLogoUrl(request.logoUrl());
        team.setCaptain(captain);
        teamRepository.save(team);
        TeamPurse purse = newPurse(auction, team);
        teamPurseRepository.save(purse);
        refreshReady(auction);
        support.record(auction, null, "TEAM_ADDED", support.actor(principal.id()), Map.of("teamId", team.getId(), "teamName", team.getTeamName()));
        return new AuctionViews.AdminTeamResponse(team.getId(), team.getTeamName(), team.getShortName(), team.getLogoUrl(),
                captain.getId(), captain.getFullName(), captain.getEmail(), purse.getTotalBudget(), 0, purse.getRemainingAmount());
    }

    @Transactional
    public void removeTeam(Long auctionId, Long teamId, UserPrincipal principal) {
        support.requireAdmin(principal);
        Auction auction = support.lockAuction(auctionId);
        support.requireEditable(auction);
        TeamPurse purse = teamPurseRepository.lockByAuctionAndTeam(auctionId, teamId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Team is not in this auction."));
        Team team = purse.getTeam();
        teamPurseRepository.delete(purse);
        teamRepository.delete(team);
        refreshReady(auction);
    }

    @Transactional
    public void addPlayers(Long auctionId, AuctionCommands.AddPlayersRequest request, UserPrincipal principal) {
        support.requireAdmin(principal);
        Auction auction = support.lockAuction(auctionId);
        support.requireEditable(auction);
        for (AuctionCommands.PlayerEntry entry : request.players()) {
            addOnePlayer(auction, entry);
        }
        refreshReady(auction);
    }

    @Transactional
    public void updateBasePrice(Long auctionId, Long auctionPlayerId, long basePrice, UserPrincipal principal) {
        support.requireAdmin(principal);
        Auction auction = support.lockAuction(auctionId);
        support.requireEditable(auction);
        AuctionPlayer auctionPlayer = auctionPlayerRepository.lockByIdAndAuction(auctionPlayerId, auctionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Player is not in this auction."));
        if (auctionPlayer.getStatus() != PlayerAuctionStatus.UPCOMING) {
            throw new BusinessException(ErrorCode.CONFLICT, "Base price can only be changed before the player is called.");
        }
        auctionPlayer.setBasePrice(basePrice);
    }

    private void applyUpdate(Auction auction, AuctionCommands.UpdateAuctionRequest request, boolean live) {
        if (request.auctionName() != null && !request.auctionName().isBlank()) {
            if (live) {
                throw new BusinessException(ErrorCode.AUCTION_NOT_EDITABLE, "Auction name cannot change after the auction starts.");
            }
            auction.setAuctionName(request.auctionName().trim());
        }
        if (request.budgetPerTeam() != null) {
            if (live) {
                throw new BusinessException(ErrorCode.AUCTION_NOT_EDITABLE, "Team budgets are frozen once the auction starts.");
            }
            auction.setBudgetPerTeam(request.budgetPerTeam());
            for (TeamPurse purse : teamPurseRepository.findByAuctionId(auction.getId())) {
                purse.setTotalBudget(request.budgetPerTeam());
                purse.setRemainingAmount(request.budgetPerTeam());
                purse.setSpentAmount(0);
            }
        }
        if (request.bidIncrement() != null) {
            auction.setBidIncrement(request.bidIncrement());
        }
        if (request.countdownSeconds() != null) {
            auction.setCountdownSeconds(request.countdownSeconds());
        }
    }

    private void addOnePlayer(Auction auction, AuctionCommands.PlayerEntry entry) {
        Player player = playerService.requirePlayer(entry.playerId());
        boolean already = auctionPlayerRepository.findByAuctionIdOrderByIdAsc(auction.getId()).stream()
                .anyMatch(existing -> existing.getPlayer().getId().equals(player.getId()));
        if (already) {
            throw new BusinessException(ErrorCode.CONFLICT, player.getPlayerName() + " is already in this auction.");
        }
        AuctionPlayer auctionPlayer = new AuctionPlayer();
        auctionPlayer.setAuction(auction);
        auctionPlayer.setPlayer(player);
        auctionPlayer.setBasePrice(entry.basePrice());
        auctionPlayer.setStatus(PlayerAuctionStatus.UPCOMING);
        auctionPlayer.setBiddingOpen(false);
        auctionPlayerRepository.save(auctionPlayer);
    }

    private TeamPurse newPurse(Auction auction, Team team) {
        TeamPurse purse = new TeamPurse();
        purse.setAuction(auction);
        purse.setTeam(team);
        purse.setTotalBudget(auction.getBudgetPerTeam());
        purse.setSpentAmount(0);
        purse.setRemainingAmount(auction.getBudgetPerTeam());
        return purse;
    }

    private void refreshReady(Auction auction) {
        boolean ready = teamPurseRepository.countByAuctionId(auction.getId()) > 0
                && auctionPlayerRepository.countByAuctionId(auction.getId()) > 0;
        auction.setStatus(ready ? AuctionStatus.READY : AuctionStatus.DRAFT);
    }
}
