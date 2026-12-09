package com.apptware.auction.captain;

import com.apptware.auction.auction.AuctionQueryService;
import com.apptware.auction.auction.AuctionStatus;
import com.apptware.auction.auction.AuctionViews;
import com.apptware.auction.bid.Bid;
import com.apptware.auction.bid.BidRepository;
import com.apptware.auction.bid.TeamPlayerRepository;
import com.apptware.auction.common.BusinessException;
import com.apptware.auction.common.ErrorCode;
import com.apptware.auction.common.PageResponse;
import com.apptware.auction.security.UserPrincipal;
import com.apptware.auction.team.Team;
import com.apptware.auction.team.TeamPurse;
import com.apptware.auction.team.TeamPurseRepository;
import com.apptware.auction.team.TeamRepository;
import com.apptware.auction.user.Role;
import com.apptware.auction.user.User;
import com.apptware.auction.user.UserRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CaptainQueryService {

    private final UserRepository userRepository;
    private final TeamRepository teamRepository;
    private final TeamPurseRepository teamPurseRepository;
    private final TeamPlayerRepository teamPlayerRepository;
    private final BidRepository bidRepository;
    private final AuctionQueryService auctionQueryService;

    public CaptainQueryService(UserRepository userRepository,
                               TeamRepository teamRepository,
                               TeamPurseRepository teamPurseRepository,
                               TeamPlayerRepository teamPlayerRepository,
                               BidRepository bidRepository,
                               AuctionQueryService auctionQueryService) {
        this.userRepository = userRepository;
        this.teamRepository = teamRepository;
        this.teamPurseRepository = teamPurseRepository;
        this.teamPlayerRepository = teamPlayerRepository;
        this.bidRepository = bidRepository;
        this.auctionQueryService = auctionQueryService;
    }

    @Transactional(readOnly = true)
    public CaptainViews.CaptainDashboard dashboard(UserPrincipal principal) {
        Team team = requireTeam(principal);
        TeamPurse purse = activePurse(team.getId());
        return new CaptainViews.CaptainDashboard(
                team.getId(), team.getTeamName(), team.getShortName(), team.getLogoUrl(),
                auctionQueryService.snapshot(purse.getAuction().getId()),
                teamPlayerRepository.findForTeam(purse.getAuction().getId(), team.getId()).stream()
                        .map(purchase -> new AuctionViews.PurchasedPlayerResponse(
                                purchase.getPlayer().getId(), purchase.getPlayer().getPlayerName(), purchase.getPlayer().getRole(),
                                purchase.getPlayer().getCountry(), purchase.getPlayer().getPhotoUrl(), purchase.getPurchasePrice(),
                                purchase.getPurchasedAt(), team.getTeamName()))
                        .toList());
    }

    @Transactional(readOnly = true)
    public CaptainViews.CaptainTeam team(UserPrincipal principal) {
        Team team = requireTeam(principal);
        TeamPurse purse = activePurse(team.getId());
        int purchased = (int) teamPlayerRepository.countByAuctionIdAndTeamId(purse.getAuction().getId(), team.getId());
        return new CaptainViews.CaptainTeam(team.getId(), team.getTeamName(), team.getShortName(), team.getLogoUrl(),
                purse.getTotalBudget(), purse.getSpentAmount(), purse.getRemainingAmount(), purchased);
    }

    @Transactional(readOnly = true)
    public AuctionViews.TeamBudgetResponse budget(UserPrincipal principal) {
        CaptainViews.CaptainTeam team = team(principal);
        return new AuctionViews.TeamBudgetResponse(team.teamId(), team.teamName(), team.shortName(), team.logoUrl(),
                team.totalBudget(), team.spentAmount(), team.remainingAmount(), team.purchasedPlayers());
    }

    @Transactional(readOnly = true)
    public List<AuctionViews.PurchasedPlayerResponse> players(UserPrincipal principal) {
        return dashboard(principal).purchasedPlayers();
    }

    @Transactional(readOnly = true)
    public PageResponse<AuctionViews.BidActivityResponse> bids(UserPrincipal principal, Pageable pageable) {
        User captain = requireCaptain(principal);
        return PageResponse.from(bidRepository.findByCaptain(captain.getId(), pageable).map(this::toActivity));
    }

    private Team requireTeam(UserPrincipal principal) {
        User captain = requireCaptain(principal);
        return teamRepository.findByCaptainId(captain.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.TEAM_NOT_ASSIGNED, "No team is assigned to this captain."));
    }

    private User requireCaptain(UserPrincipal principal) {
        if (principal == null || principal.role() != Role.CAPTAIN) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Only a team captain can view this dashboard.");
        }
        User user = userRepository.findById(principal.id())
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED, "Authentication is required."));
        if (!user.isActive() || user.getRole() != Role.CAPTAIN) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Only an active captain can view this dashboard.");
        }
        return user;
    }

    private TeamPurse activePurse(Long teamId) {
        List<TeamPurse> purses = teamPurseRepository.findByTeamIdOrderByIdDesc(teamId);
        return purses.stream()
                .filter(purse -> purse.getAuction().getStatus() == AuctionStatus.LIVE || purse.getAuction().getStatus() == AuctionStatus.PAUSED)
                .findFirst()
                .orElseGet(() -> purses.stream().findFirst()
                        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Your team is not in an auction.")));
    }

    private AuctionViews.BidActivityResponse toActivity(Bid bid) {
        return new AuctionViews.BidActivityResponse(bid.getId(), bid.getAuctionPlayer().getId(), bid.getAuctionPlayer().getPlayer().getPlayerName(),
                bid.getTeam().getId(), bid.getTeam().getTeamName(), bid.getTeam().getShortName(), bid.getBidAmount(), bid.getBidSequence(), bid.getCreatedAt());
    }
}
