package com.phanduy.aliexscrap.api;

import com.phanduy.aliexscrap.model.response.*;
import com.phanduy.aliexscrap.model.request.*;
import com.phanduy.aliexscrap.model.request.UpdateCrawlSignatureReq;
import com.phanduy.aliexscrap.model.response.UpdateCrawlSignatureResponse;
import com.phanduy.aliexscrap.utils.StringUtils;
import retrofit2.Call;
import retrofit2.Response;

import java.io.IOException;
import java.util.List;

public class ApiCall {

    private static ApiCall apiCall;

    public ApiCall() {
        this.apiService = ApiClient.getClient().create(ApiService.class);
        this.apiGGService = ApiClient.getGGClient().create(ApiService.class);
        this.apiServiceNoLog = ApiClient.getClientNoLog().create(ApiService.class);
    }

    public static ApiCall getInstance() {
        if (apiCall == null) {
            apiCall = new ApiCall();
        }
        return apiCall;
    }

    ApiService apiService;
    ApiService apiGGService;
    ApiService apiServiceNoLog;

    public ConfigInfo getConfig(CheckConfigsReq checkConfigsReq) {
        Call<ApiResponse<ConfigInfo>> call = apiService.checkConfig(checkConfigsReq);
        Response<ApiResponse<ConfigInfo>> response = null;
        try {
            response = call.execute();
        } catch (IOException e) {
            return null;
        }

        if (response.isSuccessful() && response.body() != null) {
            return response.body().getData();
        }
        return null;
    }

    public GetStoreInfoRapidData getStoreInfoRapidData(GetStoreInfoRapidDataReq getStoreInfoRapidDataReq) {
        Call<ApiResponse<GetStoreInfoRapidData>> call = apiService.getStoreInfo(getStoreInfoRapidDataReq);
        Response<ApiResponse<GetStoreInfoRapidData>> response = null;
        try {
            response = call.execute();
        } catch (IOException e) {
            return null;
        }

        if (response.isSuccessful() && response.body() != null) {
            return response.body().getData();
        }
        return null;
    }

    public GetPageRapidData getPageData(GetPageDataRapidDataReq getPageDataRapidDataReq) {
        Call<ApiResponse<GetPageRapidData>> call = apiService.getPageData(getPageDataRapidDataReq);
        Response<ApiResponse<GetPageRapidData>> response = null;
        try {
            response = call.execute();
        } catch (IOException e) {
            return null;
        }

        if (response.isSuccessful() && response.body() != null) {
            return response.body().getData();
        }
        return null;
    }

    public GetPageRapidData searchPageData(SearchRapidReq request) {
        Call<ApiResponse<GetPageRapidData>> call = apiService.searchRapidData(request);
        Response<ApiResponse<GetPageRapidData>> response = null;
        try {
            response = call.execute();
        } catch (IOException e) {
            return null;
        }

        if (response.isSuccessful() && response.body() != null) {
            return response.body().getData();
        }
        return null;
    }

    public TransformCrawlResponse getNewTemplateProduct(TransformRapidDataReq request) throws Exception {
        Call<ApiResponse<TransformCrawlResponse>> call = apiServiceNoLog.getNewTemplateProduct(request);
        Response<ApiResponse<TransformCrawlResponse>> response = null;
        try {
            response = call.execute();
        } catch (IOException e) {
            return null;
        }

        if (response.isSuccessful() && response.body() != null) {
            TransformCrawlResponse data = response.body().getData();
            data.setRemainRequest(response.body().getRemainRequest());
            return data;
        } else {
            if (response.body() != null && response.body().error != null) {
                throw new Exception(response.body().error);
            } else {
                return null;
            }
        }
    }

    public TransformCrawlResponse getNewTemplateProductV3(TransformRapidDataV3Req request) throws Exception {
        return executeProductCall(apiServiceNoLog.getNewTemplateProductV3(request));
    }

    /**
     * Tra trước title + ảnh Affiliate cho một trang sản phẩm. Trả về các id có trong chương trình
     * affiliate (gọi getProduct/v3 được kể cả khi không có title). Lỗi (server cũ, mất mạng...): trả tập rỗng,
     * các sản phẩm đi theo luồng cũ.
     */
    public java.util.Set<String> affiliatePrefetch(AffiliatePrefetchReq request) {
        java.util.Set<String> found = new java.util.HashSet<>();
        try {
            Response<ApiResponse<AffiliatePrefetchRes>> response = apiServiceNoLog.affiliatePrefetch(request).execute();
            ApiResponse<AffiliatePrefetchRes> body = response.body();
            if (response.isSuccessful() && body != null && body.getData() != null && body.getData().found != null) {
                found.addAll(body.getData().found);
                System.out.println("affiliate prefetch: " + request.ids.size() + " id, có " + found.size()
                        + ", không có " + body.getData().notFound.size() + ", " + body.getData().tookMs + " ms");
            } else {
                System.out.println("affiliate prefetch failed: HTTP " + response.code());
            }
        } catch (Exception e) {
            System.out.println("affiliate prefetch failed: " + e.getMessage());
        }
        return found;
    }

    public TransformCrawlResponse getOldTemplateProductV3(TransformRapidDataV3Req request) throws Exception {
        return executeProductCall(apiServiceNoLog.getOldTemplateProductV3(request));
    }

    /**
     * Gọi getProduct/v3. Thành công: giống v2. Lỗi (không có data hoặc HTTP lỗi): ném Exception kèm message
     * của server (vd "title is required", "item_sku: status 205 ...") để ghi vào danh sách sản phẩm lỗi.
     */
    private TransformCrawlResponse executeProductCall(Call<ApiResponse<TransformCrawlResponse>> call) throws Exception {
        Response<ApiResponse<TransformCrawlResponse>> response;
        try {
            response = call.execute();
        } catch (IOException e) {
            throw new Exception("getProduct/v3: " + e.getMessage(), e);
        }
        ApiResponse<TransformCrawlResponse> body = response.body();
        if (response.isSuccessful() && body != null && body.getData() != null) {
            TransformCrawlResponse data = body.getData();
            data.setRemainRequest(body.getRemainRequest());
            return data;
        }
        String reason;
        if (body != null) {
            reason = "status " + body.status + ": " + (body.message != null ? body.message : body.error);
        } else {
            reason = "HTTP " + response.code() + " " + response.message();
        }
        System.out.println("getProduct/v3 failed: " + reason);
        throw new Exception("getProduct/v3 " + reason);
    }

    public TransformCrawlResponse getOldTemplateProduct(TransformRapidDataReq request) throws Exception {
        Call<ApiResponse<TransformCrawlResponse>> call = apiServiceNoLog.getOldTemplateProduct(request);
        Response<ApiResponse<TransformCrawlResponse>> response = null;
        try {
            response = call.execute();
        } catch (IOException e) {
            return null;
        }

        if (response.isSuccessful() && response.body() != null) {
            TransformCrawlResponse data = response.body().getData();
            data.setRemainRequest(response.body().getRemainRequest());
            return data;
        } else {
            if (response.body() != null && response.body().error != null) {
                throw new Exception(response.body().error);
            } else {
                return null;
            }
        }
    }

    public CheckInfoResponse checkInfo(CheckInfoReq request) throws Exception {
        Call<ApiResponse<CheckInfoResponse>> call = apiService.checkSerialInfo(request);
        Response<ApiResponse<CheckInfoResponse>> response = null;
        try {
            response = call.execute();
        } catch (IOException e) {
            return null;
        }

        if (response.isSuccessful() && response.body() != null) {
            return response.body().getData();
        } else {
            if (response.body() != null && response.body().error != null) {
                throw new Exception(response.body().error);
            } else {
                return null;
            }
        }
    }

    public List<String> getAliexProducts(GetAliexProductsReq req) throws Exception {
        Call<ApiResponse<List<String>>> call = apiGGService.getAliexProducts(req);
        Response<ApiResponse<List<String>>> response = null;
        try {
            response = call.execute();
        } catch (IOException e) {
            return null;
        }

        if (response.isSuccessful() && response.body() != null) {
            return response.body().getData();
        } else {
            if (response.body() != null && response.body().error != null) {
                throw new Exception(response.body().error);
            } else {
                return null;
            }
        }
    }

    public UpdateCrawlSignatureResponse updateCrawlSignature(UpdateCrawlSignatureReq req) throws Exception {
        if (StringUtils.isEmpty(req.id)) return null;
        Call<ApiResponse<UpdateCrawlSignatureResponse>> call = apiGGService.updateCrawlSignature(req);
        Response<ApiResponse<UpdateCrawlSignatureResponse>> response = null;
        try {
            response = call.execute();
        } catch (IOException e) {
            return null;
        }

        if (response.isSuccessful() && response.body() != null) {
            return response.body().getData();
        } else {
            if (response.body() != null && response.body().error != null) {
                throw new Exception(response.body().error);
            } else {
                return null;
            }
        }
    }
}
