package dev.obrenoxs.ticketing.auth.internal.job;

import dev.obrenoxs.ticketing.auth.internal.repository.EmailVerificationTokenRepository;
import dev.obrenoxs.ticketing.auth.internal.repository.RefreshTokenRepository;
import dev.obrenoxs.ticketing.platform.api.config.AppProperties;
import dev.obrenoxs.ticketing.platform.api.scheduling.ScheduledJob;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
class ExpiredTokensCleanupJob implements ScheduledJob {

    private static final Logger log = LoggerFactory.getLogger(ExpiredTokensCleanupJob.class);

    private final RefreshTokenRepository refreshTokens;
    private final EmailVerificationTokenRepository verificationTokens;
    private final double retentionSeconds;
    private final Duration interval;

    ExpiredTokensCleanupJob(RefreshTokenRepository refreshTokens,
                            EmailVerificationTokenRepository verificationTokens,
                            AppProperties props) {
        this.refreshTokens = refreshTokens;
        this.verificationTokens = verificationTokens;
        this.retentionSeconds = props.cleanup().tokenRetention().toMillis() / 1000.0;
        this.interval = props.cleanup().interval();
    }

    @Override
    public String name() {
        return "auth-expired-tokens-cleanup";
    }

    @Override
    public Duration interval() {
        return interval;
    }

    @Override
    public void run() {
        int refresh = refreshTokens.deleteExpiredOlderThan(retentionSeconds);
        int verification = verificationTokens.deleteExpiredOlderThan(retentionSeconds);
        if (refresh + verification > 0) {
            log.info("Deleted {} expired refresh token(s) and {} expired verification token(s)",
                    refresh, verification);
        }
    }
}