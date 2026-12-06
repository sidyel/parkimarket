package sn.parkimarket;

import java.time.Duration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/** Attend la fin des envois asynchrones, pour qu'un message tardif ne tombe pas dans le test suivant. */
public final class AsyncWork {

    private AsyncWork() {}

    public static void awaitIdle(ThreadPoolTaskExecutor executor) throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while ((executor.getActiveCount() > 0
                        || !executor.getThreadPoolExecutor().getQueue().isEmpty())
                && System.nanoTime() < deadline) {
            Thread.sleep(20);
        }
    }
}
