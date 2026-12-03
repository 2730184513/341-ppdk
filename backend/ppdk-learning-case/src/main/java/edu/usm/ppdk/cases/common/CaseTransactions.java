package edu.usm.ppdk.cases.common;

import edu.usm.ppdk.types.exception.StorageFailure;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

/** Each case owns a complete transaction. Retry only transient failures known to have rolled back. */
@Component
@Profile("db")
public final class CaseTransactions {
    private final TransactionTemplate transaction;
    public CaseTransactions(PlatformTransactionManager manager) {
        transaction = new TransactionTemplate(manager);
        transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }
    public <T> T execute(Supplier<T> action) {
        for (int attempt=0;;attempt++) {
            try { return transaction.execute(status -> action.get()); }
            catch (StorageFailure failure) {
                if (failure.kind()!=StorageFailure.Kind.RETRYABLE || attempt>=2) throw failure;
                try { Thread.sleep(ThreadLocalRandom.current().nextLong(10,31)); }
                catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt(); throw new StorageFailure(StorageFailure.Kind.RETRYABLE, interrupted);
                }
            } catch (TransactionException failure) { throw new StorageFailure(StorageFailure.Kind.UNAVAILABLE, failure); }
        }
    }
}
