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
        assertEquals(new File("D:\\Out\\SearchResults", "iphone case"), back.folder, "results go to the keyword folder");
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

    @Test
    void reopen_stoppedAndAllItemsRead_isNotSweptAgain() {
        SearchProductsController.CrawlSession s = new SearchProductsController.CrawlSession();
        s.lastStatus = "CANCELLED";
        s.itemCount = 2;
        accept(s, "1", false);
        assertFalse(SearchProductsController.isStoppedAndSaved(s), "one item not read yet");
        accept(s, "2", true);
        assertTrue(SearchProductsController.isStoppedAndSaved(s));

        s.closedByApp = true; // app closed while running: still watch the job
        assertFalse(SearchProductsController.isStoppedAndSaved(s));
        s.closedByApp = false;
        s.lastStatus = "RUNNING";
        assertFalse(SearchProductsController.isStoppedAndSaved(s));
        s.lastStatus = "PAUSED";
        assertTrue(SearchProductsController.isStoppedAndSaved(s));
    }

    @Test
    void reopen_messagesSayItIsTheLastSearchAndWhatHappensNext() {
        SearchProductsController.CrawlSession s = new SearchProductsController.CrawlSession();
        s.keyword = "iphone";
        s.regionOption = "US";
        s.choiceOnly = true;
        s.lastStatus = "CANCELLED";
        s.itemCount = 2;
        accept(s, "1", false);
        assertEquals("Đã tải lại lịch sử search gần nhất: từ khóa \"iphone\" (thị trường US, lọc: Choice),"
                + " tìm được 2 sản phẩm, đã ghi 0 id vào 0 file.", SearchProductsController.restoredIntro(s));
        assertTrue(SearchProductsController.restoredNextStep(s).contains("còn 1 sản phẩm chưa ghi"));
        accept(s, "2", false);
        assertTrue(SearchProductsController.restoredNextStep(s).contains("KHÔNG tự tìm tiếp"));
        s.closedByApp = true;
        assertTrue(SearchProductsController.restoredNextStep(s).contains("app bị tắt khi lượt tìm này đang chạy"));
    }

    @Test
    void fetch_movesFileOnlyWhenEveryIdRan() {
        // chạy hết 60 id, có lỗi lẻ: chuyển sang SearchResultFetched
        assertNull(SearchProductsController.keepInSearchResultsReason(null, false, 58, 2, 60, false));
        // bấm Stop: giữ lại, kể cả khi runner báo xong
        assertEquals("đã bấm Stop",
                SearchProductsController.keepInSearchResultsReason(null, true, 60, 0, 60, false));
        // runner báo xong nhưng còn id chưa chạy tới (vd: luồng crawl thoát giữa chừng)
        assertEquals("còn 25 sản phẩm chưa chạy tới",
                SearchProductsController.keepInSearchResultsReason(null, false, 30, 5, 60, false));
        // hết quota giữa chừng: các id lỗi có thể chỉ vì hết quota
        assertNotNull(SearchProductsController.keepInSearchResultsReason(null, false, 40, 20, 60, true));
        // chưa lấy được sản phẩm nào
        assertNotNull(SearchProductsController.keepInSearchResultsReason(null, false, 0, 60, 60, false));
        // runner báo lỗi / đã dừng
        assertEquals("đã dừng", SearchProductsController.keepInSearchResultsReason("đã dừng", false, 60, 0, 60, false));
    }

    @Test
    void fetch_logsIgnoreCacheSettingBothWays() {
        assertTrue(SearchProductsController.ignoreCacheText(true).startsWith("Ignore Cache: BẬT"));
        assertTrue(SearchProductsController.ignoreCacheText(false).startsWith("Ignore Cache: TẮT"));
    }
}
