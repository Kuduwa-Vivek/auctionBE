package com.apptware.auction.common;

import org.springframework.http.HttpStatus;

public enum ErrorCode {
    UNAUTHENTICATED(HttpStatus.UNAUTHORIZED),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED),
    ACCOUNT_DISABLED(HttpStatus.FORBIDDEN),
    FORBIDDEN(HttpStatus.FORBIDDEN),
    VALIDATION_ERROR(HttpStatus.BAD_REQUEST),
    NOT_FOUND(HttpStatus.NOT_FOUND),
    CONFLICT(HttpStatus.CONFLICT),
    AUCTION_NOT_EDITABLE(HttpStatus.CONFLICT),
    AUCTION_NOT_LIVE(HttpStatus.CONFLICT),
    AUCTION_NOT_READY(HttpStatus.CONFLICT),
    PLAYER_NOT_LIVE(HttpStatus.CONFLICT),
    DEADLINE_EXPIRED(HttpStatus.CONFLICT),
    ALREADY_HIGHEST_BIDDER(HttpStatus.CONFLICT),
    STALE_BID(HttpStatus.CONFLICT),
    INVALID_BID_AMOUNT(HttpStatus.CONFLICT),
    INSUFFICIENT_BUDGET(HttpStatus.UNPROCESSABLE_ENTITY),
    DUPLICATE_REQUEST(HttpStatus.CONFLICT),
    RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS),
    TEAM_NOT_ASSIGNED(HttpStatus.FORBIDDEN),
    TEAM_NOT_IN_AUCTION(HttpStatus.FORBIDDEN),
    NO_WINNING_BID(HttpStatus.CONFLICT),
    PLAYER_ALREADY_CLOSED(HttpStatus.CONFLICT),
    LIVE_PLAYER_EXISTS(HttpStatus.CONFLICT),
    NO_UPCOMING_PLAYER(HttpStatus.CONFLICT),
    FILE_REJECTED(HttpStatus.BAD_REQUEST),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR);

    private final HttpStatus status;

    ErrorCode(HttpStatus status) {
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
