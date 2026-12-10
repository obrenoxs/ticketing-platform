package dev.obrenoxs.ticketing.auth.internal.service;

public interface EmailVerificationNotifier {
    void send(String email, String name, String verificationLink);
}
