package com.phanduy.aliexscrap.api;

import com.phanduy.aliexscrap.model.response.CheckInfoResponse;
import com.phanduy.aliexscrap.model.response.ConfigInfo;
import com.phanduy.aliexscrap.model.response.GetPageRapidData;
import com.phanduy.aliexscrap.model.response.TransformCrawlResponse;
import com.phanduy.aliexscrap.model.request.*;
import com.phanduy.aliexscrap.model.request.GetStoreInfoRapidDataReq;
import com.phanduy.aliexscrap.model.request.UpdateCrawlSignatureReq;
import com.phanduy.aliexscrap.model.response.*;
import com.phanduy.aliexscrap.model.response.UpdateCrawlSignatureResponse;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.POST;

import java.util.List;

public interface ApiService {
    @POST("pltool/getStoreInfos")
    Call<ApiResponse<StoreInfoResponseData>> getFullStoreInfo(@Body GetStoreInfosReq request);

    @POST("pltool/getItemsByCategory")
    Call<ApiResponse<GetItemsByCategoryResponseData>> getItemsByCategory(@Body GetItemsByCategoryReq request);

    @POST("pltool/rapid/getProductInfo")
    Call<ApiResponse<NewTransformCrawlResponse>> getProductInfo(@Body TransformRapidDataReqV3 request);

    @POST("pltool/rapid/getProduct/v2/check_configs")
    Call<ApiResponse<ConfigInfo>> checkConfig(@Body CheckConfigsReq request);

    @POST("pltool/rapid/getProduct/v2/storeInfo")
    Call<ApiResponse<GetStoreInfoRapidData>> getStoreInfo(@Body GetStoreInfoRapidDataReq request);

    @POST("pltool/rapid/getProduct/v2/pageInfo")
    Call<ApiResponse<GetPageDataResponse>> getListProductByPage(@Body GetListProductByPageReq request);

    @POST("pltool/rapid/getProduct/classic")
    Call<ApiResponse<NewTransformCrawlResponse>> getProductOld(@Body NewTransformRapidDataReq request);

    @POST("pltool/rapid/getProduct/v2/pageInfo")
    Call<ApiResponse<GetPageRapidData>> getPageData(@Body GetPageDataRapidDataReq request);

    // Search sản phẩm theo từ khóa (1 trang, tối đa 20 sản phẩm). data là JsonElement vì khi bị từ chối
    // (serial/quota) server trả BaseResModel thay vì RapidSearchPageResponse.
    @POST("pltool/rapid/search")
    Call<ApiResponse<com.google.gson.JsonElement>> rapidSearch(@Body RapidSearchReq request);

    @POST("pltool/rapid/search/crawl/start")
    Call<ApiResponse<com.google.gson.JsonElement>> rapidCrawlStart(@Body RapidSearchCrawlReq request);

    @POST("pltool/rapid/search/crawl/status")
    Call<ApiResponse<com.google.gson.JsonElement>> rapidCrawlStatus(@Body RapidSearchCrawlReq request);

    @POST("pltool/rapid/search/crawl/items")
    Call<ApiResponse<com.google.gson.JsonElement>> rapidCrawlItems(@Body RapidSearchCrawlReq request);

    @POST("pltool/rapid/search/crawl/resume")
    Call<ApiResponse<com.google.gson.JsonElement>> rapidCrawlResume(@Body RapidSearchCrawlReq request);

    @POST("pltool/rapid/search/crawl/cancel")
    Call<ApiResponse<com.google.gson.JsonElement>> rapidCrawlCancel(@Body RapidSearchCrawlReq request);

    @POST("pltool/rapid/search/crawl/find")
    Call<ApiResponse<com.google.gson.JsonElement>> rapidCrawlFind(@Body RapidSearchCrawlReq request);

    @POST("pltool/rapid/getProduct/v2/search")
    Call<ApiResponse<GetPageRapidData>> searchRapidData(@Body SearchRapidReq request);

    @POST("pltool/rapid/getProduct/v2/new")
    Call<ApiResponse<TransformCrawlResponse>> getNewTemplateProduct(@Body TransformRapidDataReq request);

    @POST("pltool/rapid/getProduct/v2")
    Call<ApiResponse<TransformCrawlResponse>> getOldTemplateProduct(@Body TransformRapidDataReq request);

    /** v3: backup khi v2 lỗi. Response giống v2; body cần thêm title + images. */
    @POST("pltool/rapid/getProduct/v3/new")
    Call<ApiResponse<TransformCrawlResponse>> getNewTemplateProductV3(@Body TransformRapidDataV3Req request);

    @POST("pltool/rapid/getProduct/v3")
    Call<ApiResponse<TransformCrawlResponse>> getOldTemplateProductV3(@Body TransformRapidDataV3Req request);

    /** Tra trước title + ảnh Affiliate cho tối đa 100 id (server gom 20 id mỗi lần gọi AliExpress). */
    @POST("pltool/affiliate/prefetch")
    Call<ApiResponse<AffiliatePrefetchRes>> affiliatePrefetch(@Body AffiliatePrefetchReq request);

    @POST("clientinfo/checkserial/new")
    Call<ApiResponse<CheckInfoResponse>> checkSerialInfo(@Body CheckInfoReq request);

    @POST("ggsheet/getAliexProducts")
    Call<ApiResponse<List<String>>> getAliexProducts(@Body GetAliexProductsReq request);

    @POST("ggsheet/updateCrawlSignature")
    Call<ApiResponse<UpdateCrawlSignatureResponse>> updateCrawlSignature(@Body UpdateCrawlSignatureReq request);
}
