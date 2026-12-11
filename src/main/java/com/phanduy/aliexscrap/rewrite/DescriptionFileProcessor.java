package com.phanduy.aliexscrap.rewrite;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Tạo description cho từng sản phẩm của 1 file sản phẩm (file trong SearchProducts / file xuất từ template),
 * từ toàn bộ thông tin của sản phẩm (không dựa vào description cũ), ghi vào cột "product description" của mọi
 * dòng biến thể, rồi ghi file kết quả sang thư mục Done và xoá file gốc khỏi thư mục chờ.
 * <p>
 * Các dòng biến thể của 1 sản phẩm được gộp theo Seller SKU (bỏ đuôi _số, ví dụ GG_3256812770804936_7 →
 * GG_3256812770804936); không có SKU thì gộp theo tên sản phẩm. Mỗi sản phẩm chỉ gọi Claude 1 lần.
 */
public class DescriptionFileProcessor {

    static final String DESCRIPTION_HEADER = "product description";
    static final String NAME_HEADER = "product name";
    static final String SKU_HEADER = "seller sku";
    /** Chỉ tìm dòng tiêu đề trong vài dòng đầu của mỗi sheet. */
    private static final int HEADER_SEARCH_ROWS = 20;
    /** Đuôi số thứ tự biến thể trong Seller SKU. */
    private static final Pattern SKU_VARIANT_SUFFIX = Pattern.compile("_\\d+$");
    /**
     * Cột không đưa cho Claude (tên cột chứa 1 trong các chữ này): description cũ, ảnh, giá, SKU, mã, kho,
     * ship / giao hàng, thương hiệu (prompt yêu cầu không nhắc tới các thông tin này).
     */
    private static final String[] EXCLUDED_HEADER_WORDS = {
            DESCRIPTION_HEADER, "image", "price", "sku", "identifier", "quantity", "ship", "delivery",
            "handling", "deal", "promo", "brand"
    };
    /** Giới hạn để prompt không quá dài với sản phẩm rất nhiều biến thể. */
    private static final int MAX_VALUES_PER_COLUMN = 40;
    private static final int MAX_VALUE_LENGTH = 1000;

    public enum Status {
        /** Đã tạo description (có thể còn vài sản phẩm lỗi, giữ description cũ) và chuyển sang Done. */
        DONE,
        /** Không có cột description / không có sản phẩm nào: chuyển sang Done nguyên trạng. */
        NOTHING_TO_DO,
        /** Lỗi chung (chưa cài / chưa đăng nhập Claude Code, hết lượt dùng, sai model): file để nguyên trong thư mục chờ. */
        FATAL,
        /** Bị dừng giữa chừng: file để nguyên trong thư mục chờ. */
        STOPPED,
        /** Không đọc / ghi được file: để nguyên trong thư mục chờ. */
        FILE_ERROR
    }

    public static final class Outcome {
        public final Status status;
        public final int rewritten;
        public final int failed;
        public final String message;

        Outcome(Status status, int rewritten, int failed, String message) {
            this.status = status;
            this.rewritten = rewritten;
            this.failed = failed;
            this.message = message;
        }
    }

    /** 1 sản phẩm: các dòng biến thể và thông tin gộp để gửi cho Claude. */
    static final class Product {
        final String key;
        final String name;
        final List<Row> rows = new ArrayList<>();
        final int descCol;
        String info;

        Product(String key, String name, int descCol) {
            this.key = key;
            this.name = name;
            this.descCol = descCol;
        }
    }

    private final DescriptionRewriter rewriter;
    private final int parallelism;

    public DescriptionFileProcessor(DescriptionRewriter rewriter, int parallelism) {
        this.rewriter = rewriter;
        this.parallelism = Math.max(1, parallelism);
    }

    public Outcome process(File input, File doneFolder, Consumer<String> log, BooleanSupplier stopRequested)
            throws InterruptedException {
        Workbook workbook;
        try (InputStream in = Files.newInputStream(input.toPath())) {
            workbook = WorkbookFactory.create(in);
        } catch (Exception e) {
            return new Outcome(Status.FILE_ERROR, 0, 0, "không đọc được file: " + e.getMessage());
        }
        try {
            List<Product> products = findProducts(workbook);
            if (products.isEmpty()) {
                Outcome moved = moveUnchanged(input, doneFolder);
                return moved != null ? moved : new Outcome(Status.NOTHING_TO_DO, 0, 0,
                        "không có cột \"" + DESCRIPTION_HEADER + "\" hoặc không có sản phẩm nào");
            }
            int rowCount = 0;
            for (Product p : products) rowCount += p.rows.size();
            log.accept("  " + products.size() + " sản phẩm (" + rowCount + " dòng biến thể) cần tạo description");

            Map<String, String> generated = new ConcurrentHashMap<>();
            AtomicInteger failed = new AtomicInteger();
            AtomicBoolean fatal = new AtomicBoolean();
            String[] fatalMessage = new String[1];
            ExecutorService pool = Executors.newFixedThreadPool(parallelism);
            try {
                List<Future<?>> futures = new ArrayList<>();
                for (Product p : products) {
                    futures.add(pool.submit(() -> {
                        if (fatal.get() || stopRequested.getAsBoolean()) return null;
                        DescriptionRewriter.Result r = rewriter.rewrite(p.info);
                        if (r.isOk()) {
                            generated.put(p.key, r.text);
                        } else if (r.fatal) {
                            if (fatal.compareAndSet(false, true)) fatalMessage[0] = r.error;
                        } else {
                            failed.incrementAndGet();
                            log.accept("  ✗ " + shortName(p.name) + ": " + r.error + " (giữ description cũ)");
                        }
                        return null;
                    }));
                }
                for (Future<?> f : futures) {
                    try {
                        f.get();
                    } catch (ExecutionException ex) {
                        failed.incrementAndGet();
                        log.accept("  ✗ lỗi: " + ex.getCause());
                    }
                }
            } finally {
                pool.shutdownNow();
            }

            if (fatal.get()) return new Outcome(Status.FATAL, 0, 0, fatalMessage[0]);
            if (stopRequested.getAsBoolean()) return new Outcome(Status.STOPPED, generated.size(), 0, "đã dừng");

            // Cùng 1 description cho mọi dòng biến thể của sản phẩm
            for (Product p : products) {
                String text = generated.get(p.key);
                if (text == null) continue;
                for (Row row : p.rows) {
                    Cell cell = row.getCell(p.descCol);
                    if (cell == null) cell = row.createCell(p.descCol);
                    cell.setCellValue(text);
                }
            }
            try {
                writeToDone(workbook, input, doneFolder);
            } catch (IOException e) {
                return new Outcome(Status.FILE_ERROR, 0, 0, "không ghi được file kết quả: " + e.getMessage());
            }
            return new Outcome(Status.DONE, generated.size(), failed.get(), null);
        } finally {
            try {
                workbook.close();
            } catch (IOException ignored) { }
        }
    }

    /** Các sản phẩm (gộp dòng biến thể) ở mọi sheet có dòng tiêu đề chứa cột "product description". */
    static List<Product> findProducts(Workbook workbook) {
        DataFormatter formatter = new DataFormatter();
        Map<String, Product> products = new LinkedHashMap<>();
        for (Sheet sheet : workbook) {
            int headerRow = -1;
            int descCol = -1;
            int nameCol = -1;
            int skuCol = -1;
            List<String> headers = new ArrayList<>();
            for (int r = sheet.getFirstRowNum(); r <= Math.min(sheet.getLastRowNum(), HEADER_SEARCH_ROWS) && descCol < 0; r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;
                headers.clear();
                nameCol = -1;
                skuCol = -1;
                for (Cell cell : row) {
                    String header = formatter.formatCellValue(cell).trim();
                    while (headers.size() <= cell.getColumnIndex()) headers.add("");
                    headers.set(cell.getColumnIndex(), header);
                    String lower = header.toLowerCase(Locale.ROOT);
                    if (DESCRIPTION_HEADER.equals(lower)) descCol = cell.getColumnIndex();
                    if (NAME_HEADER.equals(lower)) nameCol = cell.getColumnIndex();
                    if (SKU_HEADER.equals(lower)) skuCol = cell.getColumnIndex();
                }
                if (descCol >= 0) headerRow = r;
            }
            if (descCol < 0) continue;

            String sheetKey = sheet.getSheetName() + "\u0000";
            for (int r = headerRow + 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;
                String name = text(formatter, row, nameCol);
                String sku = text(formatter, row, skuCol);
                if (name.isEmpty() && sku.isEmpty()) continue; // dòng trống / dòng hướng dẫn
                String key = sheetKey + (sku.isEmpty() ? "name:" + name : "sku:" + SKU_VARIANT_SUFFIX.matcher(sku).replaceFirst(""));
                Product p = products.get(key);
                if (p == null) {
                    p = new Product(key, name, descCol);
                    products.put(key, p);
                }
                p.rows.add(row);
            }
            for (Product p : products.values()) {
                if (p.key.startsWith(sheetKey) && p.info == null) p.info = buildInfo(formatter, headers, p.rows);
            }
        }
        return new ArrayList<>(products.values());
    }

    /**
     * Thông tin sản phẩm gửi cho Claude: mỗi cột 1 dòng "Tên cột: giá trị", cột có nhiều giá trị khác nhau giữa
     * các biến thể (màu, size...) thì gộp "a | b | c". Bỏ cột rỗng và các cột trong {@link #EXCLUDED_HEADER_WORDS}.
     */
    static String buildInfo(DataFormatter formatter, List<String> headers, List<Row> rows) {
        StringBuilder sb = new StringBuilder();
        for (int col = 0; col < headers.size(); col++) {
            String header = headers.get(col);
            if (header.isEmpty() || isExcluded(header)) continue;
            Set<String> values = new LinkedHashSet<>();
            for (Row row : rows) {
                String v = text(formatter, row, col);
                if (v.isEmpty()) continue;
                values.add(v.length() > MAX_VALUE_LENGTH ? v.substring(0, MAX_VALUE_LENGTH) + "..." : v);
                if (values.size() >= MAX_VALUES_PER_COLUMN) break;
            }
            if (values.isEmpty()) continue;
            sb.append(header).append(": ").append(String.join(" | ", values)).append('\n');
        }
        return sb.toString().trim();
    }

    static boolean isExcluded(String header) {
        String lower = header.toLowerCase(Locale.ROOT);
        for (String word : EXCLUDED_HEADER_WORDS) {
            if (lower.contains(word)) return true;
        }
        return false;
    }

    private static String text(DataFormatter formatter, Row row, int col) {
        if (col < 0) return "";
        Cell cell = row.getCell(col);
        return cell == null ? "" : formatter.formatCellValue(cell).trim();
    }

    /** Ghi vào file tạm trong Done rồi đổi tên, sau đó mới xoá file gốc: lỗi giữa chừng không mất file. */
    private static void writeToDone(Workbook workbook, File input, File doneFolder) throws IOException {
        Files.createDirectories(doneFolder.toPath());
        File target = new File(doneFolder, input.getName());
        File temp = new File(doneFolder, input.getName() + ".writing");
        try (OutputStream out = Files.newOutputStream(temp.toPath())) {
            workbook.write(out);
        }
        Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        Files.delete(input.toPath());
    }

    private static Outcome moveUnchanged(File input, File doneFolder) {
        try {
            Files.createDirectories(doneFolder.toPath());
            Files.move(input.toPath(), new File(doneFolder, input.getName()).toPath(), StandardCopyOption.REPLACE_EXISTING);
            return null;
        } catch (IOException e) {
            return new Outcome(Status.FILE_ERROR, 0, 0, "không chuyển được file: " + e.getMessage());
        }
    }

    private static String shortName(String name) {
        if (name == null || name.isEmpty()) return "(không có tên)";
        return name.length() > 60 ? name.substring(0, 60) + "..." : name;
    }
}
