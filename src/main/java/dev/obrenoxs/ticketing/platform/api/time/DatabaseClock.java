package dev.obrenoxs.ticketing.platform.api.time;

import java.time.Instant;

public interface DatabaseClock {
    Instant now();
}