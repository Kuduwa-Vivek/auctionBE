package com.apptware.auction.bid;

import com.apptware.auction.auction.Auction;
import com.apptware.auction.auction.AuctionPlayer;
import com.apptware.auction.auction.AuctionPlayerRepository;
import com.apptware.auction.auction.AuctionSupport;
import com.apptware.auction.auction.PlayerAuctionStatus;
import com.apptware.auction.common.BusinessException;
import com.apptware.auction.common.ErrorCode;
import com.apptware.auction.realtime.AuctionMessage;
import com.apptware.auction.security.UserPrincipal;
import com.apptware.auction.team.Team;
import com.apptware.auction.team.TeamPurse;
import com.apptware.auction.team.TeamPurseRepository;
import com.apptware.auction.team.TeamRepository;
import com.apptware.auction.user.Role;
import com.apptware.auction.user.User;
import com.apptware.auction.user.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class BidTransactionService {

    private final UserRepository userRepository;
    private final TeamRepository teamRepository;
    private final TeamPurseRepository teamPurseRepository;
    private final AuctionPlayerRepository auctionPlayerRepository;
    private final BidRepository bidRepository;
    private final ProcessedBidRequestRepository processedBidRequestRepository;
    private final AuctionSupport support;
    private final Clock clock;

    public BidTransactionService(UserRepository userRepository,
                                 TeamRepository teamRepository,
                                 TeamPurseRepository teamPurseRepository,
                                 AuctionPlayerRepository auctionPlayerRepository,
                                 BidRepository bidRepository,
                                 ProcessedBidRequestRepository processedBidRequestRepository,
                                 AuctionSupport support,
                                 Clock clock) {
        this.userRepository = userRepository;
        this.teamRepository = teamRepository;
        this.teamPurseRepository = teamPurseRepository;
        this.auctionPlayerRepository = auctionPlayerRepository;
        this.bidRepository = bidRepository;
        this.processedBidRequestRepository = processedBidRequestRepository;
        this.support = support;
        this.clock = clock;
    }

    @Transactional
    public BidResult placeBid(Long auctionId, BidCommand command, UserPrincipal principal) {
        User captain = requireCaptain(principal);
        Team team = teamRepository.findByCaptainId(captain.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.TEAM_NOT_ASSIGNED, "No team is assigned to this captain."));
        if (processedBidRequestRepository.existsByRequestId(command.requestId())) {
            return reject(null, auctionId, captain.getEmail(), command, ErrorCode.DUPLICATE_REQUEST,
                    "This bid request was already processed.");
        }
        ProcessedBidRequest claim = claim(auctionId, captain, command.requestId());
        Auction auction = support.lockAuction(auctionId);
        AuctionPlayer player = auctionPlayerRepository.lockByIdAndAuction(command.auctionPlayerId(), auctionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "That player is not in this auction."));
        TeamPurse purse = teamPurseRepository.lockByAuctionAndTeam(auctionId, team.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.TEAM_NOT_IN_AUCTION, "Your team is not participating in this auction."));
        ErrorCode rejection = validate(auction, player, team, purse, command);
        if (rejection != null) {
            return reject(claim, auctionId, captain.getEmail(), command, rejection, message(rejection));
        }
        return accept(auction, player, team, captain, claim, command);
    }

    private BidResult accept(Auction auction, AuctionPlayer player, Team team, User captain, ProcessedBidRequest claim, BidCommand command) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        long sequence = bidRepository.nextSequence(player.getId());
        Bid bid = new Bid();
        bid.setAuction(auction);
        bid.setAuctionPlayer(player);
        bid.setTeam(team);
        bid.setCaptain(captain);
        bid.setBidAmount(command.bidAmount());
        bid.setBidSequence(sequence);
        bid.setRequestId(command.requestId());
        bidRepository.save(bid);
        player.setCurrentBid(command.bidAmount());
        player.setHighestBidTeam(team);
        player.setBiddingOpen(true);
        player.setBiddingDeadlineAt(now.plusSeconds(auction.getCountdownSeconds()));
        claim.setOutcome("ACCEPTED");
        claim.setReasonCode(null);
        long next = BidCalculator.nextBid(player.getCurrentBid(), player.getBasePrice(), auction.getBidIncrement());
        support.record(auction, player, "BID_ACCEPTED", captain, Map.of(
                "teamId", team.getId(), "teamName", team.getTeamName(), "bidAmount", command.bidAmount(), "bidSequence", sequence));
        AuctionMessage payload = new AuctionMessage("BID_ACCEPTED", auction.getId(), player.getId(), player.getPlayer().getPlayerName(),
                command.bidAmount(), next, player.getBasePrice(), team.getTeamName(), team.getId(),
                player.getBiddingDeadlineAt().toString(), sequence, auction.getStatus().name(), player.getStatus().name(),
                null, team.getTeamName() + " bid accepted.", command.requestId(), player.getPlayer().getPhotoUrl());
        support.publish(auction.getId(), captain.getEmail(), payload, List.of("bids", "timer"));
        log.info("Bid accepted auction={} player={} team={} amount={} sequence={}", auction.getId(), player.getId(), team.getId(), command.bidAmount(), sequence);
        return BidResult.accepted(payload);
    }

    private ErrorCode validate(Auction auction, AuctionPlayer player, Team team, TeamPurse purse, BidCommand command) {
        if (auction.getStatus() != com.apptware.auction.auction.AuctionStatus.LIVE) {
            return ErrorCode.AUCTION_NOT_LIVE;
        }
        if (player.getStatus() != PlayerAuctionStatus.LIVE) {
            return ErrorCode.PLAYER_NOT_LIVE;
        }
        OffsetDateTime deadline = player.getBiddingDeadlineAt();
        if (!player.isBiddingOpen() || deadline == null || !deadline.isAfter(OffsetDateTime.now(clock))) {
            return ErrorCode.DEADLINE_EXPIRED;
        }
        if (player.getHighestBidTeam() != null && player.getHighestBidTeam().getId().equals(team.getId())) {
            return ErrorCode.ALREADY_HIGHEST_BIDDER;
        }
        long expected = BidCalculator.nextBid(player.getCurrentBid(), player.getBasePrice(), auction.getBidIncrement());
        if (command.bidAmount() < expected) {
            return ErrorCode.STALE_BID;
        }
        if (command.bidAmount() != expected) {
            return ErrorCode.INVALID_BID_AMOUNT;
        }
        if (purse.getRemainingAmount() < command.bidAmount()) {
            return ErrorCode.INSUFFICIENT_BUDGET;
        }
        return null;
    }

    private BidResult reject(ProcessedBidRequest claim, Long auctionId, String email, BidCommand command, ErrorCode code, String message) {
        if (claim != null) {
            claim.setOutcome("REJECTED");
            claim.setReasonCode(code.name());
        }
        BidResult result = BidResult.rejected(code, message, command.requestId(), auctionId);
        support.publish(auctionId, email, result.payload(), List.of());
        return result;
    }

    private ProcessedBidRequest claim(Long auctionId, User captain, String requestId) {
        ProcessedBidRequest claim = new ProcessedBidRequest();
        claim.setRequestId(requestId);
        claim.setAuction(support.requireAuction(auctionId));
        claim.setCaptain(captain);
        claim.setOutcome("REJECTED");
        return processedBidRequestRepository.saveAndFlush(claim);
    }

    private User requireCaptain(UserPrincipal principal) {
        if (principal == null || principal.role() != Role.CAPTAIN) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Only a team captain can place a bid.");
        }
        User user = userRepository.findById(principal.id())
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED, "Authentication is required."));
        if (!user.isActive() || user.getRole() != Role.CAPTAIN) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Only an active captain can place a bid.");
        }
        return user;
    }

    private String message(ErrorCode code) {
        return switch (code) {
            case AUCTION_NOT_LIVE -> "The auction is not live.";
            case PLAYER_NOT_LIVE -> "This player is not open for bidding.";
            case DEADLINE_EXPIRED -> "The bidding window has closed.";
            case ALREADY_HIGHEST_BIDDER -> "Your team already holds the highest bid.";
            case STALE_BID -> "Another captain has already placed a higher bid.";
            case INVALID_BID_AMOUNT -> "The bid amount does not match the next valid bid.";
            case INSUFFICIENT_BUDGET -> "Your team does not have enough remaining budget.";
            case DUPLICATE_REQUEST -> "This bid request was already processed.";
            default -> "The bid was rejected.";
        };
    }
}
