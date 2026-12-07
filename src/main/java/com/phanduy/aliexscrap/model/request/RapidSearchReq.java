package com.phanduy.aliexscrap.model.request;

/**
 * Body cho POST pltool/rapid/search (xem rapid-search-api.md, mục 2.1).
 */
public class RapidSearchReq {
    public String diskSerialNumber;
    public String module;
    public String query;
    public String region;
    public String locale;
    public String currency;
    public String sort;
    public int page;

    public RapidSearchReq(String diskSerialNumber, String module, String query,
                          String region, String locale, String currency, int page) {
        this.diskSerialNumber = diskSerialNumber;
        this.module = module;
        this.query = query;
        this.region = region;
        this.locale = locale;
        this.currency = currency;
        this.sort = "default";
        this.page = page;
    }
}
