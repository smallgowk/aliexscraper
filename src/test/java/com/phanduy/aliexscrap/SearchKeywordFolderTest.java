package com.phanduy.aliexscrap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** Search results live in one folder per keyword; Run takes loose files first, then the folders. */
class SearchKeywordFolderTest {

    @TempDir
    File tmp;

    private File file(File dir, String name, long modified) throws IOException {
        dir.mkdirs();
        File f = new File(dir, name);
        Files.write(f.toPath(), new byte[]{1});
        assertTrue(f.setLastModified(modified));
        return f;
    }

    private static List<String> names(File base, List<File> files) {
        return files.stream()
                .map(f -> base.toPath().relativize(f.toPath()).toString().replace('\\', '/'))
                .collect(Collectors.toList());
    }

    @Test
    void looseFilesComeFirst_thenEachFolderInNameOrder() throws IOException {
        File results = new File(tmp, "SearchResults");
        // the folders' files are older than the loose ones: loose files still go first
        file(new File(results, "phone case"), "phone case_1_page2.xlsx", 2_000);
        file(new File(results, "phone case"), "phone case_1_page1.xlsx", 1_000);
        file(new File(results, "Bag"), "Bag_1_page1.xlsx", 500);
        file(results, "old_page2.xlsx", 9_000);
        file(results, "old_page1.xlsx", 8_000);
        file(results, "~$old_page1.xlsx", 8_000);          // Excel lock file: skipped
        file(results, "notes.txt", 8_000);                 // not a result file: skipped
        file(new File(results, "Bag"), "~$Bag_1_page1.xlsx", 500);

        assertEquals(java.util.Arrays.asList(
                        "old_page1.xlsx", "old_page2.xlsx",
                        "Bag/Bag_1_page1.xlsx",
                        "phone case/phone case_1_page1.xlsx", "phone case/phone case_1_page2.xlsx"),
                names(results, SearchProductsController.searchResultFilesLooseFirst(results)));
    }

    @Test
    void missingFolder_givesNoFiles() {
        assertTrue(SearchProductsController.searchResultFilesLooseFirst(new File(tmp, "nope")).isEmpty());
    }

    @Test
    void keywordFolder_isNamedAfterTheKeyword() {
        File results = new File("D:\\Out\\SearchResults");
        assertEquals(new File(results, "iphone case"), SearchProductsController.keywordFolder(results, " iphone case "));
        assertEquals(new File(results, "con_"), SearchProductsController.keywordFolder(results, "con"),
                "names Windows reserves get a trailing _");
        assertEquals(new File(results, "search"), SearchProductsController.keywordFolder(results, null));
    }

    @Test
    void fetchedTarget_keepsTheKeywordFolder() {
        File results = new File(tmp, "SearchResults");
        File fetched = new File(tmp, "SearchResultFetched");
        assertEquals(new File(new File(fetched, "phone case"), "a.xlsx"),
                SearchProductsController.fetchedTarget(new File(new File(results, "phone case"), "a.xlsx"),
                        results, fetched));
        assertEquals(new File(fetched, "loose.xlsx"),
                SearchProductsController.fetchedTarget(new File(results, "loose.xlsx"), results, fetched));
        assertEquals(new File(fetched, "x.xlsx"),
                SearchProductsController.fetchedTarget(new File(tmp, "elsewhere/x.xlsx"), results, fetched),
                "a file outside SearchResults lands directly in SearchResultFetched");
    }

    @Test
    void removeEmptyFolders_removesOnlyEmptyKeywordFolders_neverSearchResults() throws IOException {
        File results = new File(tmp, "SearchResults");
        File empty = new File(results, "empty kw");
        empty.mkdirs();
        File busy = new File(results, "busy kw");
        file(busy, "a.xlsx", 1_000);

        SearchProductsController.removeEmptyFolders(empty, results);
        SearchProductsController.removeEmptyFolders(busy, results);
        SearchProductsController.removeEmptyFolders(results, results);

        assertFalse(empty.exists());
        assertTrue(busy.isDirectory());
        assertTrue(results.isDirectory());

        File emptyResults = new File(tmp, "Empty/SearchResults");
        emptyResults.mkdirs();
        SearchProductsController.removeEmptyFolders(emptyResults, emptyResults);
        assertTrue(emptyResults.isDirectory(), "SearchResults itself is never removed");
    }
}
