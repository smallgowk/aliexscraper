package com.phanduy.aliexscrap.search;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.phanduy.aliexscrap.config.Configs;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Lưu các lượt Search Products đang dở vào {@code <thư mục dữ liệu tool>/SearchSessions/<jobId>.json}.
 * Bản lưu quá {@link #MAX_AGE_DAYS} ngày (server cũng không cho chạy tiếp nữa) hoặc hỏng thì bị bỏ.
 */
public class SearchSessionStore {
    public static final int MAX_AGE_DAYS = 30;
    private static final String DIR_NAME = "SearchSessions";

    private final File dir;
    private final Gson gson = new GsonBuilder().create();

    public SearchSessionStore(File dir) {
        this.dir = dir;
    }

    public static SearchSessionStore defaultStore() {
        String base = Configs.CACHE_DIR != null ? Configs.CACHE_DIR
                : System.getProperty("user.home") + File.separator + ".aliexscrap";
        return new SearchSessionStore(new File(base, DIR_NAME));
    }

    private File fileOf(String jobId) {
        return new File(dir, jobId.replaceAll("[^A-Za-z0-9_-]", "_") + ".json");
    }

    /** Ghi đè bản lưu của job (ghi file tạm rồi đổi tên, để tắt app giữa chừng không làm hỏng file). */
    public synchronized void save(SavedSearchSession session) throws IOException {
        if (session == null || session.jobId == null || session.jobId.isEmpty()) return;
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("cannot create " + dir);
        session.updatedAt = System.currentTimeMillis();
        File target = fileOf(session.jobId);
        File tmp = new File(dir, target.getName() + ".tmp");
        Files.write(tmp.toPath(), gson.toJson(session).getBytes(StandardCharsets.UTF_8));
        try {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public synchronized SavedSearchSession load(String jobId) {
        if (jobId == null || jobId.isEmpty()) return null;
        return read(fileOf(jobId));
    }

    public synchronized void delete(String jobId) {
        if (jobId == null || jobId.isEmpty()) return;
        File f = fileOf(jobId);
        if (f.exists()) f.delete();
    }

    /** Mọi bản lưu còn dùng được, mới nhất trước. */
    public synchronized List<SavedSearchSession> loadAll() {
        List<SavedSearchSession> result = new ArrayList<>();
        File[] files = dir.listFiles(f -> f.isFile() && f.getName().endsWith(".json"));
        if (files == null) return result;
        long oldest = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(MAX_AGE_DAYS);
        for (File f : files) {
            SavedSearchSession s = read(f);
            if (s == null || s.jobId == null || s.updatedAt < oldest) {
                f.delete();
                continue;
            }
            result.add(s);
        }
        result.sort(Comparator.comparingLong((SavedSearchSession s) -> s.updatedAt).reversed());
        return result;
    }

    private SavedSearchSession read(File f) {
        if (!f.isFile()) return null;
        try {
            SavedSearchSession s = gson.fromJson(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8),
                    SavedSearchSession.class);
            if (s == null) return null;
            if (s.seenIds == null) s.seenIds = new ArrayList<>();
            if (s.seenAdIds == null) s.seenAdIds = new ArrayList<>();
            if (s.buffer == null) s.buffer = new ArrayList<>();
            if (s.adBuffer == null) s.adBuffer = new ArrayList<>();
            return s;
        } catch (Exception e) {
            return null;
        }
    }
}
