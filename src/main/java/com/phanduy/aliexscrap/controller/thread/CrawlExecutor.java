package com.phanduy.aliexscrap.controller.thread;

import com.phanduy.aliexscrap.controller.transform.ProcessStoreInfoSvs;

import java.util.HashSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class CrawlExecutor {

    private static ExecutorService executor = null;
    public static int maxThread = 1;

    public static HashSet<String> bannedSignature = new HashSet<>();
    public static boolean isAuthen = true;
    public static boolean isStop = true;
    // Tăng mỗi lần Stop: thread tạo trước lần Stop đó sẽ tự dừng, kể cả khi isStop đã được bật lại bởi lần chạy mới
    private static volatile int runGeneration = 0;

    public static int getRunGeneration() {
        return runGeneration;
    }

    public static boolean isStopRequested(int generation) {
        return isStop || generation != runGeneration;
    }

    public static void initExecutor(int threads) {
        maxThread = threads;
        executor = Executors.newFixedThreadPool(maxThread);
        System.out.println("Inited executor with max thead " + maxThread + " - " + threads);
    }

    public static void executeAsync(Runnable task) {
        ensureExecutor();
        executor.submit(task);
    }

    public static void shutdown() {
        executor.shutdown();
    }

    public static void shutdownNow() {
        ProcessStoreInfoSvs.clearMapData();
        isStop = true;
        runGeneration++;
        executor.shutdownNow();
    }

    public static void addSignatureToBanned(String signature) {
        bannedSignature.add(signature);
    }

    public static boolean isBannedSignature(String signature) {
        return bannedSignature.contains(signature);
    }

    public static String checkState(String signature) {
        if (!isAuthen) {
            return "Auth";
        } else {
            if (isBannedSignature(signature)) {
                return "Post.";
            } else {
                return null;
            }
        }
    }

    public static void executeThread(Thread thread) {
        executeThread(thread, null);
    }

    /**
     * @param onDone chạy sau khi thread kết thúc (kể cả lỗi). Không chạy nếu task bị huỷ khi còn trong hàng đợi.
     */
    public static void executeThread(Thread thread, Runnable onDone) {
        ensureExecutor();
        isStop = false;
        executor.submit(() -> {
            try {
                thread.start();
                thread.join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                if (onDone != null) {
                    try {
                        onDone.run();
                    } catch (Exception ignore) { }
                }
            }
        });
    }

    private static void ensureExecutor() {
        if (executor == null || executor.isShutdown() || executor.isTerminated()) {
            executor = Executors.newFixedThreadPool(maxThread);
        }
    }
}
