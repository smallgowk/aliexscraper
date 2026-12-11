package com.phanduy.aliexscrap.search;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class SearchSessionStoreTest {

    @TempDir
    File dir;

    private static SavedSearchSession session(String jobId) {
        SavedSearchSession s = new SavedSearchSession();
        s.jobId = jobId;
        s.keyword = "iphone case";
        s.filePrefix = "iphone case_20261210093105";
        s.lastStatus = "PAUSED";
        s.pauseReason = "DAILY_LIMIT";
        s.seenIds.addAll(Arrays.asList("3256810253104496", "3256808609989596"));
        s.buffer.add(new String[]{"3256813351094186", "Title \"5.4\" OLED\"", "https://x/a.jpg", "", ""});
        s.filePage = 50;
        s.totalSaved = 3000;
        return s;
    }

    @Test
    void saveThenLoad_keepsEverything() throws Exception {
        SearchSessionStore store = new SearchSessionStore(new File(dir, "SearchSessions"));
        store.save(session("65f0a1b2c3d4e5f6a7b8c9d0"));

        SavedSearchSession back = store.load("65f0a1b2c3d4e5f6a7b8c9d0");

        assertNotNull(back);
        assertEquals("iphone case", back.keyword);
        assertEquals("DAILY_LIMIT", back.pauseReason);
        assertEquals(Arrays.asList("3256810253104496", "3256808609989596"), back.seenIds);
        assertEquals("Title \"5.4\" OLED\"", back.buffer.get(0)[1]);
        assertEquals(50, back.filePage);
        assertEquals(3000, back.totalSaved);
        assertTrue(back.updatedAt > 0);
    }

    @Test
    void loadAll_newestFirst_andDropsOldOrBrokenFiles() throws Exception {
        File d = new File(dir, "SearchSessions");
        SearchSessionStore store = new SearchSessionStore(d);
        store.save(session("older"));
        Thread.sleep(5);
        store.save(session("newer"));
        SavedSearchSession old = session("too-old");
        store.save(old);
        // rewrite "too-old" with a date past the limit
        String json = new String(Files.readAllBytes(new File(d, "too-old.json").toPath()), StandardCharsets.UTF_8)
                .replaceAll("\"updatedAt\":\\d+", "\"updatedAt\":" + (System.currentTimeMillis()
                        - TimeUnit.DAYS.toMillis(SearchSessionStore.MAX_AGE_DAYS + 1)));
        Files.write(new File(d, "too-old.json").toPath(), json.getBytes(StandardCharsets.UTF_8));
        Files.write(new File(d, "broken.json").toPath(), "{not json".getBytes(StandardCharsets.UTF_8));

        List<SavedSearchSession> all = store.loadAll();

        assertEquals(2, all.size());
        assertEquals("newer", all.get(0).jobId);
        assertEquals("older", all.get(1).jobId);
        assertFalse(new File(d, "too-old.json").exists());
        assertFalse(new File(d, "broken.json").exists());
    }

    @Test
    void delete_removesTheFile_andMissingDirIsEmpty() throws Exception {
        SearchSessionStore store = new SearchSessionStore(new File(dir, "SearchSessions"));
        assertTrue(store.loadAll().isEmpty());
        store.save(session("job1"));
        store.delete("job1");
        assertNull(store.load("job1"));
        assertTrue(store.loadAll().isEmpty());
    }
}
