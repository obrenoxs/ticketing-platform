package dev.obrenoxs.ticketing.auth.internal.security;

record EncryptedCpf(byte[] bytes, int keyVersion) {}