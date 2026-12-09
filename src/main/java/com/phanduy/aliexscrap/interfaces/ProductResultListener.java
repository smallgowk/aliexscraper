package com.phanduy.aliexscrap.interfaces;

/**
 * Kết quả từng sản phẩm của Run Local Product / Fetching search data, gọi từ thread crawl.
 */
@FunctionalInterface
public interface ProductResultListener {
    /**
     * @param productId id sản phẩm
     * @param success   true nếu lấy được dữ liệu
     * @param error     nguyên nhân lỗi (null khi thành công)
     */
    void onResult(String productId, boolean success, String error);
}
