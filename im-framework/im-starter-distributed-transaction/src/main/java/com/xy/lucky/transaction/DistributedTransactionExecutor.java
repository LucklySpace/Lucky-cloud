package com.xy.lucky.transaction;

import org.apache.seata.core.context.RootContext;
import org.apache.seata.tm.api.GlobalTransaction;
import org.apache.seata.tm.api.GlobalTransactionContext;

import java.util.Objects;
import java.util.function.Supplier;

/** Programmatic Seata boundary for use cases that cannot use {@code @GlobalTransactional}. */
public final class DistributedTransactionExecutor {

    private final DistributedTransactionProperties properties;
    private final Supplier<GlobalTransaction> transactionFactory;

    public DistributedTransactionExecutor(DistributedTransactionProperties properties) {
        this(properties, GlobalTransactionContext::createNew);
    }

    DistributedTransactionExecutor(
            DistributedTransactionProperties properties,
            Supplier<GlobalTransaction> transactionFactory) {
        this.properties = Objects.requireNonNull(properties, "properties");
        this.transactionFactory = Objects.requireNonNull(transactionFactory, "transactionFactory");
    }

    public <T> T execute(String operationName, TransactionCallback<T> callback) throws Exception {
        Objects.requireNonNull(callback, "callback");
        if (operationName == null || operationName.isBlank()) {
            throw new IllegalArgumentException("operationName must not be blank");
        }
        if (RootContext.inGlobalTransaction()) {
            return callback.execute();
        }
        GlobalTransaction transaction = transactionFactory.get();
        String namePrefix = properties.getNamePrefix();
        if (namePrefix == null || namePrefix.isBlank()) {
            throw new IllegalStateException("lucky.im.transaction.name-prefix must not be blank");
        }
        String transactionName = namePrefix + ":" + operationName;
        long timeoutMillis = Objects.requireNonNull(
                properties.getTimeout(), "lucky.im.transaction.timeout must not be null").toMillis();
        if (timeoutMillis <= 0 || timeoutMillis > Integer.MAX_VALUE) {
            throw new IllegalStateException("lucky.im.transaction.timeout must be between 1ms and 2147483647ms");
        }
        transaction.begin((int) timeoutMillis, transactionName);
        try {
            T result = callback.execute();
            transaction.commit();
            return result;
        } catch (Exception | Error failure) {
            try {
                transaction.rollback();
            } catch (Exception | Error rollbackFailure) {
                failure.addSuppressed(rollbackFailure);
            }
            if (failure instanceof Exception exception) {
                throw exception;
            }
            throw (Error) failure;
        }
    }

    public String currentXid() {
        return RootContext.getXID();
    }

    @FunctionalInterface
    public interface TransactionCallback<T> {
        T execute() throws Exception;
    }
}
