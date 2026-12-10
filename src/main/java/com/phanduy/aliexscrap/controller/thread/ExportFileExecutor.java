package com.phanduy.aliexscrap.controller.thread;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public class ExportFileExecutor {

    private static ExecutorService executor = null;

    public static void initExecutor(int threads) {
        executor = Executors.newFixedThreadPool(1);
    }

    public static void executeAsync(Runnable task) {
        ensureExecutor();
        executor.submit(task);
    }

    public static void shutdown() {
        executor.shutdown();
    }

    public static void shutdownNow() {
        executor.shutdownNow();
    }

    public static void executeThread(Thread thread) {
        ensureExecutor();
        executor.submit(() -> {
            thread.start();
            try {
                thread.join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
    }

    /**
     * Chờ các file đã gửi trước đó ghi xong. Executor chỉ có 1 thread (chạy lần lượt), nên một task rỗng gửi sau
     * chạy xong nghĩa là mọi task trước nó đã xong.
     * @return false nếu quá thời gian chờ hoặc executor đã bị dừng
     */
    public static boolean awaitPending(long timeoutMs) throws InterruptedException {
        Future<?> marker;
        synchronized (ExportFileExecutor.class) {
            ensureExecutor();
            marker = executor.submit(() -> { });
        }
        try {
            marker.get(timeoutMs, TimeUnit.MILLISECONDS);
            return true;
        } catch (ExecutionException | TimeoutException | java.util.concurrent.CancellationException e) {
            return false;
        }
    }

    private static void ensureExecutor() {
        if (executor == null || executor.isShutdown() || executor.isTerminated()) {
            executor = Executors.newFixedThreadPool(1);
        }
    }
}
