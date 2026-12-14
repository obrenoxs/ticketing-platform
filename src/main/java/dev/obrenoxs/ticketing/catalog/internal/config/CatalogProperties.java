package dev.obrenoxs.ticketing.catalog.internal.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Validated
@ConfigurationProperties(prefix = "app.catalog")
public record CatalogProperties(@Valid @NotNull @DefaultValue ReferenceCache referenceCache) {

    public record ReferenceCache(
            @NotNull @DefaultValue("1h") Duration softTtl,
            @NotNull @DefaultValue("24h") Duration hardTtl) {}
}
