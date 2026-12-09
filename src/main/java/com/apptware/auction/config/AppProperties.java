package com.apptware.auction.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private final Jwt jwt = new Jwt();
    private final Admin admin = new Admin();
    private final Storage storage = new Storage();
    private final Cors cors = new Cors();
    private final RateLimit rateLimit = new RateLimit();
    private final Scheduling scheduling = new Scheduling();

    @Getter
    @Setter
    public static class Jwt {
        private String secret;
        private long accessTokenMinutes = 15;
        private long refreshTokenDays = 7;
    }

    @Getter
    @Setter
    public static class Admin {
        private boolean seedEnabled = true;
        private String fullName = "Auction Admin";
        private String email = "admin@apptware.com";
        private String password = "Admin@12345";
    }

    @Getter
    @Setter
    public static class Storage {
        private String location = "./uploads";
    }

    @Getter
    @Setter
    public static class Cors {
        private String allowedOrigins = "http://localhost:5173";
    }

    @Getter
    @Setter
    public static class RateLimit {
        private int bidsPerSecond = 8;
    }

    @Getter
    @Setter
    public static class Scheduling {
        private boolean enabled = true;
        private long fixedDelayMs = 1000;
    }
}
