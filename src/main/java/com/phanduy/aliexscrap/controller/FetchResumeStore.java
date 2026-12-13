package com.phanduy.aliexscrap.controller;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.phanduy.aliexscrap.config.Configs;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Lượt lấy thông tin sản phẩm dừng vì hết quota request trong ngày, chờ có quota để tự chạy tiếp
 * (kể cả khi tắt app rồi mở lại). Mỗi luồng một file JSON trong thư mục FetchResume (cạnh SearchSessions,
 * không nằm trong thư mục cache nên Clear Cache không xoá):
 * <ul>
 *     <li>{@link LocalRun}: Run Local Product (file ids có sẵn).</li>
 *     <li>{@link SearchFetch}: Run của phần Search (các file còn trong SearchResults).</li>
 *     <li>{@link Extension}: chrome extension (các trang còn trong extension cache).</li>
 * </ul>
 */
public final class FetchResumeStore {

    private static final String DIR_NAME = "FetchResume";
    private static final String LOCAL_RUN = "local-run.json";
    private static final String SEARCH_FETCH = "search-fetch.json";
    private static final String EXTENSION = "extension.json";

    private static final Gson GSON = new GsonBuilder().create();

    private FetchResumeStore() {
    }

    /** Ngày của cache sản phẩm (ddMMyyyy), cùng dạng với khoá cache của ProcessCrawlRapidNoCrawlThread. */
    public static String today() {
        return new SimpleDateFormat("ddMMyyyy").format(new Date());
    }

    /** Run Local Product đang chờ quota: chạy tiếp các trang chưa xong của file, cùng signature và cùng cache. */
    public static class LocalRun {
        public String filePath;
        public String signature;
        public String sheetId;
        public String region;
        public String locale;
        public String cacheName;
        public String cacheDate;
        public boolean ignoreCache;
        public int totalProducts;
        /** Số trang của file (page number) đã chạy xong và đã ghi file. */
        public List<String> donePages = new ArrayList<>();
        /** Id đã lấy thành công / lỗi, để tiến độ không đếm lại khi chạy tiếp. */
        public List<String> successIds = new ArrayList<>();
        public List<String> failIds = new ArrayList<>();

        public String fileName() {
            return filePath == null ? "" : new File(filePath).getName();
        }
    }

    /** Run của phần Search đang chờ quota: chạy lại các file còn trong SearchResults của Output Folder này. */
    public static class SearchFetch {
        public String outputFolder;
        public boolean ignoreCache;
        public String cacheDate;
    }

    /** Chrome extension đang chờ quota: chạy lại các trang còn trong extension cache. */
    public static class Extension {
        public String cacheDate;
    }

    public static LocalRun loadLocalRun() {
        return read(LOCAL_RUN, LocalRun.class);
    }

    public static void saveLocalRun(LocalRun state) {
        write(LOCAL_RUN, state);
    }

    public static void clearLocalRun() {
        delete(LOCAL_RUN);
    }

    public static SearchFetch loadSearchFetch() {
        return read(SEARCH_FETCH, SearchFetch.class);
    }

    public static void saveSearchFetch(SearchFetch state) {
        write(SEARCH_FETCH, state);
    }

    public static void clearSearchFetch() {
        delete(SEARCH_FETCH);
    }

    public static Extension loadExtension() {
        return read(EXTENSION, Extension.class);
    }

    public static void saveExtension(Extension state) {
        write(EXTENSION, state);
    }

    public static void clearExtension() {
        delete(EXTENSION);
    }

    private static File dir() {
        String base = Configs.CACHE_DIR != null ? Configs.CACHE_DIR
                : System.getProperty("user.home") + File.separator + ".aliexscrap";
        return new File(base, DIR_NAME);
    }

    private static <T> T read(String name, Class<T> type) {
        File f = new File(dir(), name);
        if (!f.isFile()) return null;
        try {
            return GSON.fromJson(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8), type);
        } catch (Exception e) {
            System.out.println("FetchResumeStore: cannot read " + f + ": " + e.getMessage());
            return null;
        }
    }

    private static void write(String name, Object state) {
        File dir = dir();
        try {
            if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("cannot create " + dir);
            File target = new File(dir, name);
            File tmp = new File(dir, name + ".tmp");
            Files.write(tmp.toPath(), GSON.toJson(state).getBytes(StandardCharsets.UTF_8));
            try {
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicFailed) {
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            System.out.println("FetchResumeStore: cannot save " + name + ": " + e.getMessage());
        }
    }

    private static void delete(String name) {
        File f = new File(dir(), name);
        if (f.exists() && !f.delete()) {
            System.out.println("FetchResumeStore: cannot delete " + f);
        }
    }
}
