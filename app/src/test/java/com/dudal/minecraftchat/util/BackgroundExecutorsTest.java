package com.dudal.minecraftchat.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadPoolExecutor;

import org.junit.Test;

public final class BackgroundExecutorsTest {
    @Test
    public void fixedPoolReleasesIdleCoreThreads() {
        ExecutorService service = BackgroundExecutors.fixed("test", 2);
        try {
            ThreadPoolExecutor executor = (ThreadPoolExecutor) service;
            assertEquals(2, executor.getCorePoolSize());
            assertEquals(2, executor.getMaximumPoolSize());
            assertTrue(executor.allowsCoreThreadTimeOut());
        } finally {
            service.shutdownNow();
        }
    }

    @Test
    public void interactivePoolAlsoReleasesIdleCoreThreads() {
        ExecutorService service = BackgroundExecutors.interactive("interactive-test", 1);
        try {
            ThreadPoolExecutor executor = (ThreadPoolExecutor) service;
            assertEquals(1, executor.getCorePoolSize());
            assertEquals(1, executor.getMaximumPoolSize());
            assertTrue(executor.allowsCoreThreadTimeOut());
        } finally {
            service.shutdownNow();
        }
    }

    @Test
    public void scheduledPoolReleasesIdleThreadAndRemovesCancelledTasks() {
        ScheduledExecutorService service = BackgroundExecutors.scheduled("scheduled-test");
        try {
            ScheduledThreadPoolExecutor executor = (ScheduledThreadPoolExecutor) service;
            assertEquals(1, executor.getCorePoolSize());
            assertTrue(executor.allowsCoreThreadTimeOut());
            assertTrue(executor.getRemoveOnCancelPolicy());
        } finally {
            service.shutdownNow();
        }
    }
}
