package com.dudal.minecraftchat.util;

import android.os.Process;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Creates low-priority pools whose idle threads release their stack memory. */
public final class BackgroundExecutors {
    private static final long IDLE_TIMEOUT_SECONDS = 30L;

    private BackgroundExecutors() {}

    public static ExecutorService fixed(String name, int threads) {
        return fixed(name, threads, Process.THREAD_PRIORITY_BACKGROUND);
    }

    /**
     * Creates a pool for short user-triggered work such as sending chat.
     * These tasks must not be starved by bulk chunk processing.
     */
    public static ExecutorService interactive(String name, int threads) {
        return fixed(name, threads, Process.THREAD_PRIORITY_DEFAULT);
    }

    /**
     * Runs the newest queued work first.  This is useful for paged UI content:
     * after the user changes pages, visible work should not wait behind an
     * abandoned page's image requests.
     */
    public static ExecutorService latestFirst(String name, int threads) {
        if (threads < 1) {
            throw new IllegalArgumentException("threads must be positive");
        }
        LinkedBlockingDeque<Runnable> queue =
                new LinkedBlockingDeque<>() {
                    @Override
                    public boolean offer(Runnable task) {
                        return offerFirst(task);
                    }
                };
        ThreadPoolExecutor executor = new ThreadPoolExecutor(
                threads,
                threads,
                IDLE_TIMEOUT_SECONDS,
                TimeUnit.SECONDS,
                queue,
                threadFactory(name, Process.THREAD_PRIORITY_BACKGROUND));
        executor.allowCoreThreadTimeOut(true);
        return executor;
    }

    private static ExecutorService fixed(String name, int threads, int threadPriority) {
        if (threads < 1) {
            throw new IllegalArgumentException("threads must be positive");
        }
        ThreadPoolExecutor executor = new ThreadPoolExecutor(
                threads,
                threads,
                IDLE_TIMEOUT_SECONDS,
                TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(),
                threadFactory(name, threadPriority));
        executor.allowCoreThreadTimeOut(true);
        return executor;
    }

    public static ScheduledExecutorService scheduled(String name) {
        ScheduledThreadPoolExecutor executor = new ScheduledThreadPoolExecutor(
                1, threadFactory(name, Process.THREAD_PRIORITY_BACKGROUND));
        executor.setKeepAliveTime(IDLE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        executor.allowCoreThreadTimeOut(true);
        executor.setRemoveOnCancelPolicy(true);
        return executor;
    }

    private static ThreadFactory threadFactory(String name, int threadPriority) {
        AtomicInteger sequence = new AtomicInteger();
        return task -> new Thread(() -> {
            try {
                Process.setThreadPriority(threadPriority);
            } catch (RuntimeException ignored) {
                // Priority changes are an optimization; never block the task.
            }
            task.run();
        }, "MinecraftChat-" + name + "-" + sequence.incrementAndGet());
    }
}
