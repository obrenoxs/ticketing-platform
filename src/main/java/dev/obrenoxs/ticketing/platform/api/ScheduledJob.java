package dev.obrenoxs.ticketing.platform.api;

import java.time.Duration;

public interface ScheduledJob {

    String name();

    Duration interval();

    void run();
}