package com.apptware.auction.auction;

import com.apptware.auction.bid.Bid;
import com.apptware.auction.bid.BidCalculator;
import com.apptware.auction.bid.BidRepository;
import com.apptware.auction.bid.TeamPlayer;
import com.apptware.auction.bid.TeamPlayerRepository;
import com.apptware.auction.common.BusinessException;
import com.apptware.auction.common.ErrorCode;
import com.apptware.auction.player.Player;
import com.apptware.auction.team.Team;
import com.apptware.auction.team.TeamPurse;
import com.apptware.auction.team.TeamPurseRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AuctionQueryService {

    private final AuctionSupport support;
    private final AuctionRepository auctionRepository;
    private final AuctionPlayerRepository auctionPlayerRepository;
    private final TeamPurseRepository teamPurseRepository;
    private final TeamPlayerRepository teamPlayerRepository;
    private final BidRepository bidRepository;
    private final Clock clock;

    public AuctionQueryService(AuctionSupport support,
                               AuctionRepository auctionRepository,
                               AuctionPlayerRepository auctionPlayerRepository,
                               TeamPurseRepository teamPurseRepository,
                               TeamPlayerRepository teamPlayerRepository,
                               BidRepository bidRepository,
                               Clock clock) {
        this.support = support;
        this.auctionRepository = auctionRepository;
        this.auctionPlayerRepository = auctionPlayerRepository;
        this.teamPurseRepository = teamPurseRepository;
        this.teamPlayerRepository = teamPlayerRepository;
        this.bidRepository = bidRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<AuctionViews.AuctionResponse> list() {
        return auctionRepository.findAllByOrderByCreatedAtDesc().stream().map(support::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public AuctionViews.AuctionResponse get(Long auctionId) {
        return support.toResponse(support.requireAuction(auctionId));
    }

    @Transactional(readOnly = true)
    public AuctionViews.SnapshotResponse snapshot(Long auctionId) {
        return buildSnapshot(support.requireAuction(auctionId));
    }

    @Transactional(readOnly = true)
    public Long activeAuctionId() {
        return auctionRepository.findFirstByStatusInOrderByStartedAtDesc(List.of(AuctionStatus.LIVE, AuctionStatus.PAUSED))
                .or(() -> auctionRepository.findAllByOrderByCreatedAtDesc().stream().findFirst())
                .map(Auction::getId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "No auction is available."));
    }

    @Transactional(readOnly = true)
    public List<AuctionViews.TeamBudgetResponse> teams(Long auctionId) {
        support.requireAuction(auctionId);
        return budgets(auctionId);
    }

    @Transactional(readOnly = true)
    public List<AuctionViews.AdminTeamResponse> adminTeams(Long auctionId) {
        support.requireAuction(auctionId);
        return teamPurseRepository.findWithTeamByAuctionId(auctionId).stream().map(this::toAdminTeam).toList();
    }

    @Transactional(readOnly = true)
    public List<AuctionViews.LivePlayerResponse> roster(Long auctionId) {
        Auction auction = support.requireAuction(auctionId);
        return auctionPlayerRepository.findByAuctionIdOrderByIdAsc(auctionId).stream()
                .map(player -> toPlayer(player, auction.getBidIncrement(), 0))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AuctionViews.LivePlayerResponse> playersByStatus(Long auctionId, PlayerAuctionStatus status) {
        Auction auction = support.requireAuction(auctionId);
        return auctionPlayerRepository.findByAuctionIdOrderByIdAsc(auctionId).stream()
                .filter(player -> player.getStatus() == status)
                .map(player -> toPlayer(player, auction.getBidIncrement(), 0))
                .toList();
    }

    @Transactional(readOnly = true)
    public AuctionViews.AuctionReportResponse report(Long auctionId) {
        Auction auction = support.requireAuction(auctionId);
        List<TeamPlayer> purchases = teamPlayerRepository.findForAuction(auctionId);
        List<AuctionViews.TeamReportResponse> teams = new ArrayList<>();
        for (TeamPurse purse : teamPurseRepository.findWithTeamByAuctionId(auctionId)) {
            List<TeamPlayer> owned = purchases.stream()
                    .filter(item -> item.getTeam().getId().equals(purse.getTeam().getId()))
                    .toList();
            teams.add(new AuctionViews.TeamReportResponse(toBudget(purse, owned.size()), owned.stream().map(this::toPurchase).toList(), roles(owned)));
        }
        List<AuctionViews.LivePlayerResponse> unsold = auctionPlayerRepository.findByAuctionIdOrderByIdAsc(auctionId).stream()
                .filter(player -> player.getStatus() == PlayerAuctionStatus.UNSOLD)
                .map(player -> toPlayer(player, auction.getBidIncrement(), 0))
                .toList();
        return new AuctionViews.AuctionReportResponse(support.toResponse(auction), teams, unsold, roles(purchases));
    }

    @Transactional(readOnly = true)
    public String reportCsv(Long auctionId) {
        AuctionViews.AuctionReportResponse report = report(auctionId);
        StringBuilder csv = new StringBuilder("team,player,role,country,purchase_price,remaining_budget\n");
        for (AuctionViews.TeamReportResponse team : report.teams()) {
            appendTeamRows(csv, team);
        }
        csv.append("\nunsold_player,role,country,base_price\n");
        for (AuctionViews.LivePlayerResponse player : report.unsoldPlayers()) {
            csv.append(escape(player.playerName())).append(',').append(player.role()).append(',')
                    .append(escape(player.country())).append(',').append(player.basePrice()).append('\n');
        }
        return csv.toString();
    }

    private AuctionViews.SnapshotResponse buildSnapshot(Auction auction) {
        AuctionPlayer live = auctionPlayerRepository.findByAuctionIdAndStatus(auction.getId(), PlayerAuctionStatus.LIVE).orElse(null);
        List<Bid> bids = live == null
                ? bidRepository.recentForAuction(auction.getId(), PageRequest.of(0, 12))
                : bidRepository.recentForPlayer(live.getId(), PageRequest.of(0, 12));
        long sequence = bids.isEmpty() ? 0 : bids.getFirst().getBidSequence();
        AuctionViews.LivePlayerResponse liveView = live == null ? null : toPlayer(live, auction.getBidIncrement(), sequence);
        return new AuctionViews.SnapshotResponse(OffsetDateTime.now(clock), support.toResponse(auction), liveView,
                budgets(auction.getId()), bids.stream().map(this::toActivity).toList(), counts(auction.getId()));
    }

    private void appendTeamRows(StringBuilder csv, AuctionViews.TeamReportResponse team) {
        if (team.players().isEmpty()) {
            csv.append(escape(team.budget().teamName())).append(",,,,,").append(team.budget().remainingAmount()).append('\n');
            return;
        }
        for (AuctionViews.PurchasedPlayerResponse player : team.players()) {
            csv.append(escape(team.budget().teamName())).append(',')
                    .append(escape(player.playerName())).append(',')
                    .append(player.role()).append(',')
                    .append(escape(player.country())).append(',')
                    .append(player.purchasePrice()).append(',')
                    .append(team.budget().remainingAmount()).append('\n');
        }
    }

    private List<AuctionViews.TeamBudgetResponse> budgets(Long auctionId) {
        return teamPurseRepository.findWithTeamByAuctionId(auctionId).stream()
                .map(purse -> toBudget(purse, (int) teamPlayerRepository.countByAuctionIdAndTeamId(auctionId, purse.getTeam().getId())))
                .toList();
    }

    private AuctionViews.TeamBudgetResponse toBudget(TeamPurse purse, int purchased) {
        Team team = purse.getTeam();
        return new AuctionViews.TeamBudgetResponse(team.getId(), team.getTeamName(), team.getShortName(), team.getLogoUrl(),
                purse.getTotalBudget(), purse.getSpentAmount(), purse.getRemainingAmount(), purchased);
    }

    private AuctionViews.AdminTeamResponse toAdminTeam(TeamPurse purse) {
        Team team = purse.getTeam();
        return new AuctionViews.AdminTeamResponse(
                team.getId(), team.getTeamName(), team.getShortName(), team.getLogoUrl(),
                team.getCaptain() == null ? null : team.getCaptain().getId(),
                team.getCaptain() == null ? null : team.getCaptain().getFullName(),
                team.getCaptain() == null ? null : team.getCaptain().getEmail(),
                purse.getTotalBudget(), purse.getSpentAmount(), purse.getRemainingAmount());
    }

    private AuctionViews.LivePlayerResponse toPlayer(AuctionPlayer auctionPlayer, long increment, long sequence) {
        Player player = auctionPlayer.getPlayer();
        Team leader = auctionPlayer.getHighestBidTeam();
        return new AuctionViews.LivePlayerResponse(
                auctionPlayer.getId(), player.getId(), player.getPlayerName(), player.getAge(), player.getCountry(),
                player.getRole(), player.getBattingStyle(), player.getBowlingStyle(), player.getPhotoUrl(),
                auctionPlayer.getBasePrice(), auctionPlayer.getCurrentBid(),
                BidCalculator.nextBid(auctionPlayer.getCurrentBid(), auctionPlayer.getBasePrice(), increment),
                leader == null ? null : leader.getId(),
                leader == null ? null : leader.getTeamName(),
                leader == null ? null : leader.getShortName(),
                auctionPlayer.getStatus(), auctionPlayer.isBiddingOpen(), auctionPlayer.getBiddingDeadlineAt(), sequence);
    }

    private AuctionViews.BidActivityResponse toActivity(Bid bid) {
        return new AuctionViews.BidActivityResponse(
                bid.getId(), bid.getAuctionPlayer().getId(), bid.getAuctionPlayer().getPlayer().getPlayerName(),
                bid.getTeam().getId(), bid.getTeam().getTeamName(), bid.getTeam().getShortName(),
                bid.getBidAmount(), bid.getBidSequence(), bid.getCreatedAt());
    }

    private AuctionViews.PurchasedPlayerResponse toPurchase(TeamPlayer purchase) {
        Player player = purchase.getPlayer();
        return new AuctionViews.PurchasedPlayerResponse(player.getId(), player.getPlayerName(), player.getRole(),
                player.getCountry(), player.getPhotoUrl(), purchase.getPurchasePrice(), purchase.getPurchasedAt(),
                purchase.getTeam().getTeamName());
    }

    private AuctionViews.CountsResponse counts(Long auctionId) {
        return new AuctionViews.CountsResponse(
                auctionPlayerRepository.countByAuctionId(auctionId),
                auctionPlayerRepository.countByAuctionIdAndStatus(auctionId, PlayerAuctionStatus.SOLD),
                auctionPlayerRepository.countByAuctionIdAndStatus(auctionId, PlayerAuctionStatus.UNSOLD),
                auctionPlayerRepository.countByAuctionIdAndStatus(auctionId, PlayerAuctionStatus.UPCOMING),
                auctionPlayerRepository.countByAuctionIdAndStatus(auctionId, PlayerAuctionStatus.LIVE));
    }

    private Map<String, Long> roles(List<TeamPlayer> purchases) {
        Map<String, Long> distribution = new LinkedHashMap<>();
        for (TeamPlayer purchase : purchases) {
            distribution.merge(purchase.getPlayer().getRole().name(), 1L, Long::sum);
        }
        return distribution;
    }

    private String escape(String value) {
        return "\"" + (value == null ? "" : value.replace("\"", "\"\"")) + "\"";
    }
}
