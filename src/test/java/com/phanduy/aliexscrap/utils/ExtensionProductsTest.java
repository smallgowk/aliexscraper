package com.phanduy.aliexscrap.utils;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.phanduy.aliexscrap.model.LocalProductInfo;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Products (id + title + main image) the extension sends through the server's CRAWLING socket message. */
class ExtensionProductsTest {

    private static JsonObject message(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }

    @Test
    void productsArrayGivesV3InfoPerId() {
        Map<String, LocalProductInfo> infos = LocalProductInfo.fromCrawlingMessage(message(
                "{\"action\":\"CRAWLING\",\"listProducts\":\"[1, 2, 3]\",\"products\":["
                        + "{\"id\":\"1\",\"title\":\" Phone case \",\"image\":\"https://ae-pic-a1.aliexpress-media.com/kf/A.jpg\"},"
                        + "{\"id\":\"2\",\"title\":\"No image\",\"image\":\"\"},"
                        + "{\"id\":\"3\",\"title\":null,\"image\":\"https://x/kf/c.jpg\"},"
                        + "{\"title\":\"no id\"}]}"));

        assertEquals(3, infos.size());
        assertTrue(infos.get("1").canUseV3());
        assertEquals("Phone case", infos.get("1").title);
        assertEquals("https://ae-pic-a1.aliexpress-media.com/kf/A.jpg", infos.get("1").images.get(0));
        assertFalse(infos.get("2").canUseV3(), "no image: v2");
        assertFalse(infos.get("3").canUseV3(), "no title: v2");
    }

    @Test
    void productsAsJsonStringIsReadToo() {
        Map<String, LocalProductInfo> infos = LocalProductInfo.fromCrawlingMessage(message(
                "{\"products\":\"[{\\\"id\\\":\\\"7\\\",\\\"title\\\":\\\"T\\\",\\\"image\\\":\\\"https://x/kf/a.jpg\\\"}]\"}"));
        assertTrue(infos.get("7").canUseV3());
    }

    @Test
    void oldServerOrBrokenProductsMeansIdsOnly() {
        assertTrue(LocalProductInfo.fromCrawlingMessage(message("{\"listProducts\":\"[1, 2]\"}")).isEmpty());
        assertTrue(LocalProductInfo.fromCrawlingMessage(message("{\"products\":null}")).isEmpty());
        assertTrue(LocalProductInfo.fromCrawlingMessage(message("{\"products\":\"not json [\"}")).isEmpty());
        assertTrue(LocalProductInfo.fromCrawlingMessage(null).isEmpty());
    }

    @Test
    void cacheLineKeepsTitleAndImage() {
        LocalProductInfo info = LocalProductInfo.of("1", "Case\twith\ttabs\nand newline", "https://x/kf/a.jpg");
        String line = Utils.productCacheLine("1", info);
        assertEquals("1\tCase with tabs and newline\thttps://x/kf/a.jpg", line);

        LocalProductInfo back = Utils.parseProductCacheLine(line);
        assertEquals("1", back.id);
        assertEquals("Case with tabs and newline", back.title);
        assertEquals("https://x/kf/a.jpg", back.images.get(0));
        assertTrue(back.canUseV3());
    }

    @Test
    void oldCacheLinesAreJustIds() {
        assertEquals("1", Utils.productCacheLine("1", null));
        assertEquals("2", Utils.productCacheLine("2", LocalProductInfo.of("2", "", "https://x/kf/a.jpg")));

        LocalProductInfo old = Utils.parseProductCacheLine(" 3256802894462190 \r");
        assertEquals("3256802894462190", old.id);
        assertFalse(old.canUseV3());
        assertNull(Utils.parseProductCacheLine("   "));
    }
}
