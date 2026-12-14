package sn.parkimarket.common.storage;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Le stockage de fichiers ne suit pas les transactions : on agit une fois leur issue connue. */
public final class Uploads {

    private Uploads() {}

    public static void afterRollback(Runnable action) {
        after(TransactionSynchronization.STATUS_ROLLED_BACK, action);
    }

    public static void afterCommit(Runnable action) {
        after(TransactionSynchronization.STATUS_COMMITTED, action);
    }

    private static void after(int outcome, Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == outcome) {
                    action.run();
                }
            }
        });
    }
}
