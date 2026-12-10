package dev.obrenoxs.ticketing.platform.internal.id;

import com.github.f4b6a3.uuid.UuidCreator;
import java.util.UUID;

import dev.obrenoxs.ticketing.platform.api.id.IdGenerator;
import org.springframework.stereotype.Component;

@Component
class UuidV7IdGenerator implements IdGenerator {

    @Override
    public UUID next() {
        return UuidCreator.getTimeOrderedEpoch();
    }
}
