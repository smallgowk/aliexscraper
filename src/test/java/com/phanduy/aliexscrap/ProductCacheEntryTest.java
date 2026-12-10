package com.phanduy.aliexscrap;

import com.google.gson.Gson;
import com.phanduy.aliexscrap.model.response.TransformCrawlResponse;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Product cache: only error markers are fetched again; any cached server success is reused. */
class ProductCacheEntryTest {

    private static final Gson GSON = new Gson();

    private static TransformCrawlResponse roundTrip(TransformCrawlResponse res) {
        return GSON.fromJson(GSON.toJson(res, TransformCrawlResponse.class), TransformCrawlResponse.class);
    }

    @Test
    void errorMarker_isRecognised_afterCaching() {
        assertTrue(roundTrip(new TransformCrawlResponse("3256810620328373")).isErrorMarker());
    }

    @Test
    void successWithEmptyListProducts_isNotAnError() {
        // Shape of a real cached entry: the server answered, but the product has no variant rows
        TransformCrawlResponse cached = GSON.fromJson("{\"productId\":\"3256807169240378\",\"id\":\"3256807169240378\","
                + "\"product_name\":\"Glass Film For iPhone\",\"main_image\":\"https://x/kf/a.jpg\",\"shipFrom\":\"CN\","
                + "\"resultCode\":0,\"listProducts\":[]}", TransformCrawlResponse.class);

        assertFalse(cached.hasData(), "no variant rows");
        assertFalse(cached.isErrorMarker(), "still a server success: reuse it, do not fetch again");
    }

    @Test
    void successWithRows_isNotAnError() {
        TransformCrawlResponse cached = GSON.fromJson("{\"productId\":\"1\",\"id\":\"1\",\"product_name\":\"Case\","
                + "\"listProducts\":[{}]}", TransformCrawlResponse.class);
        assertTrue(cached.hasData());
        assertFalse(cached.isErrorMarker());
    }
}
