package com.apptware.auction.user;

import com.apptware.auction.auction.AuctionCommands;
import com.apptware.auction.common.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/captains")
public class CaptainAdminController {

    private final AuthService authService;

    public CaptainAdminController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping
    public ApiResponse<AuthDtos.UserResponse> create(@Valid @RequestBody AuctionCommands.CaptainRequest request) {
        User user = authService.createCaptain(request.fullName(), request.email(), request.password());
        return ApiResponse.ok("Captain account created.", new AuthDtos.UserResponse(user.getId(), user.getFullName(), user.getEmail(), user.getRole()));
    }
}
