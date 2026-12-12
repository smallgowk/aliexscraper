package com.phanduy.aliexscrap.model.request;

public class StoreInfoDataReq {
    public String link;
    public String storeName;
    public String keyword;
    public String age;
    public String score;
    public String followers;
    public String sold;
    /** Seller id thật của store (dùng cho store_item_search), rỗng khi không biết. */
    public String sellerId;

    public StoreInfoDataReq(String link, String storeName, String keyword, String age, String score, String followers, String sold) {
        this.link = link;
        this.storeName = storeName;
        this.keyword = keyword;
        this.age = age;
        this.score = score;
        this.followers = followers;
        this.sold = sold;
    }

    /**
     * Gắn sellerId, bỏ qua khi nó chỉ là storeId (v2 gán sellerId = storeId khi Rapid không trả sellerId):
     * id đó không dùng được với store_item_search.
     */
    public StoreInfoDataReq withSellerId(String sellerId, String storeId) {
        String id = sellerId == null ? "" : sellerId.trim();
        this.sellerId = id.isEmpty() || id.equals(storeId == null ? null : storeId.trim()) ? "" : id;
        return this;
    }
}
