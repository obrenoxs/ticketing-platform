package dev.obrenoxs.ticketing.auth.internal.service;

interface EmailVerificationNotifier {
    void send(String email, String name, String verificationLink);
}
