package dev.obrenoxs.ticketing.platform.internal;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@ConditionalOnSchedulingEnabled
class SchedulingConfig {
}