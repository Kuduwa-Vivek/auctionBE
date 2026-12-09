CREATE TABLE users (
    id              BIGSERIAL PRIMARY KEY,
    full_name       VARCHAR(150) NOT NULL,
    email           VARCHAR(255) NOT NULL,
    password_hash   VARCHAR(255) NOT NULL,
    role            VARCHAR(20)  NOT NULL,
    active          BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT ck_users_role CHECK (role IN ('ADMIN', 'CAPTAIN'))
);

CREATE TABLE teams (
    id               BIGSERIAL PRIMARY KEY,
    team_name        VARCHAR(120) NOT NULL,
    short_name       VARCHAR(10)  NOT NULL,
    captain_user_id  BIGINT UNIQUE REFERENCES users (id),
    logo_url         VARCHAR(500),
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE auctions (
    id                 BIGSERIAL PRIMARY KEY,
    auction_name       VARCHAR(200) NOT NULL,
    status             VARCHAR(20)  NOT NULL,
    currency           VARCHAR(3)   NOT NULL DEFAULT 'INR',
    budget_per_team    BIGINT       NOT NULL,
    bid_increment      BIGINT       NOT NULL,
    countdown_seconds  INTEGER      NOT NULL,
    created_by         BIGINT       NOT NULL REFERENCES users (id),
    started_at         TIMESTAMPTZ,
    completed_at       TIMESTAMPTZ,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_auctions_status CHECK (status IN ('DRAFT', 'READY', 'LIVE', 'PAUSED', 'COMPLETED')),
    CONSTRAINT ck_auctions_currency CHECK (currency = 'INR'),
    CONSTRAINT ck_auctions_budget CHECK (budget_per_team > 0),
    CONSTRAINT ck_auctions_increment CHECK (bid_increment > 0),
    CONSTRAINT ck_auctions_countdown CHECK (countdown_seconds BETWEEN 3 AND 300)
);

CREATE INDEX idx_auctions_status_created ON auctions (status, created_at DESC);
CREATE INDEX idx_auctions_created_by ON auctions (created_by);

CREATE TABLE players (
    id             BIGSERIAL PRIMARY KEY,
    player_name    VARCHAR(150) NOT NULL,
    age            INTEGER      NOT NULL,
    country        VARCHAR(80)  NOT NULL,
    role           VARCHAR(40)  NOT NULL,
    batting_style  VARCHAR(40),
    bowling_style  VARCHAR(40),
    photo_url      VARCHAR(500),
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_players_age CHECK (age BETWEEN 15 AND 55),
    CONSTRAINT ck_players_role CHECK (role IN ('BATTER', 'BOWLER', 'ALL_ROUNDER', 'WICKET_KEEPER'))
);

CREATE INDEX idx_players_name ON players (player_name);

CREATE TABLE auction_players (
    id                    BIGSERIAL PRIMARY KEY,
    auction_id            BIGINT      NOT NULL REFERENCES auctions (id),
    player_id             BIGINT      NOT NULL REFERENCES players (id),
    base_price            BIGINT      NOT NULL,
    current_bid           BIGINT,
    highest_bid_team_id   BIGINT REFERENCES teams (id),
    status                VARCHAR(20) NOT NULL,
    bidding_open          BOOLEAN     NOT NULL DEFAULT FALSE,
    bidding_deadline_at   TIMESTAMPTZ,
    paused_remaining_ms   BIGINT,
    version               BIGINT      NOT NULL DEFAULT 0,
    started_at            TIMESTAMPTZ,
    closed_at             TIMESTAMPTZ,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_auction_player UNIQUE (auction_id, player_id),
    CONSTRAINT ck_ap_status CHECK (status IN ('UPCOMING', 'LIVE', 'SOLD', 'UNSOLD')),
    CONSTRAINT ck_ap_base CHECK (base_price > 0),
    CONSTRAINT ck_ap_bid CHECK (current_bid IS NULL OR current_bid >= base_price),
    CONSTRAINT ck_ap_paused_ms CHECK (paused_remaining_ms IS NULL OR paused_remaining_ms >= 0)
);

CREATE UNIQUE INDEX uq_one_live_player_per_auction
    ON auction_players (auction_id)
    WHERE status = 'LIVE';

CREATE INDEX idx_auction_players_auction_status ON auction_players (auction_id, status);
CREATE INDEX idx_auction_players_player ON auction_players (player_id);
CREATE INDEX idx_auction_players_deadline
    ON auction_players (bidding_deadline_at)
    WHERE status = 'LIVE' AND bidding_open = TRUE;

CREATE TABLE team_purses (
    id                BIGSERIAL PRIMARY KEY,
    auction_id        BIGINT NOT NULL REFERENCES auctions (id),
    team_id           BIGINT NOT NULL REFERENCES teams (id),
    total_budget      BIGINT NOT NULL,
    spent_amount      BIGINT NOT NULL DEFAULT 0,
    remaining_amount  BIGINT NOT NULL,
    version           BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_team_purse UNIQUE (auction_id, team_id),
    CONSTRAINT ck_purse_nonneg CHECK (spent_amount >= 0 AND remaining_amount >= 0 AND total_budget > 0),
    CONSTRAINT ck_purse_balance CHECK (spent_amount + remaining_amount = total_budget)
);

CREATE INDEX idx_team_purses_team ON team_purses (team_id);

CREATE TABLE bids (
    id                  BIGSERIAL PRIMARY KEY,
    auction_id          BIGINT      NOT NULL REFERENCES auctions (id),
    auction_player_id   BIGINT      NOT NULL REFERENCES auction_players (id),
    team_id             BIGINT      NOT NULL REFERENCES teams (id),
    captain_user_id     BIGINT      NOT NULL REFERENCES users (id),
    bid_amount          BIGINT      NOT NULL,
    bid_sequence        BIGINT      NOT NULL,
    request_id          VARCHAR(64) NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_bid_sequence UNIQUE (auction_player_id, bid_sequence),
    CONSTRAINT uq_bid_request UNIQUE (request_id),
    CONSTRAINT ck_bid_positive CHECK (bid_amount > 0)
);

CREATE INDEX idx_bids_auction_created ON bids (auction_id, created_at DESC);
CREATE INDEX idx_bids_player_sequence ON bids (auction_player_id, bid_sequence DESC);
CREATE INDEX idx_bids_captain ON bids (captain_user_id, created_at DESC);
CREATE INDEX idx_bids_team ON bids (team_id);

CREATE TABLE team_players (
    id                  BIGSERIAL PRIMARY KEY,
    auction_id          BIGINT NOT NULL REFERENCES auctions (id),
    team_id             BIGINT NOT NULL REFERENCES teams (id),
    player_id           BIGINT NOT NULL REFERENCES players (id),
    auction_player_id   BIGINT NOT NULL UNIQUE REFERENCES auction_players (id),
    purchase_price      BIGINT NOT NULL,
    purchased_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_team_player_allocation UNIQUE (auction_id, player_id),
    CONSTRAINT ck_purchase_positive CHECK (purchase_price > 0)
);

CREATE INDEX idx_team_players_team ON team_players (auction_id, team_id);

CREATE TABLE auction_events (
    id                  BIGSERIAL PRIMARY KEY,
    auction_id          BIGINT      NOT NULL REFERENCES auctions (id),
    auction_player_id   BIGINT REFERENCES auction_players (id),
    event_type          VARCHAR(40) NOT NULL,
    actor_user_id       BIGINT REFERENCES users (id),
    event_data          JSONB       NOT NULL DEFAULT '{}'::jsonb,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_auction_events_auction_created ON auction_events (auction_id, created_at DESC);

CREATE TABLE processed_bid_requests (
    id                BIGSERIAL PRIMARY KEY,
    request_id        VARCHAR(64) NOT NULL,
    auction_id        BIGINT      NOT NULL REFERENCES auctions (id),
    captain_user_id   BIGINT      NOT NULL REFERENCES users (id),
    outcome           VARCHAR(20) NOT NULL,
    reason_code       VARCHAR(40),
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_processed_request UNIQUE (request_id),
    CONSTRAINT ck_processed_outcome CHECK (outcome IN ('ACCEPTED', 'REJECTED'))
);

CREATE INDEX idx_processed_bid_captain ON processed_bid_requests (captain_user_id, created_at DESC);

CREATE TABLE refresh_tokens (
    id           BIGSERIAL PRIMARY KEY,
    user_id      BIGINT       NOT NULL REFERENCES users (id),
    token_hash   VARCHAR(128) NOT NULL,
    expires_at   TIMESTAMPTZ  NOT NULL,
    revoked      BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_refresh_hash UNIQUE (token_hash)
);

CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id);
