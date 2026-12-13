package com.phanduy.aliexscrap.interfaces;

import java.io.File;

/**
 * Chạy 1 file ID theo luồng Run Local Product của màn hình chính (dùng Config file, Amazon template,
 * executor và bảng tiến độ của màn hình chính). Màn hình Search Products dùng để "Fetching search data".
 */
public interface LocalFileRunner {


    /**
     * Kiểm tra màn hình chính đã sẵn sàng (Config file, Amazon template) và không chạy luồng khác,
     * rồi giữ chỗ: trong lúc giữ chỗ màn hình chính khoá Start / Run Local Product.
     * Chạy trên FX thread.
     * @return null nếu giữ chỗ được, ngược lại là thông báo lỗi
     */
    String beginExternalRun(String productOutputFolder);

    /** Trả chỗ (kết thúc / dừng). Chạy trên FX thread. */
    void endExternalRun();

    /** Số sản phẩm sẽ chạy trong file (để hiển thị tổng). Trả -1 nếu đọc lỗi. */
    int countProducts(File file);

    /**
     * Chạy 1 file và chờ đến khi xong, kể cả ghi xong file kết quả (gọi từ background thread, không phải FX thread).
     * @param ignoreCache true: không đọc cache, luôn gọi server cho từng sản phẩm (kết quả vẫn lưu đè cache)
     * @param cacheDate ngày của cache sản phẩm (ddMMyyyy): chạy tiếp sau khi hết quota thì dùng lại cache của ngày
     *                  đã chạy để sản phẩm đã lấy không tốn request lại; null = hôm nay
     * @return null nếu chạy xong, ngược lại là thông báo lỗi
     */
    String runFileBlocking(File file, boolean ignoreCache, String cacheDate, ProductResultListener listener) throws InterruptedException;

    /** Server đã báo hết quota request trong ngày (các trang đang chạy bị dừng, chờ có quota). */
    boolean isQuotaLimited();

    /** Dừng các task đang chạy (giống Stop của Run Local Product). */
    void stopExternalRun();
}
