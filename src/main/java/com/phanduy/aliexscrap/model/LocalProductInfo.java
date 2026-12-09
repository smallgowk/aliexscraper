package com.phanduy.aliexscrap.model;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Thông tin cơ bản của một sản phẩm đọc từ file ID (Run Local Product): cột title và images.
 * Sản phẩm có đủ id + title + images thì gọi getProduct/v3 (v3 không tự lấy được title và ảnh gallery),
 * chỉ có id thì gọi v2.
 */
public class LocalProductInfo {
    public String id;
    public String title;
    /** Ảnh gallery, ảnh chính đứng đầu. */
    public List<String> images = new ArrayList<>();

    /** Có đủ 3 thông tin id, title, images: gọi thẳng getProduct/v3. Thiếu thì gọi v2. */
    public boolean canUseV3() {
        return id != null && !id.trim().isEmpty()
                && title != null && !title.trim().isEmpty()
                && images != null && !images.isEmpty();
    }

    public static LocalProductInfo of(String id, String title, String image) {
        LocalProductInfo info = new LocalProductInfo();
        info.id = id == null ? null : id.trim();
        info.title = title == null ? "" : title.trim();
        if (image != null && !image.trim().isEmpty()) {
            info.images.add(image.trim());
        }
        return info;
    }

    /**
     * Trường "products" của tin CRAWLING (extension gửi qua server): [{id, title, image}, ...], dạng mảng
     * hoặc chuỗi JSON. Theo id; tin từ server / extension cũ không có trường này thì trả map rỗng (gọi v2).
     */
    public static Map<String, LocalProductInfo> fromCrawlingMessage(JsonObject message) {
        Map<String, LocalProductInfo> out = new HashMap<>();
        if (message == null || !message.has("products") || message.get("products").isJsonNull()) return out;
        try {
            JsonElement products = message.get("products");
            if (products.isJsonPrimitive()) {
                products = JsonParser.parseString(products.getAsString());
            }
            if (!products.isJsonArray()) return out;
            for (JsonElement el : products.getAsJsonArray()) {
                if (el == null || !el.isJsonObject()) continue;
                JsonObject p = el.getAsJsonObject();
                String id = stringOf(p, "id");
                if (id == null || id.trim().isEmpty()) continue;
                LocalProductInfo info = of(id, stringOf(p, "title"), stringOf(p, "image"));
                out.putIfAbsent(info.id, info);
            }
        } catch (Exception ignore) {
            // products hỏng: vẫn chạy theo listProducts (v2)
        }
        return out;
    }

    private static String stringOf(JsonObject o, String key) {
        if (!o.has(key) || o.get(key).isJsonNull()) return null;
        try {
            return o.get(key).getAsString();
        } catch (Exception e) {
            return null;
        }
    }
}
