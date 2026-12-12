package com.phanduy.aliexscrap.search;

import com.google.gson.Gson;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Danh sách từ khóa của một lần bấm Search ("iphone, ipad"): tìm lần lượt từng từ khóa, xong từ khóa này
 * (server báo DONE) thì sang từ khóa sau. Lưu trong prefs (JSON) để tắt app / sang ngày mới vẫn biết đang ở
 * từ khóa nào mà chạy tiếp cho đúng.
 */
public class KeywordBatch {

    /** Ô từ khóa chỉ được có chữ cái (a-z, A-Z), chữ số, dấu gạch ngang, dấu cách và dấu phẩy. */
    private static final Pattern VALID_INPUT = Pattern.compile("[A-Za-z0-9 ,-]+");
    private static final Gson GSON = new Gson();

    public List<String> keywords = new ArrayList<>();
    /** Từ khóa đang tìm (0-based). */
    public int index;
    public String regionOption;
    public boolean choiceOnly;
    public boolean fourStarsUp;
    public String outputFolder;
    /** Người dùng chọn "Tìm lại từ đầu": các từ khóa sau cũng tạo lượt tìm mới, không chạy tiếp lượt cũ. */
    public boolean fresh;
    /** Bắt đầu từ khóa hiện tại bị từ chối vì hết quota ngày: tự chạy tiếp sẽ thử bắt đầu lại. */
    public boolean waitingStart;

    /**
     * Tách ô từ khóa theo dấu phẩy: bỏ khoảng trắng thừa, bỏ phần rỗng, bỏ từ khóa trùng (không phân biệt hoa
     * thường). Trả null khi có ký tự không phải chữ cái, chữ số, dấu gạch ngang, dấu cách hay dấu phẩy; danh sách rỗng khi không có
     * từ khóa nào (vd: ", ,").
     */
    public static List<String> parse(String input) {
        if (input == null) return new ArrayList<>();
        String text = input.trim();
        if (text.isEmpty()) return new ArrayList<>();
        if (!VALID_INPUT.matcher(text).matches()) return null;
        Set<String> seen = new LinkedHashSet<>();
        List<String> keywords = new ArrayList<>();
        for (String part : text.split(",")) {
            String keyword = part.trim().replaceAll("\\s+", " ");
            if (!keyword.isEmpty() && seen.add(keyword.toLowerCase(Locale.ROOT))) keywords.add(keyword);
        }
        return keywords;
    }

    public String current() {
        return index >= 0 && index < keywords.size() ? keywords.get(index) : null;
    }

    public boolean hasNext() {
        return index + 1 < keywords.size();
    }

    public int size() {
        return keywords.size();
    }

    /** Chữ hiện lại trong ô từ khóa, vd "iphone, ipad". */
    public String text() {
        return String.join(", ", keywords);
    }

    /** Cùng danh sách từ khóa (không phân biệt hoa thường), thị trường, bộ lọc và Output Folder. */
    public boolean sameAs(List<String> otherKeywords, String regionOption, boolean choiceOnly, boolean fourStarsUp,
                          String outputFolder) {
        if (otherKeywords == null || otherKeywords.size() != keywords.size()) return false;
        for (int i = 0; i < keywords.size(); i++) {
            if (!keywords.get(i).equalsIgnoreCase(otherKeywords.get(i))) return false;
        }
        return eq(this.regionOption, regionOption) && this.choiceOnly == choiceOnly && this.fourStarsUp == fourStarsUp
                && sameFolder(this.outputFolder, outputFolder);
    }

    /** Lượt tìm của {@code keyword} (cùng Output Folder) là từ khóa đang tìm của danh sách này. */
    public boolean isCurrent(String keyword, String outputFolder) {
        String current = current();
        return current != null && current.equalsIgnoreCase(keyword == null ? "" : keyword.trim())
                && sameFolder(this.outputFolder, outputFolder);
    }

    public String toJson() {
        return GSON.toJson(this);
    }

    /** null khi chưa có / hỏng. */
    public static KeywordBatch fromJson(String json) {
        if (json == null || json.trim().isEmpty()) return null;
        try {
            KeywordBatch b = GSON.fromJson(json, KeywordBatch.class);
            return b == null || b.keywords == null || b.current() == null ? null : b;
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean eq(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }

    private static boolean sameFolder(String a, String b) {
        if (a == null || b == null) return false;
        return new File(a).getAbsoluteFile().equals(new File(b).getAbsoluteFile());
    }
}
