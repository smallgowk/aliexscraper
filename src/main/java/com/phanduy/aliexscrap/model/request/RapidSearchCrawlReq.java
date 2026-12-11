package com.phanduy.aliexscrap.model.request;

/**
 * Body chung cho pltool/rapid/search/crawl/{start,status,items,resume,cancel} (rapid-search-api.md, mục 3.1).
 * Field nào không dùng thì để null; Gson bỏ qua field null nên server dùng giá trị mặc định.
 */
public class RapidSearchCrawlReq {
    public String diskSerialNumber;
    public String module;
    public String query;
    public String region;
    public String locale;
    public String currency;
    public Integer maxRequests;
    public Integer parallelism;
    public String jobId;
    public Integer page;
    public Integer pageSize;
    /** Start: server bỏ sản phẩm được đánh giá dưới 4 sao, giữ sản phẩm chưa có đánh giá (giống bộ lọc "4★ & up" trên web). */
    public Boolean fourStarsUp;
    /** Start: server chỉ giữ hàng AliExpress Choice (chỉ hỗ trợ thị trường US). */
    public Boolean choiceOnly;

    public static RapidSearchCrawlReq start(String diskSerialNumber, String module, String query, String region,
                                            String locale, String currency, int maxRequests, int parallelism) {
        RapidSearchCrawlReq req = new RapidSearchCrawlReq();
        req.diskSerialNumber = diskSerialNumber;
        req.module = module;
        req.query = query;
        req.region = region;
        req.locale = locale;
        req.currency = currency;
        req.maxRequests = maxRequests;
        req.parallelism = parallelism;
        return req;
    }

    public static RapidSearchCrawlReq resume(String jobId, String diskSerialNumber, String module,
                                             int maxRequests, int parallelism) {
        RapidSearchCrawlReq req = new RapidSearchCrawlReq();
        req.jobId = jobId;
        req.diskSerialNumber = diskSerialNumber;
        req.module = module;
        req.maxRequests = maxRequests;
        req.parallelism = parallelism;
        return req;
    }

    /** Tìm lượt tìm đang dừng / đang chạy của tài khoản cho cùng từ khóa, thị trường và bộ lọc. */
    public static RapidSearchCrawlReq find(String diskSerialNumber, String module, String query, String region,
                                           boolean fourStarsUp, boolean choiceOnly) {
        RapidSearchCrawlReq req = new RapidSearchCrawlReq();
        req.diskSerialNumber = diskSerialNumber;
        req.module = module;
        req.query = query;
        req.region = region;
        req.fourStarsUp = fourStarsUp;
        req.choiceOnly = choiceOnly;
        return req;
    }

    public static RapidSearchCrawlReq job(String jobId) {
        RapidSearchCrawlReq req = new RapidSearchCrawlReq();
        req.jobId = jobId;
        return req;
    }

    public static RapidSearchCrawlReq items(String jobId, int page, int pageSize) {
        RapidSearchCrawlReq req = job(jobId);
        req.page = page;
        req.pageSize = pageSize;
        return req;
    }
}
