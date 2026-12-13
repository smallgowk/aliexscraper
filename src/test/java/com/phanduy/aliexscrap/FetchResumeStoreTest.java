package com.phanduy.aliexscrap;

import com.phanduy.aliexscrap.config.Configs;
import com.phanduy.aliexscrap.controller.FetchResumeStore;
import com.phanduy.aliexscrap.model.aliex.store.AliexStoreInfo;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.util.Arrays;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

/** Lượt lấy sản phẩm dừng vì hết quota được lưu lại để tự chạy tiếp (kể cả khi tắt app rồi mở lại). */
class FetchResumeStoreTest {

    @TempDir
    File tmp;
    private String oldCacheDir;

    @BeforeEach
    void useTempDir() {
        oldCacheDir = Configs.CACHE_DIR;
        Configs.CACHE_DIR = tmp.getAbsolutePath();
    }

    @AfterEach
    void restoreDir() {
        Configs.CACHE_DIR = oldCacheDir;
    }

    @Test
    void localRun_savedThenLoaded_thenCleared() {
        assertNull(FetchResumeStore.loadLocalRun());
        FetchResumeStore.LocalRun run = new FetchResumeStore.LocalRun();
        run.filePath = "D:\\ids\\shop.xlsx";
        run.signature = "shop_20261212230000";
        run.cacheName = "Local_shop";
        run.cacheDate = "12122026";
        run.region = "US";
        run.ignoreCache = true;
        run.totalProducts = 300;
        run.donePages = Arrays.asList("1", "2");
        run.successIds = Arrays.asList("10", "11");
        run.failIds = Arrays.asList("12");
        FetchResumeStore.saveLocalRun(run);

        FetchResumeStore.LocalRun loaded = FetchResumeStore.loadLocalRun();
        assertNotNull(loaded);
        assertEquals("shop.xlsx", loaded.fileName());
        assertEquals("shop_20261212230000", loaded.signature);
        assertEquals("12122026", loaded.cacheDate);
        assertTrue(loaded.ignoreCache);
        assertEquals(300, loaded.totalProducts);
        assertEquals(Arrays.asList("1", "2"), loaded.donePages);
        assertEquals(Arrays.asList("10", "11"), loaded.successIds);
        assertEquals(Arrays.asList("12"), loaded.failIds);

        FetchResumeStore.clearLocalRun();
        assertNull(FetchResumeStore.loadLocalRun());
    }

    @Test
    void searchFetchAndExtension_areKeptSeparately() {
        FetchResumeStore.SearchFetch fetch = new FetchResumeStore.SearchFetch();
        fetch.outputFolder = "D:\\Out";
        fetch.cacheDate = "12122026";
        FetchResumeStore.saveSearchFetch(fetch);
        FetchResumeStore.Extension ext = new FetchResumeStore.Extension();
        ext.cacheDate = "11122026";
        FetchResumeStore.saveExtension(ext);

        assertEquals("D:\\Out", FetchResumeStore.loadSearchFetch().outputFolder);
        assertEquals("11122026", FetchResumeStore.loadExtension().cacheDate);

        FetchResumeStore.clearSearchFetch();
        assertNull(FetchResumeStore.loadSearchFetch());
        assertNotNull(FetchResumeStore.loadExtension());
    }

    @Test
    void storeIsOutsideTheProductCacheFolder() {
        FetchResumeStore.saveExtension(new FetchResumeStore.Extension());
        // Clear Cache xoá thư mục CacheAliex: lượt đang chờ quota không bị mất theo
        assertTrue(new File(tmp, "FetchResume/extension.json").isFile());
        assertFalse(new File(tmp, Configs.CACHE_DIRECTORY).exists());
    }

    @Test
    void resumedRun_usesTheCacheOfTheDayItStarted() {
        AliexStoreInfo info = new AliexStoreInfo();
        info.setStoreSign("store_US_EN");
        HashMap<String, String> params = new HashMap<>();
        String resumed = info.getKeyCache(params, "12122026");
        assertTrue(resumed.startsWith("store_US_EN_12122026_"), resumed);
        assertEquals(info.getKeyCache(params, null), info.getKeyCache(params),
                "no date = today, same as before");
        assertTrue(info.getKeyCache(params).contains("_" + FetchResumeStore.today() + "_"));
    }
}
