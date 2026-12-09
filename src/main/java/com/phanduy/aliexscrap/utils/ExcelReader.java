package com.phanduy.aliexscrap.utils;

import com.phanduy.aliexscrap.model.SettingInfo;
import com.phanduy.aliexscrap.model.LocalProductInfo;
import com.phanduy.aliexscrap.model.ProductPage;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ExcelReader {
    public static SettingInfo readExcelFile(String filePath) throws IOException {
        SettingInfo settingInfo = new SettingInfo();
        try (FileInputStream fis = new FileInputStream(filePath);
             Workbook workbook = new XSSFWorkbook(fis)) {

            // Đọc sheet DATA
            Sheet dataSheet = workbook.getSheet("DATA");
            if (dataSheet != null) {
                int[] keyValueRowIndexes = findKeyValueRowIndexesData(dataSheet);
                if (keyValueRowIndexes != null) {
                    readSheetData(dataSheet, settingInfo, keyValueRowIndexes[0], keyValueRowIndexes[1], "DATA");
                }
            }

            // Đọc sheet Settings
            Sheet settingsSheet = workbook.getSheet("Settings");
            if (settingsSheet != null) {
                int[] keyValueRowIndexes = findKeyValueRowIndexesSetting(settingsSheet);
                if (keyValueRowIndexes != null) {
                    readSheetData(settingsSheet, settingInfo, keyValueRowIndexes[0], keyValueRowIndexes[1], "Settings");
                }
            }
        }
        return settingInfo;
    }

    private static int[] findKeyValueRowIndexesData(Sheet sheet) {
        for (int i = 0; i < sheet.getPhysicalNumberOfRows(); i++) {
            Row row = sheet.getRow(i);
            if (row == null) continue;

            for (Cell cell : row) {
                if (cell.getCellType() == CellType.STRING) {
                    String cellValue = cell.getStringCellValue().trim().toLowerCase();
                    if (cellValue.equals("query") || cellValue.equals("product_id") || cellValue.equals("store_id")) {
                        return new int[]{i, i + 1};  // keyRow, valueRow
                    }
                }
            }
        }
        return null; // Không tìm thấy
    }

    private static int[] findKeyValueRowIndexesSetting(Sheet sheet) {
        for (int i = 0; i < sheet.getPhysicalNumberOfRows(); i++) {
            Row row = sheet.getRow(i);
            if (row == null) continue;

            for (Cell cell : row) {
                if (cell.getCellType() == CellType.STRING) {
                    String cellValue = cell.getStringCellValue().trim().toLowerCase();
                    if (cellValue.equals("price_limit") || cellValue.equals("price_rate")) {
                        return new int[]{i, i + 1};  // keyRow, valueRow
                    }
                }
            }
        }
        return null; // Không tìm thấy
    }


    private static void readSheetData(Sheet sheet, SettingInfo settingInfo, int keyRowIdx, int valueRowIdx, String sheetName) {
        Row keyRow = sheet.getRow(keyRowIdx);
        Row valueRow = sheet.getRow(valueRowIdx);
        if (keyRow == null || valueRow == null) return;
        Map<String, String> map = sheetName.equals("DATA") ? settingInfo.getData() : settingInfo.getSettings();

        int maxCell = keyRow.getLastCellNum();
        for (int i = 0; i < maxCell; i++) {
            Cell keyCell = keyRow.getCell(i);
            Cell valueCell = valueRow.getCell(i);

            if (keyCell == null || valueCell == null) continue;

            if (keyCell.getCellType() == CellType.STRING) {
                String key = keyCell.getStringCellValue().trim();
                String value = getCellValue(valueCell);
                switch (key) {
                    case SettingInfo.TEMP_TIPS:
                        settingInfo.getTemplates().put(key, value);
                        map.put(SettingInfo.TIP_LENGTH, String.valueOf(value.length()));
                        break;
                    case SettingInfo.TEMP_REASONS:
                        settingInfo.getTemplates().put(key, value);
                        map.put(SettingInfo.REASON_LENGTH, String.valueOf(value.length()));
                        break;
                    case SettingInfo.TEMP_DESCRIPTION:
                        settingInfo.getTemplates().put(key, value);
                        map.put(SettingInfo.DES_LENGTH, String.valueOf(value.length()));
                        break;
                    case SettingInfo.TEMP_BULLETS:
                        String[] parts = value.split("\n");
                        ArrayList<String> listBullets = new ArrayList<>();
                        for (String s : parts) {
                            if (!s.trim().isEmpty()) {
                                listBullets.add(s.trim());
                            }
                        }
                        settingInfo.setListBulletPoints(listBullets);
                        break;
                    default:
                        map.put(key, value);
                }
            }
        }
    }

    private static String getCellValue(Cell cell) {
        if (cell == null) return "";
        return switch (cell.getCellType()) {
            case STRING -> cell.getStringCellValue().trim();
            case NUMERIC -> {
                double value = cell.getNumericCellValue();
                if (value == Math.floor(value)) {
                    yield String.valueOf((long) value);
                } else {
                    yield String.valueOf(value);
                }
            }
            case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
            default -> "";
        };
    }

    public static boolean isCustomTemplate(String filePath) {
        try (FileInputStream fis = new FileInputStream(filePath);
             Workbook workbook = new XSSFWorkbook(fis)) {
            Sheet sheet = workbook.getSheetAt(0); // Lấy sheet đầu tiên
            if (sheet != null) {
                Row row = sheet.getRow(0); // Dòng đầu tiên (row 0)
                if (row != null) {
                    Cell cell = row.getCell(0); // Cột A (cell 0)
                    if (cell != null && cell.getCellType() == CellType.STRING) {
                        String value = cell.getStringCellValue();
                        if (value != null && value.contains("TemplateType")) {
                            return true;
                        }
                    }
                }
            }
        } catch (Exception e) {
            // Có thể log lỗi nếu cần
        }
        return false;
    }

    /**
     * Đọc file Excel và parse product IDs từ Sheet1
     * @param filePath Đường dẫn file Excel
     * @return Danh sách các ProductPage, mỗi page chứa tối đa 60 product IDs
     * @throws IOException Nếu có lỗi khi đọc file
     */
    public static ArrayList<ProductPage> readProductIdsFromExcel(String filePath) throws IOException {
        ArrayList<String> allProductIds = new ArrayList<>();
        
        try (FileInputStream fis = new FileInputStream(filePath);
             Workbook workbook = WorkbookFactory.create(fis)) {

            // Đọc sheet "Sheet1"
            Sheet sheet = workbook.getSheet("Sheet1");
            if (sheet == null) {
                throw new IOException("Sheet 'Sheet1' không tồn tại trong file Excel");
            }

            // Tìm cột đầu tiên chứa "ID Products"
            int productIdColumnIndex = findProductIdColumnIndex(sheet);
            if (productIdColumnIndex == -1) {
                throw new IOException("Không tìm thấy cột 'ID Products' hoặc 'Ali ID' trong Sheet1");
            }

            // Đọc tất cả product IDs từ cột này (bỏ qua row đầu tiên là title)
            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (row != null) {
                    Cell cell = row.getCell(productIdColumnIndex);
                    if (cell != null) {
                        String cellValue = getCellValue(cell).trim();
                        if (!cellValue.isEmpty()) {
                            // Loại bỏ tiền tố "GG_" để lấy productId
                            String productId = extractProductId(cellValue);
                            if (productId != null && !productId.isEmpty()) {
                                allProductIds.add(productId);
                            }
                        }
                    }
                }
            }
        }

        // Chia danh sách thành các trang, mỗi trang tối đa 60 phần tử
        return splitIntoPages(allProductIds, 60);
    }

    /**
     * Run Local Product: đọc thêm cột title và images (nếu có) của Sheet1, theo product ID.
     * Sản phẩm có đủ id + title + images sẽ gọi getProduct/v3 (v3 cần title + images do client gửi lên).
     * <ul>
     * <li>Cột title: tiêu đề "Title", "Product Title", "Product Name" hoặc "Tên sản phẩm".</li>
     * <li>Cột ảnh: mọi cột có tiêu đề chứa "image" (vd "Images", "Image 1", "Main Image"), đọc theo thứ tự cột.
     *     Một ô có thể chứa nhiều link, cách nhau bởi xuống dòng, dấu phẩy, chấm phẩy, dấu | hoặc dạng mảng JSON.</li>
     * </ul>
     * Chỉ giữ dòng có đủ title và ít nhất 1 ảnh; file không có cột title thì map rỗng (chạy v2 như cũ). Không ném lỗi.
     */
    public static Map<String, LocalProductInfo> readLocalProductInfos(String filePath) {
        Map<String, LocalProductInfo> result = new HashMap<>();
        try (FileInputStream fis = new FileInputStream(filePath);
             Workbook workbook = WorkbookFactory.create(fis)) {
            Sheet sheet = workbook.getSheet("Sheet1");
            if (sheet == null) return result;
            int idColumn = findProductIdColumnIndex(sheet);
            Row header = sheet.getRow(0);
            if (idColumn == -1 || header == null) return result;

            int titleColumn = -1;
            List<Integer> imageColumns = new ArrayList<>();
            for (int i = 0; i < header.getLastCellNum(); i++) {
                if (i == idColumn) continue;
                String name = getCellValue(header.getCell(i)).trim().toLowerCase();
                if (name.isEmpty()) continue;
                if (titleColumn == -1 && (name.equals("title") || name.equals("product title")
                        || name.equals("product name") || name.equals("tên sản phẩm"))) {
                    titleColumn = i;
                } else if (name.contains("image")) {
                    imageColumns.add(i);
                }
            }
            if (titleColumn == -1) return result;

            for (int r = 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;
                String productId = extractProductId(getCellValue(row.getCell(idColumn)).trim());
                if (productId == null || productId.isEmpty()) continue;
                LocalProductInfo info = new LocalProductInfo();
                info.id = productId;
                info.title = getCellValue(row.getCell(titleColumn)).trim();
                for (int c : imageColumns) {
                    for (String url : splitImageUrls(getCellValue(row.getCell(c)))) {
                        if (!info.images.contains(url)) info.images.add(url);
                    }
                }
                if (info.canUseV3()) result.put(productId, info);
            }
        } catch (Exception e) {
            System.out.println("readLocalProductInfos: " + e.getMessage());
        }
        return result;
    }

    /** Tách các link ảnh trong một ô: mảng JSON ["a","b"] hoặc phân tách bởi xuống dòng , ; | */
    private static List<String> splitImageUrls(String value) {
        List<String> urls = new ArrayList<>();
        if (value == null) return urls;
        String v = value.trim();
        if (v.startsWith("[") && v.endsWith("]")) {
            v = v.substring(1, v.length() - 1).replace("\"", "");
        }
        for (String part : v.split("[\r\n,;|]+")) {
            String url = part.trim();
            if (url.startsWith("http") || url.startsWith("//")) urls.add(url);
        }
        return urls;
    }

    public static final String LOCAL_DEFAULT_REGION = "US";
    public static final String LOCAL_DEFAULT_LOCALE = "en_US";
    public static final String LOCAL_DEFAULT_GOOGLE_SHEET_ID = "1RdibP8w1J50_FaWTA2fvHnvDTQ-1aLHBI01uVAAkuMs";

    /**
     * Đọc cấu hình Run Local Product từ sheet "Config" (nếu có) của file ID.
     * Tìm dòng tiêu đề có cột "Region", "Language" và/hoặc "GoogleSheetID", giá trị nằm ở dòng ngay dưới.
     * Thiếu sheet/cột/giá trị thì dùng mặc định: region = US, locale = en_US,
     * googleSheetId = LOCAL_DEFAULT_GOOGLE_SHEET_ID.
     * Cột "Choice only" (Yes/No, do màn Search ghi): chỉ nhận hàng AliExpress Choice.
     * @return {region, locale, googleSheetId, choiceOnly ("true" / "false")}
     */
    public static String[] readLocalRunConfig(String filePath) {
        String region = null;
        String locale = null;
        String googleSheetId = null;
        String choiceOnly = null;
        try (FileInputStream fis = new FileInputStream(filePath);
             Workbook workbook = WorkbookFactory.create(fis)) {
            Sheet sheet = null;
            for (int s = 0; s < workbook.getNumberOfSheets(); s++) {
                if ("Config".equalsIgnoreCase(workbook.getSheetName(s).trim())) {
                    sheet = workbook.getSheetAt(s);
                    break;
                }
            }
            if (sheet != null) {
                for (int r = sheet.getFirstRowNum(); r <= sheet.getLastRowNum(); r++) {
                    Row row = sheet.getRow(r);
                    if (row == null) continue;
                    int regionCol = -1;
                    int languageCol = -1;
                    int sheetIdCol = -1;
                    int choiceCol = -1;
                    for (Cell cell : row) {
                        if (cell.getCellType() != CellType.STRING) continue;
                        String label = cell.getStringCellValue().trim();
                        // "GoogleSheetID" — chấp nhận cả "Google Sheet ID", "google_sheet_id"
                        String normalized = label.replaceAll("[\\s_]", "");
                        if ("Region".equalsIgnoreCase(label)) regionCol = cell.getColumnIndex();
                        if ("Language".equalsIgnoreCase(label)) languageCol = cell.getColumnIndex();
                        if ("GoogleSheetID".equalsIgnoreCase(normalized)) sheetIdCol = cell.getColumnIndex();
                        if ("ChoiceOnly".equalsIgnoreCase(normalized)) choiceCol = cell.getColumnIndex();
                    }
                    if (regionCol == -1 && languageCol == -1 && sheetIdCol == -1 && choiceCol == -1) continue;

                    Row valueRow = sheet.getRow(r + 1);
                    if (valueRow != null) {
                        if (regionCol != -1) region = getCellValue(valueRow.getCell(regionCol)).trim();
                        if (languageCol != -1) locale = getCellValue(valueRow.getCell(languageCol)).trim();
                        if (sheetIdCol != -1) googleSheetId = getCellValue(valueRow.getCell(sheetIdCol)).trim();
                        if (choiceCol != -1) choiceOnly = getCellValue(valueRow.getCell(choiceCol)).trim();
                    }
                    break;
                }
            }
        } catch (Exception e) {
            System.out.println("readLocalRunConfig: " + e.getMessage());
        }
        return new String[]{
                region == null || region.isEmpty() ? LOCAL_DEFAULT_REGION : region.toUpperCase(),
                locale == null || locale.isEmpty() ? LOCAL_DEFAULT_LOCALE : locale,
                googleSheetId == null || googleSheetId.isEmpty() ? LOCAL_DEFAULT_GOOGLE_SHEET_ID : googleSheetId,
                String.valueOf(isYes(choiceOnly))
        };
    }

    /** "Yes" / "Y" / "true" / "1" / "x" (không phân biệt hoa thường). */
    private static boolean isYes(String value) {
        if (value == null) return false;
        String v = value.trim().toLowerCase();
        return v.equals("yes") || v.equals("y") || v.equals("true") || v.equals("1") || v.equals("x")
                || v.equals("1.0") || v.equals("có");
    }

    /**
     * Tìm index của cột chứa "ID Products"
     */
    private static int findProductIdColumnIndex(Sheet sheet) {
        Row firstRow = sheet.getRow(0);
        if (firstRow == null) {
            return -1;
        }

        for (int i = 0; i < firstRow.getLastCellNum(); i++) {
            Cell cell = firstRow.getCell(i);
            if (cell != null && cell.getCellType() == CellType.STRING) {
                String cellValue = cell.getStringCellValue().trim();
                if ("ID Products".equalsIgnoreCase(cellValue) || "Ali ID".equalsIgnoreCase(cellValue)
                        || "ProductIds".equalsIgnoreCase(cellValue)) {
                    return i;
                }
            }
        }
        return -1;
    }

    /**
     * Loại bỏ tiền tố "GG_" để lấy product ID
     */
    private static String extractProductId(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        
        String trimmed = value.trim();
        if (trimmed.startsWith("GG_")) {
            return trimmed.substring(3); // Loại bỏ "GG_"
        }
        
        return trimmed; // Trả về nguyên gốc nếu không có tiền tố
    }

    /**
     * Chia danh sách thành các trang, mỗi trang tối đa maxItemsPerPage phần tử
     */
    private static ArrayList<ProductPage> splitIntoPages(List<String> allIds, int maxItemsPerPage) {
        ArrayList<ProductPage> pages = new ArrayList<>();
        
        if (allIds.isEmpty()) {
            return pages;
        }

        int totalItems = allIds.size();
        int totalPages = (int) Math.ceil((double) totalItems / maxItemsPerPage);

        for (int pageIndex = 0; pageIndex < totalPages; pageIndex++) {
            int startIndex = pageIndex * maxItemsPerPage;
            int endIndex = Math.min(startIndex + maxItemsPerPage, totalItems);

            ArrayList<String> pageIds = new ArrayList<>(allIds.subList(startIndex, endIndex));
            ProductPage page = new ProductPage(pageIndex + 1, pageIds);
            pages.add(page);
        }

        return pages;
    }
}