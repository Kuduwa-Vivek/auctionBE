package com.apptware.auction.player;

import com.apptware.auction.auction.AuctionPlayerRepository;
import com.apptware.auction.auction.PlayerAuctionStatus;
import com.apptware.auction.common.BusinessException;
import com.apptware.auction.common.ErrorCode;
import com.apptware.auction.common.PageResponse;
import com.apptware.auction.config.StorageConfig;
import com.apptware.auction.security.UserPrincipal;
import com.apptware.auction.user.Role;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class PlayerService {

    private final PlayerRepository playerRepository;
    private final AuctionPlayerRepository auctionPlayerRepository;
    private final StorageConfig storageConfig;

    public PlayerService(PlayerRepository playerRepository,
                         AuctionPlayerRepository auctionPlayerRepository,
                         StorageConfig storageConfig) {
        this.playerRepository = playerRepository;
        this.auctionPlayerRepository = auctionPlayerRepository;
        this.storageConfig = storageConfig;
    }

    @Transactional
    public PlayerDtos.PlayerResponse create(PlayerDtos.PlayerRequest request, UserPrincipal principal) {
        requireAdmin(principal);
        return toResponse(playerRepository.save(apply(new Player(), request)));
    }

    @Transactional(readOnly = true)
    public PageResponse<PlayerDtos.PlayerResponse> list(String search, Pageable pageable, UserPrincipal principal) {
        requireAdmin(principal);
        Page<Player> page = (search == null || search.isBlank())
                ? playerRepository.findAll(pageable)
                : playerRepository.findByPlayerNameContainingIgnoreCase(search.trim(), pageable);
        return PageResponse.from(page.map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public PlayerDtos.PlayerResponse get(Long id, UserPrincipal principal) {
        requireAdmin(principal);
        return toResponse(requirePlayer(id));
    }

    @Transactional
    public PlayerDtos.PlayerResponse update(Long id, PlayerDtos.PlayerRequest request, UserPrincipal principal) {
        requireAdmin(principal);
        return toResponse(apply(requirePlayer(id), request));
    }

    @Transactional
    public void delete(Long id, UserPrincipal principal) {
        requireAdmin(principal);
        if (auctionPlayerRepository.existsByPlayerIdAndStatusIn(id, List.of(PlayerAuctionStatus.LIVE, PlayerAuctionStatus.SOLD, PlayerAuctionStatus.UNSOLD))) {
            throw new BusinessException(ErrorCode.CONFLICT, "Players who have entered an auction cannot be deleted.");
        }
        auctionPlayerRepository.deleteByPlayerIdAndStatus(id, PlayerAuctionStatus.UPCOMING);
        playerRepository.delete(requirePlayer(id));
    }

    @Transactional
    public PlayerDtos.PlayerResponse uploadPhoto(Long id, MultipartFile file, UserPrincipal principal) {
        requireAdmin(principal);
        Player player = requirePlayer(id);
        player.setPhotoUrl(storePhoto(file));
        return toResponse(player);
    }

    @Transactional
    public List<PlayerDtos.PlayerResponse> importCsv(MultipartFile file, UserPrincipal principal) {
        requireAdmin(principal);
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "A CSV file is required.");
        }
        if (file.getSize() > 1_000_000) {
            throw new BusinessException(ErrorCode.FILE_REJECTED, "CSV import must be 1 MB or smaller.");
        }
        List<PlayerDtos.PlayerResponse> created = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            String header = reader.readLine();
            if (header == null || !header.toLowerCase(Locale.ROOT).contains("player_name")) {
                throw new BusinessException(ErrorCode.VALIDATION_ERROR, "CSV header must include player_name,age,country,role,batting_style,bowling_style.");
            }
            String line;
            int row = 1;
            while ((line = reader.readLine()) != null) {
                row++;
                if (line.isBlank()) {
                    continue;
                }
                created.add(toResponse(playerRepository.save(fromCsv(line, row))));
            }
        } catch (IOException ex) {
            throw new BusinessException(ErrorCode.FILE_REJECTED, "The CSV file could not be read.");
        }
        return created;
    }

    public Player requirePlayer(Long id) {
        return playerRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Player was not found."));
    }

    public PlayerDtos.PlayerResponse toResponse(Player player) {
        return new PlayerDtos.PlayerResponse(player.getId(), player.getPlayerName(), player.getAge(), player.getCountry(),
                player.getRole(), player.getBattingStyle(), player.getBowlingStyle(), player.getPhotoUrl());
    }

    private Player apply(Player player, PlayerDtos.PlayerRequest request) {
        player.setPlayerName(request.playerName().trim());
        player.setAge(request.age());
        player.setCountry(request.country().trim());
        player.setRole(request.role());
        player.setBattingStyle(blankToNull(request.battingStyle()));
        player.setBowlingStyle(blankToNull(request.bowlingStyle()));
        return player;
    }

    private Player fromCsv(String line, int row) {
        String[] parts = line.split(",", -1);
        if (parts.length < 4) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Row " + row + " is missing required columns.");
        }
        try {
            PlayerDtos.PlayerRequest request = new PlayerDtos.PlayerRequest(
                    parts[0].trim(),
                    Integer.valueOf(parts[1].trim()),
                    parts[2].trim(),
                    CricketRole.valueOf(parts[3].trim().toUpperCase(Locale.ROOT).replace(' ', '_')),
                    parts.length > 4 ? parts[4].trim() : null,
                    parts.length > 5 ? parts[5].trim() : null);
            if (request.age() < 15 || request.age() > 55 || request.playerName().isBlank() || request.country().isBlank()) {
                throw new IllegalArgumentException("invalid");
            }
            return apply(new Player(), request);
        } catch (RuntimeException ex) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Row " + row + " is not a valid player.");
        }
    }

    private String storePhoto(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.FILE_REJECTED, "An image file is required.");
        }
        try {
            byte[] bytes = file.getBytes();
            String extension = detectImage(bytes);
            String filename = UUID.randomUUID() + "." + extension;
            Path target = storageConfig.root().resolve("players").resolve(filename);
            Files.write(target, bytes);
            return "/api/v1/files/players/" + filename;
        } catch (IOException ex) {
            throw new BusinessException(ErrorCode.FILE_REJECTED, "The image could not be stored.");
        }
    }

    private String detectImage(byte[] bytes) {
        if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        if (bytes.length >= 8 && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47) {
            return "png";
        }
        if (bytes.length >= 12 && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return "webp";
        }
        throw new BusinessException(ErrorCode.FILE_REJECTED, "Only JPEG, PNG, and WebP images are allowed.");
    }

    private void requireAdmin(UserPrincipal principal) {
        if (principal == null || principal.role() != Role.ADMIN) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Only an auction admin can manage players.");
        }
    }

    private String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
