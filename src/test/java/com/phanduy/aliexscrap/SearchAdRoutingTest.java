package com.phanduy.aliexscrap;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Search Products: normal results go to SearchResults, ads (server "ad": true) to SearchResultAd. */
class SearchAdRoutingTest {

    private static void accept(SearchProductsController.CrawlSession s, String json) {
        JsonObject obj = JsonParser.parseString(json).getAsJsonObject();
        SearchProductsController.acceptItem(s, obj.get("itemId").getAsString(), obj);
    }

    @Test
    void adsGoToTheirOwnBuffer() {
        SearchProductsController.CrawlSession s = new SearchProductsController.CrawlSession();
        accept(s, "{\"itemId\":\"1\",\"title\":\"Blue Stripe Case\",\"image\":\"//x/kf/1.jpg\",\"ad\":false}");
        accept(s, "{\"itemId\":\"2\",\"title\":\"IPhone Case Leopard Case\",\"image\":\"//x/kf/2.jpg\",\"ad\":true}");
        accept(s, "{\"itemId\":\"3\",\"title\":\"Old server, no ad field\"}");

        assertEquals(2, s.buffer.size());
        assertEquals("1", s.buffer.get(0)[0]);
        assertEquals("3", s.buffer.get(1)[0]);
        assertEquals(1, s.adBuffer.size());
        assertEquals("2", s.adBuffer.get(0)[0]);
        assertEquals("IPhone Case Leopard Case", s.adBuffer.get(0)[1]);
        assertEquals(3, SearchProductsController.itemsRead(s));
    }

    @Test
    void sameProductTwice_isKeptOnce() {
        SearchProductsController.CrawlSession s = new SearchProductsController.CrawlSession();
        accept(s, "{\"itemId\":\"2\",\"ad\":true}");
        accept(s, "{\"itemId\":\"2\",\"ad\":true}");
        accept(s, "{\"itemId\":\"1\",\"ad\":false}");
        accept(s, "{\"itemId\":\"1\",\"ad\":false}");

        assertEquals(1, s.adBuffer.size());
        assertEquals(1, s.buffer.size());
        assertEquals(2, SearchProductsController.itemsRead(s), "one server item each");
    }

    @Test
    void adThenNormalResult_movesToTheNormalFile() {
        SearchProductsController.CrawlSession s = new SearchProductsController.CrawlSession();
        accept(s, "{\"itemId\":\"4\",\"title\":\"IPhone Case Woven Case\",\"ad\":true}");
        accept(s, "{\"itemId\":\"4\",\"title\":\"Woven Case\",\"ad\":false}");

        assertTrue(s.adBuffer.isEmpty(), "no longer in the ad file");
        assertEquals(1, s.buffer.size());
        assertEquals("Woven Case", s.buffer.get(0)[1], "the normal result's title");
        assertEquals(2, SearchProductsController.itemsRead(s), "the server has 2 items for it");
    }

    @Test
    void normalThenAd_adIsIgnored() {
        SearchProductsController.CrawlSession s = new SearchProductsController.CrawlSession();
        accept(s, "{\"itemId\":\"1\",\"title\":\"Blue Stripe Case\",\"ad\":false}");
        accept(s, "{\"itemId\":\"1\",\"title\":\"IPhone Case Blue Stripe Case\",\"ad\":true}");

        assertEquals(1, s.buffer.size());
        assertTrue(s.adBuffer.isEmpty());
    }
}
