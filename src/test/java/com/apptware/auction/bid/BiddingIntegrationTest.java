package com.apptware.auction.bid;

import com.apptware.auction.auction.Auction;
import com.apptware.auction.auction.AuctionCommands;
import com.apptware.auction.auction.AuctionLiveService;
import com.apptware.auction.auction.AuctionRepository;
import com.apptware.auction.auction.AuctionPlayer;
import com.apptware.auction.auction.AuctionPlayerRepository;
import com.apptware.auction.auction.AuctionSetupService;
import com.apptware.auction.auction.AuctionStatus;
import com.apptware.auction.auction.BiddingDeadlineService;
import com.apptware.auction.auction.PlayerAuctionStatus;
import com.apptware.auction.common.BusinessException;
import com.apptware.auction.common.ErrorCode;
import com.apptware.auction.player.CricketRole;
import com.apptware.auction.player.PlayerDtos;
import com.apptware.auction.player.PlayerService;
import com.apptware.auction.security.UserPrincipal;
import com.apptware.auction.support.AbstractIntegrationTest;
import com.apptware.auction.team.TeamPurse;
import com.apptware.auction.team.TeamPurseRepository;
import com.apptware.auction.user.Role;
import com.apptware.auction.user.User;
import com.apptware.auction.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BiddingIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private AuctionSetupService auctionSetupService;
    @Autowired
    private AuctionLiveService auctionLiveService;
    @Autowired
    private PlayerService playerService;
    @Autowired
    private BidApplicationService bidApplicationService;
    @Autowired
    private BiddingDeadlineService biddingDeadlineService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private TeamPurseRepository teamPurseRepository;
    @Autowired
    private AuctionPlayerRepository auctionPlayerRepository;
    @Autowired
    private AuctionRepository auctionRepository;
    @Autowired
    private BidRepository bidRepository;
    @Autowired
    private TeamPlayerRepository teamPlayerRepository;

    @Test
    void twoCaptainsCannotWinTheSameBidAmount() throws Exception {
        World world = world(10_000_000L);
        long base = 500_000L;
        openPlayer(world, base);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<BidResult> first = pool.submit(() -> bidAfter(start, ready, world, world.captains.get(0), base));
            Future<BidResult> second = pool.submit(() -> bidAfter(start, ready, world, world.captains.get(1), base));
            ready.await();
            start.countDown();
            List<BidResult> results = List.of(first.get(), second.get());
            long accepted = results.stream().filter(BidResult::accepted).count();
            long stale = results.stream().filter(result -> !result.accepted() && result.errorCode() == ErrorCode.STALE_BID).count();
            assertEquals(1, accepted);
            assertEquals(1, stale);
            assertEquals(1, bidRepository.countByAuctionId(world.auctionId));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void rejectsInvalidBidsAndDeductsBudgetOnlyWhenSold() {
        World world = world(1_000_000L);
        long playerId = openPlayer(world, 500_000L);
        UserPrincipal captain = world.captains.getFirst();
        BidResult accepted = bidApplicationService.placeBid(world.auctionId, command(playerId, 500_000L), captain);
        assertTrue(accepted.accepted());

        BidResult duplicate = bidApplicationService.placeBid(world.auctionId, new BidCommand(playerId, 500_000L, accepted.payload().requestId()), captain);
        assertEquals(ErrorCode.DUPLICATE_REQUEST, duplicate.errorCode());

        BidResult self = bidApplicationService.placeBid(world.auctionId, command(playerId, 600_000L), captain);
        assertEquals(ErrorCode.ALREADY_HIGHEST_BIDDER, self.errorCode());

        BidResult other = bidApplicationService.placeBid(world.auctionId, command(playerId, 600_000L), world.captains.get(1));
        assertTrue(other.accepted());

        TeamPurse before = purse(world, world.teamIds.get(1));
        auctionLiveService.sell(world.auctionId, world.admin);
        TeamPurse after = purse(world, world.teamIds.get(1));
        assertEquals(before.getRemainingAmount() - 600_000L, after.getRemainingAmount());
        assertEquals(600_000L, after.getSpentAmount());
        assertEquals(1, teamPlayerRepository.findForAuction(world.auctionId).size());
        BusinessException secondSale = assertThrows(BusinessException.class, () -> auctionLiveService.sell(world.auctionId, world.admin));
        assertEquals(ErrorCode.PLAYER_NOT_LIVE, secondSale.errorCode());
        assertEquals(after.getRemainingAmount(), purse(world, world.teamIds.get(1)).getRemainingAmount());
    }

    @Test
    void unsoldDoesNotDeductBudgetAndExpiredDeadlineRejectsBids() {
        World world = world(1_000_000L);
        long first = addUpcoming(world, 800_000L);
        long second = addUpcoming(world, 200_000L);
        start(world);
        call(world, first);
        TeamPurse before = purse(world, world.teamIds.getFirst());
        auctionLiveService.unsold(world.auctionId, world.admin);
        assertEquals(before.getRemainingAmount(), purse(world, world.teamIds.getFirst()).getRemainingAmount());
        assertEquals(PlayerAuctionStatus.UNSOLD, auctionPlayerRepository.findById(first).orElseThrow().getStatus());

        call(world, second);
        AuctionPlayer live = auctionPlayerRepository.findById(second).orElseThrow();
        live.setBiddingDeadlineAt(OffsetDateTime.now(ZoneOffset.UTC).minusSeconds(5));
        live.setBiddingOpen(true);
        auctionPlayerRepository.save(live);
        assertEquals(1, biddingDeadlineService.closeExpired());
        assertFalse(auctionPlayerRepository.findById(second).orElseThrow().isBiddingOpen());
        BidResult expired = bidApplicationService.placeBid(world.auctionId, command(second, 200_000L), world.captains.getFirst());
        assertEquals(ErrorCode.DEADLINE_EXPIRED, expired.errorCode());

        auctionLiveService.unsold(world.auctionId, world.admin);
        var completed = auctionLiveService.complete(world.auctionId, world.admin);
        assertEquals(AuctionStatus.COMPLETED, completed.status());
    }

    @Test
    void insufficientBudgetIsRejected() {
        World world = world(1_000_000L);
        long playerId = openPlayer(world, 700_000L);
        TeamPurse purse = purse(world, world.teamIds.getFirst());
        purse.setSpentAmount(900_000L);
        purse.setRemainingAmount(100_000L);
        teamPurseRepository.save(purse);
        BidResult rejected = bidApplicationService.placeBid(world.auctionId, command(playerId, 700_000L), world.captains.getFirst());
        assertEquals(ErrorCode.INSUFFICIENT_BUDGET, rejected.errorCode());
        assertEquals(100_000L, purse(world, world.teamIds.getFirst()).getRemainingAmount());
        assertTrue(teamPlayerRepository.findForAuction(world.auctionId).isEmpty());
    }

    private BidResult bidAfter(CountDownLatch start, CountDownLatch ready, World world, UserPrincipal captain, long amount) throws InterruptedException {
        ready.countDown();
        start.await();
        long playerId = auctionPlayerRepository.findByAuctionIdAndStatus(world.auctionId, PlayerAuctionStatus.LIVE).orElseThrow().getId();
        return bidApplicationService.placeBid(world.auctionId, command(playerId, amount), captain);
    }

    private long openPlayer(World world, long basePrice) {
        long auctionPlayerId = addUpcoming(world, basePrice);
        start(world);
        call(world, auctionPlayerId);
        return auctionPlayerId;
    }

    private long addUpcoming(World world, long basePrice) {
        long playerId = playerService.create(new PlayerDtos.PlayerRequest("Player " + UUID.randomUUID(), 24, "India", CricketRole.BATTER, "Right", "None"), world.admin).id();
        auctionSetupService.addPlayers(world.auctionId, new AuctionCommands.AddPlayersRequest(List.of(new AuctionCommands.PlayerEntry(playerId, basePrice))), world.admin);
        return auctionPlayerRepository.findByAuctionIdOrderByIdAsc(world.auctionId).stream()
                .filter(player -> player.getPlayer().getId().equals(playerId))
                .findFirst().orElseThrow().getId();
    }

    private void start(World world) {
        Auction auction = auctionRepository.findById(world.auctionId).orElseThrow();
        if (auction.getStatus() == AuctionStatus.DRAFT || auction.getStatus() == AuctionStatus.READY) {
            auctionLiveService.start(world.auctionId, world.admin);
        }
    }

    private void call(World world, long auctionPlayerId) {
        auctionLiveService.nextPlayer(world.auctionId, new AuctionCommands.NextPlayerRequest(auctionPlayerId), world.admin);
    }

    private World world(long budget) {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        UserPrincipal admin = principal(saveUser("admin-" + suffix + "@apptware.test", Role.ADMIN));
        var auction = auctionSetupService.create(new AuctionCommands.CreateAuctionRequest("Auction " + suffix, budget, 100_000L, 30), admin);
        List<UserPrincipal> captains = new ArrayList<>();
        List<Long> teamIds = new ArrayList<>();
        for (int i = 1; i <= 2; i++) {
            User captain = saveUser("captain-" + i + "-" + suffix + "@apptware.test", Role.CAPTAIN);
            captains.add(principal(captain));
            var team = auctionSetupService.addTeam(auction.id(), new AuctionCommands.AddTeamRequest(
                    "Team " + suffix + i, "T" + i, null,
                    new AuctionCommands.CaptainRequest(captain.getFullName(), captain.getEmail(), "Captain1a")), admin);
            teamIds.add(team.teamId());
        }
        return new World(auction.id(), admin, captains, teamIds);
    }

    private TeamPurse purse(World world, Long teamId) {
        return teamPurseRepository.findWithTeamByAuctionId(world.auctionId).stream()
                .filter(purse -> purse.getTeam().getId().equals(teamId))
                .findFirst().orElseThrow();
    }

    private User saveUser(String email, Role role) {
        User user = new User();
        user.setFullName(role.name() + " " + email);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode("Captain1a"));
        user.setRole(role);
        user.setActive(true);
        return userRepository.save(user);
    }

    private UserPrincipal principal(User user) {
        return UserPrincipal.from(user);
    }

    private BidCommand command(long auctionPlayerId, long amount) {
        return new BidCommand(auctionPlayerId, amount, UUID.randomUUID().toString());
    }

    private record World(Long auctionId, UserPrincipal admin, List<UserPrincipal> captains, List<Long> teamIds) {
    }
}
