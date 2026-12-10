package dev.obrenoxs.ticketing.auth.internal.service;

import java.time.Instant;

public record IssuedAccessToken(String value, Instant expiresAt) {}