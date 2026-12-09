package com.apptware.auction.security;

import com.apptware.auction.common.BusinessException;
import com.apptware.auction.common.ErrorCode;
import com.apptware.auction.user.Role;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

@Component
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private final JwtService jwtService;

    public StompAuthChannelInterceptor(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null) {
            return message;
        }
        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            authenticateConnect(accessor);
        }
        if (StompCommand.SEND.equals(accessor.getCommand()) && isBidDestination(accessor.getDestination())) {
            requireCaptain(accessor.getUser());
        }
        return message;
    }

    private void authenticateConnect(StompHeaderAccessor accessor) {
        String header = accessor.getFirstNativeHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            return;
        }
        try {
            accessor.setUser(jwtService.authenticate(header.substring(7).trim()));
        } catch (BusinessException ex) {
            accessor.setUser(null);
        }
    }

    private void requireCaptain(java.security.Principal principal) {
        if (!(principal instanceof Authentication authentication) || !(authentication.getPrincipal() instanceof UserPrincipal user)
                || user.role() != Role.CAPTAIN) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Only a team captain can place a bid.");
        }
    }

    private boolean isBidDestination(String destination) {
        return destination != null && destination.contains("/bid");
    }
}
