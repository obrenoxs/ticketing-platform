package dev.obrenoxs.ticketing.platform.api.scheduling;

import java.time.Duration;

public interface ScheduledJob {

    String name();

    Duration interval();

    void run();
}