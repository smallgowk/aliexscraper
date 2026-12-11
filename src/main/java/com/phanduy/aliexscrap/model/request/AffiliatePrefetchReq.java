package com.phanduy.aliexscrap.model.request;

import java.util.ArrayList;
import java.util.List;

/** Body của pltool/affiliate/prefetch: tra trước title + ảnh Affiliate cho 1 trang sản phẩm (tối đa 100 id). */
public class AffiliatePrefetchReq {
    public String diskSerialNumber;
    /** Cùng storeSign với toolAndStoreInfo.storeSign của các lần gọi getProduct/v3 sau đó. */
    public String storeSign;
    public List<String> ids = new ArrayList<>();
}
