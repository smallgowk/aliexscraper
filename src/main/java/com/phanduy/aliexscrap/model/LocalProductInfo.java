package com.phanduy.aliexscrap.model;

import java.util.ArrayList;
import java.util.List;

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
}
