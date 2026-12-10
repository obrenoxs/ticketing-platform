package dev.obrenoxs.ticketing.platform.internal.idempotency;

import dev.obrenoxs.ticketing.platform.api.config.AppProperties;
import dev.obrenoxs.ticketing.platform.api.idempotency.IdempotencyKeyInUseException;
import dev.obrenoxs.ticketing.platform.api.idempotency.IdempotencyKeyReuseException;
import dev.obrenoxs.ticketing.platform.api.idempotency.IdempotentExecutor;
import dev.obrenoxs.ticketing.platform.api.idempotency.IdempotentResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Arrays;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

@Service
class IdempotentExecutorImpl implements IdempotentExecutor {

    private final IdempotencyKeyStore store;
    private final JsonMapper json;
    private final Duration inProgressTimeout;
    private final TransactionTemplate separateTx;
    private final TransactionTemplate workTx;

    IdempotentExecutorImpl(IdempotencyKeyStore store, JsonMapper json,
                           AppProperties props, PlatformTransactionManager txManager) {
        this.store = store;
        this.json = json;
        this.inProgressTimeout = props.idempotency().inProgressTimeout();
        this.separateTx = new TransactionTemplate(txManager);
        this.separateTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.workTx = new TransactionTemplate(txManager);
    }

    @Override
    public <T> IdempotentResponse<T> execute(UUID accountId, UUID key, String operation,
                                             Object request, int successStatus,
                                             Class<T> responseType, Supplier<T> action) {
        byte[] hash = hash(request);

        boolean won = inSeparateTx(() -> store.insertInProgress(accountId, key, operation, hash));
        if (!won) {
            StoredKey stored = store.find(accountId, key, inProgressTimeout)
                    .orElseThrow(() -> new IdempotencyKeyInUseException("Key state changed, retry"));

            if (!stored.operation().equals(operation) || !Arrays.equals(stored.requestHash(), hash)) {
                throw new IdempotencyKeyReuseException();
            }
            if (stored.status() == IdempotencyStatus.COMPLETED) {
                return replay(stored, responseType);
            }
            if (!stored.abandoned()) {
                throw new IdempotencyKeyInUseException("Request with this key is in progress");
            }
            boolean retaken = inSeparateTx(() -> store.retakeIfAbandoned(accountId, key, inProgressTimeout));
            if (!retaken) {
                throw new IdempotencyKeyInUseException("Request with this key is in progress");
            }
        }
        return run(accountId, key, successStatus, action);
    }

    private <T> IdempotentResponse<T> run(UUID accountId, UUID key, int successStatus, Supplier<T> action) {
        try {
            return workTx.execute(status -> {
                T result = action.get();
                String body = result == null ? null : json.writeValueAsString(result);
                if (!store.complete(accountId, key, successStatus, body)) {
                    throw new IdempotencyKeyInUseException("Key was taken over by another request");
                }
                return new IdempotentResponse<>(successStatus, result, false);
            });
        } catch (IdempotencyKeyInUseException e) {
            throw e;
        } catch (RuntimeException e) {
            separateTx.executeWithoutResult(status -> store.release(accountId, key));
            throw e;
        }
    }

    private <T> IdempotentResponse<T> replay(StoredKey stored, Class<T> responseType) {
        T body = stored.responseBody() == null ? null
                : json.readValue(stored.responseBody(), responseType);
        return new IdempotentResponse<>(stored.responseStatus(), body, true);
    }

    private boolean inSeparateTx(BooleanSupplier operation) {
        return Boolean.TRUE.equals(separateTx.execute(status -> operation.getAsBoolean()));
    }

    private byte[] hash(Object request) {
        try {
            byte[] body = request == null ? new byte[0] : json.writeValueAsBytes(request);
            return MessageDigest.getInstance("SHA-256").digest(body);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}