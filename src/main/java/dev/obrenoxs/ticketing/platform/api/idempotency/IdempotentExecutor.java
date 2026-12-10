package dev.obrenoxs.ticketing.platform.api.idempotency;

import java.util.UUID;
import java.util.function.Supplier;

public interface IdempotentExecutor {

    <T> IdempotentResponse<T> execute(UUID accountId, UUID key, String operation,
                                      Object request, int successStatus,
                                      Class<T> responseType, Supplier<T> action);
}