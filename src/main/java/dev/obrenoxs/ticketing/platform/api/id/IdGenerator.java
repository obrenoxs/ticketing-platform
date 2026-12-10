package dev.obrenoxs.ticketing.platform.api.id;

import java.util.UUID;

public interface IdGenerator {
    UUID next();
}
