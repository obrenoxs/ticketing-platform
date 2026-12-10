package dev.obrenoxs.ticketing.auth.internal.security;

public record EncryptedCpf(byte[] bytes, int keyVersion) {}