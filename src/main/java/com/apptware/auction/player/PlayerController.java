package com.apptware.auction.player;

import com.apptware.auction.common.ApiResponse;
import com.apptware.auction.common.PageResponse;
import com.apptware.auction.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/v1/players")
public class PlayerController {

    private final PlayerService playerService;

    public PlayerController(PlayerService playerService) {
        this.playerService = playerService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<PlayerDtos.PlayerResponse> create(@Valid @RequestBody PlayerDtos.PlayerRequest request,
                                                         @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok("Player created.", playerService.create(request, principal));
    }

    @GetMapping
    public ApiResponse<PageResponse<PlayerDtos.PlayerResponse>> list(
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20, sort = "playerName", direction = Sort.Direction.ASC) Pageable pageable,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(playerService.list(search, pageable, principal));
    }

    @GetMapping("/{id}")
    public ApiResponse<PlayerDtos.PlayerResponse> get(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(playerService.get(id, principal));
    }

    @PutMapping("/{id}")
    public ApiResponse<PlayerDtos.PlayerResponse> update(@PathVariable Long id,
                                                         @Valid @RequestBody PlayerDtos.PlayerRequest request,
                                                         @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok("Player updated.", playerService.update(id, request, principal));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        playerService.delete(id, principal);
    }

    @PostMapping("/{id}/photo")
    public ApiResponse<PlayerDtos.PlayerResponse> photo(@PathVariable Long id,
                                                        @RequestParam("file") MultipartFile file,
                                                        @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok("Photograph stored.", playerService.uploadPhoto(id, file, principal));
    }

    @PostMapping("/import")
    public ApiResponse<List<PlayerDtos.PlayerResponse>> importCsv(@RequestParam("file") MultipartFile file,
                                                                  @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok("Players imported.", playerService.importCsv(file, principal));
    }
}
