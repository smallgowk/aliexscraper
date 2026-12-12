package com.phanduy.aliexscrap.search;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class KeywordBatchTest {

    @Test
    void parse_splitsByComma_trimsAndDropsEmptyAndDuplicates() {
        assertEquals(Arrays.asList("iphone", "ipad"), KeywordBatch.parse("iphone, ipad"));
        assertEquals(Arrays.asList("phone case", "ipad"), KeywordBatch.parse("  phone   case ,,ipad, IPAD , "));
        assertEquals(Arrays.asList("iphone"), KeywordBatch.parse("iphone"));
    }

    @Test
    void parse_onlyLettersDigitsHyphenSpacesAndCommas() {
        assertEquals(Arrays.asList("iphone 15", "t-shirt"), KeywordBatch.parse("iphone 15, t-shirt"));
        assertNull(KeywordBatch.parse("iphone; ipad"));
        assertNull(KeywordBatch.parse("ốp lưng"), "non-ASCII letters");
        assertNull(KeywordBatch.parse("iphone_case"));
        assertNull(KeywordBatch.parse("case & cover"));
        assertTrue(KeywordBatch.parse(" , ,").isEmpty(), "no keyword at all");
        assertTrue(KeywordBatch.parse("  ").isEmpty());
    }

    @Test
    void sameAs_ignoresCase_butNotOrderFiltersOrFolder() {
        KeywordBatch b = batch(Arrays.asList("iphone", "ipad"));
        assertTrue(b.sameAs(Arrays.asList("IPhone", "ipad"), "US", false, true, "D:/out"));
        assertFalse(b.sameAs(Arrays.asList("ipad", "iphone"), "US", false, true, "D:/out"));
        assertFalse(b.sameAs(Arrays.asList("iphone", "ipad"), "SA", false, true, "D:/out"));
        assertFalse(b.sameAs(Arrays.asList("iphone", "ipad"), "US", true, true, "D:/out"));
        assertFalse(b.sameAs(Arrays.asList("iphone", "ipad"), "US", false, true, "D:/other"));
    }

    @Test
    void json_roundTrip_keepsPosition() {
        KeywordBatch b = batch(Arrays.asList("iphone", "ipad", "case"));
        b.index = 1;
        b.waitingStart = true;
        KeywordBatch back = KeywordBatch.fromJson(b.toJson());
        assertEquals("ipad", back.current());
        assertTrue(back.hasNext());
        assertTrue(back.waitingStart);
        assertEquals("iphone, ipad, case", back.text());
        assertTrue(back.isCurrent("IPAD", "D:/out"));
        assertFalse(back.isCurrent("iphone", "D:/out"));
        assertNull(KeywordBatch.fromJson("not json"));
        assertNull(KeywordBatch.fromJson(null));
    }

    private static KeywordBatch batch(List<String> keywords) {
        KeywordBatch b = new KeywordBatch();
        b.keywords = keywords;
        b.regionOption = "US";
        b.fourStarsUp = true;
        b.outputFolder = "D:/out";
        return b;
    }
}
