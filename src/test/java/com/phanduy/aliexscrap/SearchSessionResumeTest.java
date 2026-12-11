package com.phanduy.aliexscrap;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.phanduy.aliexscrap.search.SavedSearchSession;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class SearchSessionResumeTest {

    private static JsonObject item(String id, boolean ad) {
        return JsonParser.parseString("{\"itemId\":\"" + id + "\",\"title\":\"t" + id + "\",\"ad\":" + ad + "}")
                .getAsJsonObject();
    }

    private static void accept(SearchProductsController.CrawlSession s, String id, boolean ad) {
        SearchProductsController.acceptItem(s, id, item(id, ad));
    }

    @Test
    void savedAndRestored_keepsWhatWasWrittenAndWhatIsPending() {
        SearchProductsController.CrawlSession s = new SearchProductsController.CrawlSession();
        s.jobId = "job1";
        s.keyword = "iphone case";
        s.regionOption = "US";
        s.region = "US";
        s.locale = "en_US";
        s.fourStarsUp = true;
        s.outputFolder = "D:\\Out";
        s.filePrefix = "iphone case_20261210093105";
        s.lastStatus = "PAUSED";
        s.pauseReason = "DAILY_LIMIT";
        accept(s, "1", false);
        accept(s, "2", true);
        s.filePage = 50;
        s.totalSaved = 3000;
        s.filesWritten = 50;
        s.itemCount = 3002;

        SavedSearchSession saved = SearchProductsController.toSaved(s);
        SearchProductsController.CrawlSession back = SearchProductsController.fromSaved(saved);

        assertEquals("job1", back.jobId);
        assertEquals("iphone case_20261210093105", back.filePrefix, "next files keep the same name, page 51...");
        assertEquals(50, back.filePage);
        assertEquals(3000, back.totalSaved);
        assertEquals("DAILY_LIMIT", back.pauseReason);
        assertTrue(back.fourStarsUp);
        assertEquals(new File("D:\\Out", "SearchResults"), back.folder);
        assertEquals(new File("D:\\Out", "SearchResultAd"), back.adFolder);
        assertTrue(back.seenIds.contains("1"));
        assertTrue(back.seenAdIds.contains("2"));
        assertEquals(1, back.buffer.size(), "rows not yet in a file are kept");
        assertEquals(1, back.adBuffer.size(), "ads not yet in a file are kept");
        assertEquals(2, SearchProductsController.itemsRead(back));

        // an item read again after the restore is not written twice
        accept(back, "1", false);
        assertEquals(1, back.buffer.size());
    }

    @Test
    void rebuiltFromFiles_itemsAlreadyInFilesAreNotWrittenAgain() {
        SearchProductsController.CrawlSession s = new SearchProductsController.CrawlSession();
        s.preWritten.addAll(Arrays.asList("1", "2"));

        accept(s, "1", false);   // in a SearchResults file
        accept(s, "2", true);    // in a SearchResultAd file
        accept(s, "3", false);   // found while the app was closed: not in any file yet
        accept(s, "4", true);

        assertEquals(1, s.buffer.size());
        assertEquals("3", s.buffer.get(0)[0]);
        assertEquals(1, s.adBuffer.size());
        assertEquals("4", s.adBuffer.get(0)[0]);
        assertEquals(4, SearchProductsController.itemsRead(s), "every server item counted as read");
    }

    private static SearchProductsController.CrawlSession paused(String status, String reason, boolean closedByApp) {
        SearchProductsController.CrawlSession s = new SearchProductsController.CrawlSession();
        s.lastStatus = status;
        s.pauseReason = reason;
        s.closedByApp = closedByApp;
        return s;
    }

    @Test
    void shouldAutoResume() {
        assertTrue(SearchProductsController.shouldAutoResume(paused("PAUSED", "DAILY_LIMIT", false)));
        assertTrue(SearchProductsController.shouldAutoResume(paused("PAUSED", "BUDGET", false)));
        assertTrue(SearchProductsController.shouldAutoResume(paused("PAUSED", "SERVER_RESTART", false)));
        assertTrue(SearchProductsController.shouldAutoResume(paused("CANCELLED", null, true)), "app closed while running");
        assertTrue(SearchProductsController.shouldAutoResume(paused("PAUSED", "FAILURES", true)));

        assertFalse(SearchProductsController.shouldAutoResume(paused("CANCELLED", null, false)), "the user pressed Stop");
        assertFalse(SearchProductsController.shouldAutoResume(paused("PAUSED", "FAILURES", false)), "errors: wait for the user");
        assertFalse(SearchProductsController.shouldAutoResume(paused("PAUSED", "ERROR", false)));
        assertFalse(SearchProductsController.shouldAutoResume(paused("DONE", null, true)));
        assertFalse(SearchProductsController.shouldAutoResume(paused("RUNNING", null, false)));
    }
}
