package com.phanduy.aliexscrap.rewrite;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DescriptionFileProcessorTest {

    @TempDir
    Path dir;

    private static final String[] HEADERS = {"Category", "Brand", "Product Name", "Product Description",
            "Main Product Image", "Primary variation name", "Primary variation value", "Package Weight(lb)",
            "Retail Price (Local Currency)", "Seller SKU", "ShipFrom"};
    private static final int DESC = 3;

    /** Like the real SearchProducts file: header row, an empty row, then one row per variant, description empty. */
    private File productFile(String name, String[] headers) throws Exception {
        File file = dir.resolve(name).toFile();
        String[][] rows = {
                // name, color, sku
                {"Blue Case", "Blue", "GG_1001_1"},
                {"Blue Case", "Navy", "GG_1001_2"},
                {"Blue Case", "Navy", "GG_1001_3"},
                {"Red Case", "Red", "GG_2002_1"},
        };
        try (Workbook wb = new XSSFWorkbook(); OutputStream out = Files.newOutputStream(file.toPath())) {
            Sheet sheet = wb.createSheet("Template");
            Row header = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) header.createCell(i).setCellValue(headers[i]);
            for (int i = 0; i < rows.length; i++) {
                Row row = sheet.createRow(2 + i);
                set(row, headers, "Category", "Phone Cases");
                set(row, headers, "Brand", "XYZBRAND");
                set(row, headers, "Product Name", rows[i][0]);
                set(row, headers, "Main Product Image", "https://img/" + i + ".jpg");
                set(row, headers, "Primary variation name", "Color");
                set(row, headers, "Primary variation value", rows[i][1]);
                set(row, headers, "Package Weight(lb)", "0.2");
                set(row, headers, "Retail Price (Local Currency)", "9.99");
                set(row, headers, "Seller SKU", rows[i][2]);
                set(row, headers, "ShipFrom", "CN");
            }
            wb.write(out);
        }
        return file;
    }

    private static void set(Row row, String[] headers, String header, String value) {
        int col = Arrays.asList(headers).indexOf(header);
        if (col >= 0) row.createCell(col).setCellValue(value);
    }

    private static List<String> column(File file, int col) throws Exception {
        List<String> values = new ArrayList<>();
        try (InputStream in = Files.newInputStream(file.toPath()); Workbook wb = WorkbookFactory.create(in)) {
            Sheet sheet = wb.getSheetAt(0);
            for (int r = 2; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                values.add(row.getCell(col) == null ? "" : row.getCell(col).getStringCellValue());
            }
        }
        return values;
    }

    /** Rewriter stub: records the product info it receives. */
    private static final class Stub implements DescriptionRewriter {
        final List<String> calls = Collections.synchronizedList(new ArrayList<>());
        final String failOn;
        final boolean fatal;

        Stub(String failOn, boolean fatal) {
            this.failOn = failOn;
            this.fatal = fatal;
        }

        @Override
        public Result rewrite(String productInfo) {
            calls.add(productInfo);
            if (failOn != null && productInfo.contains(failOn)) return fatal ? Result.fatal("Not logged in") : Result.failed("timeout");
            String name = productInfo.substring(productInfo.indexOf("Product Name: ") + 14).split("\n")[0];
            return Result.ok("<p>new " + name + "</p>");
        }
    }

    @Test
    void oneCallPerProduct_sameDescriptionOnAllVariants() throws Exception {
        File input = productFile("a.xlsx", HEADERS);
        File done = dir.resolve("Done").toFile();
        Stub stub = new Stub(null, false);

        DescriptionFileProcessor.Outcome o = new DescriptionFileProcessor(stub, 2)
                .process(input, done, s -> { }, () -> false);

        assertEquals(DescriptionFileProcessor.Status.DONE, o.status);
        assertEquals(2, o.rewritten);
        assertEquals(2, stub.calls.size(), "3 variants of Blue Case share one call: " + stub.calls);
        assertFalse(input.exists(), "moved out of the inbox");
        File out = new File(done, "a.xlsx");
        assertEquals(Arrays.asList("<p>new Blue Case</p>", "<p>new Blue Case</p>", "<p>new Blue Case</p>", "<p>new Red Case</p>"),
                column(out, DESC));
        assertEquals(Arrays.asList("GG_1001_1", "GG_1001_2", "GG_1001_3", "GG_2002_1"), column(out, 9), "other columns untouched");
    }

    @Test
    void productInfo_mergesVariants_leavesOutExcludedColumns() throws Exception {
        File input = productFile("b.xlsx", HEADERS);
        Stub stub = new Stub(null, false);
        new DescriptionFileProcessor(stub, 1).process(input, dir.resolve("Done").toFile(), s -> { }, () -> false);

        String blue = stub.calls.stream().filter(c -> c.contains("Blue Case")).findFirst().orElseThrow(AssertionError::new);
        assertEquals("Category: Phone Cases\n"
                + "Product Name: Blue Case\n"
                + "Primary variation name: Color\n"
                + "Primary variation value: Blue | Navy\n"
                + "Package Weight(lb): 0.2", blue);
    }

    @Test
    void noSkuColumn_groupsByName() throws Exception {
        String[] headers = {"Product Name", "Product Description", "Primary variation value"};
        File input = productFile("c.xlsx", headers);
        File done = dir.resolve("Done").toFile();
        Stub stub = new Stub(null, false);

        new DescriptionFileProcessor(stub, 1).process(input, done, s -> { }, () -> false);

        assertEquals(2, stub.calls.size());
        assertEquals("<p>new Blue Case</p>", column(new File(done, "c.xlsx"), 1).get(2));
    }

    @Test
    void oneProductFails_othersStillWritten() throws Exception {
        File input = productFile("d.xlsx", HEADERS);
        File done = dir.resolve("Done").toFile();

        DescriptionFileProcessor.Outcome o = new DescriptionFileProcessor(new Stub("Red Case", false), 1)
                .process(input, done, s -> { }, () -> false);

        assertEquals(DescriptionFileProcessor.Status.DONE, o.status);
        assertEquals(1, o.rewritten);
        assertEquals(1, o.failed);
        List<String> desc = column(new File(done, "d.xlsx"), DESC);
        assertEquals("<p>new Blue Case</p>", desc.get(0));
        assertEquals("", desc.get(3));
    }

    @Test
    void fatalError_leavesFileInInbox() throws Exception {
        File input = productFile("e.xlsx", HEADERS);
        File done = dir.resolve("Done").toFile();

        DescriptionFileProcessor.Outcome o = new DescriptionFileProcessor(new Stub("Case", true), 1)
                .process(input, done, s -> { }, () -> false);

        assertEquals(DescriptionFileProcessor.Status.FATAL, o.status);
        assertTrue(input.exists());
        assertFalse(new File(done, "e.xlsx").exists());
    }

    @Test
    void stopped_leavesFileInInbox() throws Exception {
        File input = productFile("f.xlsx", HEADERS);
        DescriptionFileProcessor.Outcome o = new DescriptionFileProcessor(new Stub(null, false), 1)
                .process(input, dir.resolve("Done").toFile(), s -> { }, () -> true);
        assertEquals(DescriptionFileProcessor.Status.STOPPED, o.status);
        assertTrue(input.exists());
    }

    @Test
    void noDescriptionColumn_movesFileUnchanged_callsNothing() throws Exception {
        File input = productFile("g.xlsx", new String[]{"Product Name", "Seller SKU"});
        File done = dir.resolve("Done").toFile();
        Stub stub = new Stub(null, false);

        DescriptionFileProcessor.Outcome o = new DescriptionFileProcessor(stub, 1)
                .process(input, done, s -> { }, () -> false);

        assertEquals(DescriptionFileProcessor.Status.NOTHING_TO_DO, o.status);
        assertTrue(stub.calls.isEmpty());
        assertFalse(input.exists());
        assertTrue(new File(done, "g.xlsx").exists());
    }
}
