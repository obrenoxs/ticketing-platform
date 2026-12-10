package dev.obrenoxs.ticketing.auth.internal.dto;

import dev.obrenoxs.ticketing.auth.internal.service.IssuedAccessToken;
import dev.obrenoxs.ticketing.auth.internal.service.IssuedRefreshToken;

import java.time.Instant;

public record TokenResponse(String accessToken, String tokenType, Instant expiresAt,
                            String refreshToken, Instant refreshExpiresAt) {

    public static TokenResponse of(IssuedAccessToken access, IssuedRefreshToken refresh) {
        return new TokenResponse(access.value(), "Bearer", access.expiresAt(),
                refresh.value(), refresh.expiresAt());
    }
}