package com.phanduy.aliexscrap.model.request;

import java.util.ArrayList;
import java.util.List;

/**
 * Body của pltool/rapid/getProduct/v3 và /v3/new: giống hệt request v2, thêm title và images
 * (server v3 không lấy được 2 thông tin này từ Rapid).
 */
public class TransformRapidDataV3Req extends TransformRapidDataReq {
    public String productId;
    public String title;
    public List<String> images;
    /** Chỉ nhận hàng AliExpress Choice: server trả lỗi NOT_CHOICE cho sản phẩm không phải Choice. */
    public boolean choiceOnly;

    public TransformRapidDataV3Req(TransformRapidDataReq base, String title, List<String> images) {
        super();
        this.id = base.id;
        this.productId = base.id;
        this.currency = base.currency;
        this.region = base.region;
        this.locale = base.locale;
        this.module = base.module;
        this.runLocal = base.runLocal;
        this.toolAndStoreInfo = base.toolAndStoreInfo;
        this.title = title;
        this.images = images != null ? new ArrayList<>(images) : new ArrayList<String>();
    }
}
