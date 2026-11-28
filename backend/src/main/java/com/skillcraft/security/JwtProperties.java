package com.skillcraft.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "skillcraft.jwt")
public record JwtProperties(
        String issuer,
        String secret,
        long accessTokenMinutes,
        long sessionIdleTimeoutMinutes,
        long sessionAbsoluteTimeoutDays,
        long activityWriteThrottleMinutes,
        String refreshCookieName,
        boolean refreshCookieSecure
) {
}
