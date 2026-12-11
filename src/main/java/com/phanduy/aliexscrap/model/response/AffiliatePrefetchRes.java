package com.phanduy.aliexscrap.model.response;

import java.util.ArrayList;
import java.util.List;

/** Kết quả pltool/affiliate/prefetch. */
public class AffiliatePrefetchRes {
    /** Có trong chương trình affiliate: gọi getProduct/v3 được, không cần title (server lấy title + ảnh Affiliate). */
    public List<String> found = new ArrayList<>();
    /** Không có trong chương trình affiliate: getProduct/v3 cần title + ảnh từ client. */
    public List<String> notFound = new ArrayList<>();
    /** Chưa biết (Affiliate lỗi hoặc chưa trả kịp). */
    public List<String> unknown = new ArrayList<>();
    public long tookMs;
}
