/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package com.phanduy.aliexscrap.controller.thread;

import com.phanduy.aliexscrap.config.Configs;
import com.phanduy.aliexscrap.controller.SocketManager;
import com.phanduy.aliexscrap.interfaces.CrawlProcessListener;
import com.phanduy.aliexscrap.model.aliex.store.AliexPageInfo;
import com.phanduy.aliexscrap.model.aliex.store.AliexStoreInfo;
import com.phanduy.aliexscrap.controller.inputprocess.TransformStoreInput;
import com.phanduy.aliexscrap.controller.CacheSvs;
import com.phanduy.aliexscrap.controller.transform.ProcessStoreInfoSvs;
import com.google.gson.Gson;
import com.phanduy.aliexscrap.model.aliex.store.inputdata.BaseStoreOrderInfo;
import com.phanduy.aliexscrap.model.request.*;
import com.phanduy.aliexscrap.api.ApiCall;
import com.phanduy.aliexscrap.api.ApiClient;
import com.phanduy.aliexscrap.api.ApiService;
import com.phanduy.aliexscrap.model.response.*;
import com.phanduy.aliexscrap.utils.ComputerIdentifier;
import com.phanduy.aliexscrap.utils.DialogUtil;
import com.phanduy.aliexscrap.utils.StringUtils;
import com.phanduy.aliexscrap.utils.Utils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static com.phanduy.aliexscrap.model.response.CheckInfoResponse.PRODUCT_LIMIT_IN_DAY;

/**
 *
 * @author duyuno
 */
public class ProcessCrawlRapidNoCrawlThread extends Thread {

    BaseStoreOrderInfo baseStoreOrderInfo;
    HashMap<String, String> toolParams;
    CrawlProcessListener crawlProcessListener;
    ProcessStoreInfoSvs processStoreInfoSvs;
    ApiService apiService;
    ApiService apiServiceNoLog;
    String signature;
    String linkSheetId;
    String pageNumber;
    ArrayList<String> listProducts;
    boolean fromRemote = true;
    // Chạy từ file ID local (Run Local Product): không phụ thuộc socket extension, không ban signature
    boolean isLocalRun = false;
    // Run Local Product: region/locale đọc từ sheet Config của file ID (mặc định US / en_US)
    String localRegion = "US";
    String localLocale = "en_US";
    // Run Local Product: tên cache cố định theo file ID (signature có timestamp nên mỗi lần chạy khác nhau)
    String localCacheName = null;

    // Run Local Product: báo kết quả từng sản phẩm (thành công / lỗi + nguyên nhân) để UI hiển thị
    private com.phanduy.aliexscrap.interfaces.ProductResultListener productResultListener;

    public void setProductResultListener(com.phanduy.aliexscrap.interfaces.ProductResultListener listener) {
        this.productResultListener = listener;
    }

    private void reportProductResult(String productId, boolean success, String error) {
        if (productResultListener != null && !CrawlExecutor.isStopRequested(runGeneration)) {
            try {
                productResultListener.onResult(productId, success, success ? null : error);
            } catch (Exception ignore) { }
        }
    }

    /** Nguyên nhân lỗi từ response của server (message, kèm resultCode nếu có). */
    private static String describeError(TransformCrawlResponse data) {
        String message = data.getMessage();
        String text = StringUtils.isEmpty(message) ? "server không trả dữ liệu" : message;
        return data.getResultCode() != 0 ? text + " (resultCode " + data.getResultCode() + ")" : text;
    }

    private static String describeError(Exception e) {
        String message = e.getMessage();
        return StringUtils.isEmpty(message) ? e.getClass().getSimpleName() : message;
    }

    // Run Local Product: title/images theo product ID (từ file), dùng để gọi getProduct/v3 khi v2 lỗi
    private java.util.Map<String, com.phanduy.aliexscrap.model.LocalProductInfo> localProductInfos =
            java.util.Collections.emptyMap();

    public void setLocalProductInfos(java.util.Map<String, com.phanduy.aliexscrap.model.LocalProductInfo> infos) {
        this.localProductInfos = infos != null ? infos : java.util.Collections.emptyMap();
    }

    // Fetching search data: tên file kết quả (ghi thẳng vào thư mục SearchProducts), null = luồng cũ
    private String outputFileName;

    public void setOutputFileName(String outputFileName) {
        this.outputFileName = outputFileName;
    }

    // Ignore Cache (Run, Run Local Product, chrome extension): không đọc cache sản phẩm, luôn gọi server (vẫn lưu đè cache)
    private boolean ignoreCache;

    public void setIgnoreCache(boolean ignoreCache) {
        this.ignoreCache = ignoreCache;
    }

    /**
     * Sản phẩm trong cache, null = phải gọi server (kết quả được lưu đè vào cache).
     * Dùng cache của sản phẩm đã lấy được (kể cả khi server trả listProducts rỗng);
     * sản phẩm lỗi ở lần chạy trước (cache chỉ có dấu lỗi) thì gọi lại.
     * Ignore Cache: luôn gọi server.
     */
    private TransformCrawlResponse readProductCache(String productId, String keyCache) {
        if (ignoreCache) return null;
        TransformCrawlResponse res = CacheSvs.getInstance().getProductResFromCache(productId, keyCache);
        if (res != null && res.isErrorMarker()) return null;
        return res;
    }

    /**
     * Ghi dấu lỗi vào cache (lần chạy sau vẫn gọi lại sản phẩm này, xem readProductCache).
     * Ignore Cache: sản phẩm đã có cache thì giữ cache cũ (chỉ ghi đè khi gọi thành công).
     */
    private void saveErrorToCache(String productId, String keyCache) {
        if (ignoreCache && CacheSvs.getInstance().hasProductCache(productId, keyCache)) return;
        CacheSvs.getInstance().saveProductInfo(new TransformCrawlResponse(productId), keyCache);
    }

    /**
     * Ngày của cache sản phẩm (ddMMyyyy). Chạy tiếp sau khi hết quota (thường đã sang ngày mới): dùng lại cache
     * của ngày đã chạy để sản phẩm lấy được hôm trước không phải gọi lại server. null = hôm nay.
     */
    private String cacheDate;

    public void setCacheDate(String cacheDate) {
        this.cacheDate = cacheDate;
    }

    /** Trang đã chạy hết và đã đưa vào ghi file. */
    private volatile boolean pageCompleted;

    public boolean isPageCompleted() {
        return pageCompleted;
    }

    public void setLocalRunInfo(String region, String locale, String cacheName) {
        if (region != null && !region.isEmpty()) this.localRegion = region;
        if (locale != null && !locale.isEmpty()) this.localLocale = locale;
        this.localCacheName = cacheName;
    }

    /**
     * Thư mục cache sản phẩm.
     * Run Local Product: theo tên file + ngày + config + region/locale (không theo signature có timestamp),
     * để chạy lại cùng file trong ngày vẫn dùng lại cache; đổi region không dùng nhầm dữ liệu cũ.
     */
    private String getKeyCache(AliexStoreInfo aliexStoreInfo) {
        if (isLocalRun && !StringUtils.isEmpty(localCacheName)) {
            String date = !StringUtils.isEmpty(cacheDate) ? cacheDate
                    : new java.text.SimpleDateFormat("ddMMyyyy").format(new java.util.Date());
            return localCacheName + "_" + date + "_" + toolParams.hashCode() + "_" + localRegion + "_" + localLocale;
        }
        String key = aliexStoreInfo.getKeyCache(toolParams, cacheDate);
        return isLocalRun ? key + "_" + localRegion + "_" + localLocale : key;
    }

    // Keyword gửi kèm listStores lên Google Sheet: local dùng nguyên signature (tên file_timestamp)
    private String getStoreKeyword() {
        return isLocalRun ? signature : StringUtils.extractKeyword(signature);
    }

    // Thế hệ chạy lúc tạo thread (xem CrawlExecutor.runGeneration)
    final int runGeneration = CrawlExecutor.getRunGeneration();

    public ProcessCrawlRapidNoCrawlThread(
            BaseStoreOrderInfo baseStoreOrderInfo,
            HashMap<String, String> toolParams,
            String signature,
            String linkSheetId,
            String pageNumber,
            CrawlProcessListener crawlProcessListener,
            ArrayList<String> listProducts,
            boolean fromRemote
    ) {
        this(baseStoreOrderInfo, toolParams, signature, linkSheetId, pageNumber, crawlProcessListener, listProducts, fromRemote, false);
    }

//    StringBuffer sb;
    public ProcessCrawlRapidNoCrawlThread(
            BaseStoreOrderInfo baseStoreOrderInfo,
            HashMap<String, String> toolParams,
            String signature,
            String linkSheetId,
            String pageNumber,
            CrawlProcessListener crawlProcessListener,
            ArrayList<String> listProducts,
            boolean fromRemote,
            boolean isLocalRun
    ) {
        this.isLocalRun = isLocalRun;
        this.signature = signature;
        this.linkSheetId = linkSheetId;
        this.pageNumber = pageNumber;
        this.listProducts = listProducts;
        this.fromRemote = fromRemote;
        try {
            this.baseStoreOrderInfo = baseStoreOrderInfo;
            this.toolParams = toolParams;
            this.crawlProcessListener = crawlProcessListener;
            processStoreInfoSvs = new ProcessStoreInfoSvs();

            apiService = ApiClient.getClient().create(ApiService.class);
            apiServiceNoLog = ApiClient.getClientNoLog().create(ApiService.class);
        } catch (Exception ex) {
            try (java.io.FileWriter fw = new java.io.FileWriter("error.log", true)) {
                fw.write("Exception in ProcessCrawlRapidNoCrawlThread constructor: " + ex.toString() + "\n");
                for (StackTraceElement ste : ex.getStackTrace()) {
                    fw.write("    at " + ste.toString() + "\n");
                }
            } catch (Exception e) {}
            throw ex;
        }
    }

    public boolean isStop = false;

    /**
     * Đẩy trạng thái page lên UI. Thread thuộc lần chạy đã bị Stop thì không đẩy nữa,
     * tránh ghi đè trạng thái của lần chạy lại cùng page (UI tự đánh dấu Stop khi bấm Stop).
     */
    private void pushState(String signature, String pageNumber, String status) {
        if (runGeneration != CrawlExecutor.getRunGeneration()) {
            return;
        }
        crawlProcessListener.onPushState(signature, pageNumber, status);
    }

    int successCount = 0;
    int totalCount = 0;
    boolean isHasShip = false;

    public int getPercentProcess(int size, int j) {
        int percent = (int) ((((j + 1) * 1f) / size) * 100);
        if (percent == 100) {
            percent = 99;
        }
        return percent;
    }

    @Override
    public void run() {
        String checkSignature = CrawlExecutor.checkState(signature);
        if (isLocalRun && "Post.".equals(checkSignature)) {
            // Local run không áp dụng ban signature
            checkSignature = null;
        }
        if (!StringUtils.isEmpty(checkSignature)) {
            pushState(signature, pageNumber, checkSignature);
            return;
        }
        try {
            successCount = 0;
            totalCount = 0;
            isHasShip = false;
            CheckConfigsReq checkConfigsReq = new CheckConfigsReq();
            checkConfigsReq.configs = toolParams;
            ConfigInfo configInfo = ApiCall.getInstance().getConfig(checkConfigsReq);

            if (configInfo == null) {
                isStop = true;
//                DialogUtil.showInfoMessage(null, "Lỗi hệ thống! Vui lòng kiểm tra kết nối mạng hoặc báo người quản trị!");
                pushState(signature, pageNumber, "Disconnect");
                return;
            }

            Configs.updateConfig(configInfo);

            AliexStoreInfo aliexStoreInfo = TransformStoreInput.getInstance().transformRawData(baseStoreOrderInfo);
            aliexStoreInfo.setStoreSign(signature);
            aliexStoreInfo.outputFileName = outputFileName;
            String computerSerial = ComputerIdentifier.getDiskSerialNumber().replaceAll(" ", "-");

            if (!StringUtils.isEmpty(linkSheetId)) {
                UpdateCrawlSignatureReq updateCrawlSignatureReq = new UpdateCrawlSignatureReq(
                        linkSheetId,
                        signature
                );
                updateCrawlSignatureReq.notes = Configs.getConfigInfo(
                        toolParams,
                        computerSerial
                );
                updateCrawlSignatureReq.status = "Getting";

                try {
                    ApiCall.getInstance().updateCrawlSignature(updateCrawlSignatureReq);
                } catch (Exception ex) {
                    System.out.println("" + ex.getMessage());
                }
            }
            processData(aliexStoreInfo, computerSerial, listProducts);
        } catch (Exception ex) {
            try (java.io.FileWriter fw = new java.io.FileWriter("error.log", true)) {
                fw.write("[Thread] Exception: " + ex.toString() + "\n");
                for (StackTraceElement ste : ex.getStackTrace()) {
                    fw.write("    at " + ste.toString() + "\n");
                }
            } catch (Exception e) {}
            ex.printStackTrace();
        }
    }

    public void processData(AliexStoreInfo aliexStoreInfo, String computerSerial, ArrayList<String> listProducts) {
        try {
            aliexStoreInfo.setStoreSign(signature);
//            crawlProcessListener.onStartProcess(aliexStoreInfo.getStoreSign(), aliexStoreInfo.info);
            processStoreInfoSvs.processStoreInfo(aliexStoreInfo);
            pushState(signature, pageNumber, "...");
//            GetAliexProductsReq getAliexProductsReq = new GetAliexProductsReq(
//                    computerSerial,
//                    signature,
//                    pageNumber
//            );
//            List<String> getPageGGProducts = ApiCall.getInstance().getAliexProducts(getAliexProductsReq);
            boolean result = false;
            if (StringUtils.isEmpty(Configs.template)) {
                result = processOldFlow(listProducts, aliexStoreInfo);
            } else {
                result = processNewFormatFlow(listProducts, aliexStoreInfo);
            }
//            UpdateCrawlSignatureReq updateCrawlSignatureReq = new UpdateCrawlSignatureReq(
//                    linkSheetId,
//                    linkSheetName,
//                    signature
//            );
//            updateCrawlSignatureReq.completedPages = pageNumber;
//
//            try {
//                ApiCall.getInstance().updateCrawlSignature(updateCrawlSignatureReq);
//            } catch (Exception ex) {
//                System.out.println("" + ex.getMessage());
//            }
            if (result) {
                pageCompleted = true;
                pushState(signature, pageNumber, "Done");
                Utils.removeSignatureCache(signature, pageNumber);
            }
//            crawlProcessListener.onFinishPage(aliexStoreInfo.getStoreSign());
        } catch (Exception ex) {
            try (java.io.FileWriter fw = new java.io.FileWriter("error.log", true)) {
                fw.write("[Thread] processStore Exception: " + ex.toString() + "\n");
                for (StackTraceElement ste : ex.getStackTrace()) {
                    fw.write("    at " + ste.toString() + "\n");
                }
            } catch (Exception e) {}
            ex.printStackTrace();
        }
    }

    /**
     * Tạo request lấy chi tiết sản phẩm.
     * Run Local Product: server chỉ trả storeInfo khi storeSign có dạng "<keyword>_US_EN" hoặc "<keyword>_SA_EN"
     * (xem extractRegionAndLanguage phía server), nên thêm hậu tố vào storeSign gửi lên API.
     * Signature dùng cho UI, thư mục và file xuất ra vẫn giữ nguyên.
     */
    private TransformRapidDataReq buildProductRequest(String productId, AliexStoreInfo aliexStoreInfo) {
        TransformRapidDataReq req = new TransformRapidDataReq(
                productId,
                "USD",
                isLocalRun ? localRegion : aliexStoreInfo.region,
                isLocalRun ? localLocale : Configs.regionMap.get(aliexStoreInfo.region),
                "newpltool",
                aliexStoreInfo,
                toolParams
        );
        req.runLocal = isLocalRun;
        if (isLocalRun && req.toolAndStoreInfo != null) {
            String sign = req.toolAndStoreInfo.storeSign;
            if (sign != null && !sign.endsWith("_US_EN") && !sign.endsWith("_SA_EN")) {
                // Server chỉ chấp nhận hậu tố _US_EN / _SA_EN; region khác dùng _US_EN để vẫn lấy được storeInfo
                String suffix = "SA".equalsIgnoreCase(localRegion) ? "_SA_EN" : "_US_EN";
                req.toolAndStoreInfo.storeSign = sign + suffix;
            }
        }
        return req;
    }

    public TransformCrawlResponse getProductDetail(String productId, AliexStoreInfo aliexStoreInfo) throws Exception {
        TransformRapidDataReq transformRapidDataReq = buildProductRequest(productId, aliexStoreInfo);
        return fetchProduct(transformRapidDataReq, !StringUtils.isEmpty(Configs.template));
    }

    /**
     * Lấy chi tiết sản phẩm.
     * Run Local Product, sản phẩm có đủ id + title + images trong file: gọi getProduct/v3 (server ghép từ
     * item_sku, item_desc, shipping_detail_2, title/images lấy từ file).
     * Còn lại (chỉ có id, hoặc không phải Run Local Product): gọi v2 như cũ.
     */
    private TransformCrawlResponse fetchProduct(TransformRapidDataReq req, boolean newTemplate) throws Exception {
        com.phanduy.aliexscrap.model.LocalProductInfo info = localProductInfos.get(req.id);
        boolean hasTitle = info != null && info.canUseV3();
        // Có trong chương trình affiliate: server tự lấy title + ảnh, nên gọi v3 được cả khi chỉ có id
        if (hasTitle || affiliateFound.contains(req.id)) {
            TransformRapidDataV3Req v3Req = hasTitle
                    ? new TransformRapidDataV3Req(req, info.title, info.images)
                    : new TransformRapidDataV3Req(req, null, null);
            return newTemplate
                    ? ApiCall.getInstance().getNewTemplateProductV3(v3Req)
                    : ApiCall.getInstance().getOldTemplateProductV3(v3Req);
        }
        return newTemplate
                ? ApiCall.getInstance().getNewTemplateProduct(req)
                : ApiCall.getInstance().getOldTemplateProduct(req);
    }

    /** Id có trong chương trình affiliate (theo pltool/affiliate/prefetch) của trang đang chạy. */
    private java.util.Set<String> affiliateFound = java.util.Collections.emptySet();

    /**
     * Tra trước title + ảnh Affiliate cho các sản phẩm sẽ phải gọi server (chưa có cache), tối đa 100 id
     * mỗi lần; server gom 20 id mỗi lần gọi AliExpress và giữ kết quả, nên các lần gọi getProduct/v3 sau
     * không phải chờ Affiliate. Lỗi thì bỏ qua (chạy như cũ).
     */
    private void prefetchAffiliate(List<String> items, AliexStoreInfo aliexStoreInfo, String keyCache) {
        affiliateFound = java.util.Collections.emptySet();
        if (items == null || items.isEmpty()) return;
        List<String> ids = new ArrayList<>();
        for (String id : items) {
            if (StringUtils.isEmpty(id) || ids.contains(id)) continue;
            if (!ignoreCache && CacheSvs.getInstance().hasProductCache(id, keyCache)) continue;
            ids.add(id);
        }
        if (ids.isEmpty()) return;
        TransformRapidDataReq sample = buildProductRequest(ids.get(0), aliexStoreInfo);
        java.util.Set<String> found = new java.util.HashSet<>();
        for (int i = 0; i < ids.size(); i += 100) {
            if (isStop || CrawlExecutor.isStopRequested(runGeneration)) break;
            AffiliatePrefetchReq req = new AffiliatePrefetchReq();
            req.diskSerialNumber = sample.toolAndStoreInfo.diskSerialNumber;
            req.storeSign = sample.toolAndStoreInfo.storeSign;
            req.ids = new ArrayList<>(ids.subList(i, Math.min(i + 100, ids.size())));
            found.addAll(ApiCall.getInstance().affiliatePrefetch(req));
        }
        affiliateFound = found;
    }

    public boolean processNewFormatFlow(List<String> items, AliexStoreInfo aliexStoreInfo) throws Exception {
        if (isStop || CrawlExecutor.isStopRequested(runGeneration)) {
            pushState(
                    signature,
                    pageNumber,
                    "Stop"
            );
            return false;
        }

        int size = items.size();
        totalCount += size;
        int crawlCount = 0;
        int page = Integer.parseInt(pageNumber);
        ArrayList<TransformCrawlResponse> listResults = new ArrayList<>();
        
        String keyCache = getKeyCache(aliexStoreInfo);
        prefetchAffiliate(items, aliexStoreInfo, keyCache);

        HashMap<String, RapidStoreSeller> hashMapStore = new HashMap<>();

        for (int j = 0; j < size; j++) {
            boolean socketLost = !isLocalRun && !SocketManager.getInstance().isConnected();
            if (isStop || CrawlExecutor.isStopRequested(runGeneration) || socketLost) {
                String updateStatus = socketLost ? "Disconnect" : "Stop";
                pushState(
                        signature,
                        pageNumber,
                        updateStatus
                );
                return false;
            }

            String productId = items.get(j);
            boolean productOk = false;
            String productError = null;
            TransformCrawlResponse res = readProductCache(productId, keyCache);
            if (res == null) {
                crawlCount++;
                TransformRapidDataReq transformRapidDataReq = buildProductRequest(productId, aliexStoreInfo);
                try {
                    TransformCrawlResponse data = fetchProduct(transformRapidDataReq, true);
                    if (data.isSuccess()) {
                        crawlProcessListener.updateRemainRequest(data.getRemainRequest());
                        isHasShip = true;
                        CacheSvs.getInstance().saveProductInfo(data, keyCache);
                        data.updateImageDownloads();
                        listResults.add(data);
                        productOk = true;
                        if (data.storeInfo != null && !StringUtils.isEmpty(data.storeInfo.sellerId)) {
                            if (!hashMapStore.containsKey(data.storeInfo.sellerId)) {
                                hashMapStore.put(data.storeInfo.sellerId, data.storeInfo);
                            }
                        }
                        successCount++;
                    } else {
                        if (data.getResultCode() == PRODUCT_LIMIT_IN_DAY) {
                            isStop = true;
                            UpdateCrawlSignatureReq updateCrawlSignatureReq = new UpdateCrawlSignatureReq(
                                    linkSheetId,
                                    signature
                            );
                            updateCrawlSignatureReq.error = data.getMessage();

                            try {
                                ApiCall.getInstance().updateCrawlSignature(updateCrawlSignatureReq);
                            } catch (Exception ex) {
                                System.out.println("" + ex.getMessage());
                            }
                            // báo trước onStop (onStop dừng executor, sau đó kết quả bị bỏ qua)
                            reportProductResult(productId, false, "hết quota request trong ngày: " + describeError(data));
                            crawlProcessListener.onStop(data.getMessage());
                            return false;
                        } else {
                            saveErrorToCache(productId, keyCache);
                            productError = describeError(data);
                            processStoreInfoSvs.processErrorProducts(productId, aliexStoreInfo.getStoreSign(), page, data.getMessage());
                        }
                    }
                } catch (Exception e) {
                    saveErrorToCache(productId, keyCache);
                    if (!isLocalRun && Configs.isStopByNoShipping && page == 1 && j == 9 && !isHasShip) {
                        UpdateCrawlSignatureReq updateCrawlSignatureReq = new UpdateCrawlSignatureReq(
                                linkSheetId,
                                signature
                        );
                        updateCrawlSignatureReq.error = "Store có nhiều sản phẩm không có ship. Tool sẽ dừng crawl store này để tiết kiệm request!";
                        try {
                            ApiCall.getInstance().updateCrawlSignature(updateCrawlSignatureReq);
                        } catch (Exception ex) {
                            System.out.println("" + ex.getMessage());
                        }
                        CrawlExecutor.addSignatureToBanned(signature);
                        pushState(signature, pageNumber, "Post.");
                        return false;
                    }
                    productError = describeError(e);
                    processStoreInfoSvs.processErrorProducts(productId, aliexStoreInfo.getStoreSign(), page, e.getMessage());
                }
            } else {
                if (!res.isErrorMarker()) { // phản hồi thành công đã lưu (giống lần gọi server đầu tiên)
                    successCount++;
                    isHasShip = true;
                    res.updateImageDownloads();
                    listResults.add(res);
                    productOk = true;

                    if (res.storeInfo != null && !StringUtils.isEmpty(res.storeInfo.sellerId)) {
                        if (!hashMapStore.containsKey(res.storeInfo.sellerId)) {
                            hashMapStore.put(res.storeInfo.sellerId, res.storeInfo);
                        }
                    }
                }
            }
            if (!productOk && productError == null) {
                productError = "không lấy được dữ liệu sản phẩm";
            }
            reportProductResult(productId, productOk, productError);
            if (!isStop) {
                pushState(
                        signature,
                        pageNumber,
                        processStoreInfoSvs.getPercentProcess(size, j) + "%"
                );
            }
        }

        AliexPageInfo aliexPageInfo = new AliexPageInfo();
        aliexPageInfo.setPageIndex(page);
        aliexPageInfo.setTotalProduct(size);
        aliexPageInfo.setStoreSign(aliexStoreInfo.getStoreSign());

//        processStoreInfoSvs.processPageInfoNew(aliexStoreInfo, aliexPageInfo, page, listResults, baseStoreOrderInfo.getCategory());

        ExportFileExecutor.executeThread(new ExportFileNewFlowThread(
                processStoreInfoSvs,
                aliexPageInfo,
                listResults,
                page,
                aliexStoreInfo,
                isLocalRun
        ));

        UpdateCrawlSignatureReq updateCrawlSignatureReq = new UpdateCrawlSignatureReq(
                linkSheetId,
                signature
        );
        updateCrawlSignatureReq.completedPages = pageNumber;

        if (!hashMapStore.isEmpty()) {
            updateCrawlSignatureReq.listStores = new ArrayList<>();
            String keyword = getStoreKeyword();
            for (RapidStoreSeller store : hashMapStore.values()) {
                updateCrawlSignatureReq.listStores.add(
                        new StoreInfoDataReq(
                                "https:" + store.storeUrl,
                                store.storeTitle,
                                keyword,
                                "" + store.storeAge,
                                store.storeRating != null ? "" + store.storeRating.sellerScore : "",
                                "" + store.storeFollowers,
                                store.storeRating != null ? "" + store.storeRating.sellerTotalNum : ""
                        ).withSellerId(store.sellerId, store.storeId)
                );
            }
        }

        try {
            ApiCall.getInstance().updateCrawlSignature(updateCrawlSignatureReq);
        } catch (Exception ex) {
            System.out.println("" + ex.getMessage());
        }

        pushState(
                signature,
                pageNumber,
                processStoreInfoSvs.getStatusWithFixedPercent(aliexStoreInfo.getStoreSign(), page, aliexStoreInfo.totalPage, 100, size)
        );
        successCount += processStoreInfoSvs.getSuccessCount(aliexStoreInfo.getStoreSign(), page);
//        processStoreInfoSvs.clearMapData();
        return true;
    }

    public boolean processOldFlow(List<String> getPageGGProducts, AliexStoreInfo aliexStoreInfo) throws Exception {
        if (isStop || CrawlExecutor.isStopRequested(runGeneration)) {
            pushState(
                    signature,
                    pageNumber,
                    "Stop"
            );
            return false;
        }

        if (getPageGGProducts == null) {
            pushState(
                    signature,
                    pageNumber,
                    "Stop"
            );
            return false;
        }

        int size = getPageGGProducts.size();
        totalCount += size;
        int crawlCount = 0;
        int page = Integer.parseInt(pageNumber);

        Gson gson = new Gson();

        String keyCache = getKeyCache(aliexStoreInfo);
        prefetchAffiliate(getPageGGProducts, aliexStoreInfo, keyCache);

        HashMap<String, RapidStoreSeller> hashMapStore = new HashMap<>();

        for (int j = 0; j < size; j++) {
            if (isStop || CrawlExecutor.isStopRequested(runGeneration)) {
                pushState(
                        signature,
                        pageNumber,
                        "Stop"
                );
                return false;
            }
            String productId = getPageGGProducts.get(j);
            boolean productOk = false;
            String productError = null;
            TransformCrawlResponse res = readProductCache(productId, keyCache);
            if (res == null) {
                crawlCount++;
                TransformRapidDataReq transformRapidDataReq = buildProductRequest(productId, aliexStoreInfo);

                try {
                    TransformCrawlResponse data = fetchProduct(transformRapidDataReq, false);
                    if (data.isSuccess()) {
                        productOk = true;
                        crawlProcessListener.updateRemainRequest(data.getRemainRequest());
                        isHasShip = true;
                        CacheSvs.getInstance().saveProductInfo(data, keyCache);
                        processStoreInfoSvs.processRapidProduct(
                                productId,
                                data,
                                aliexStoreInfo,
                                page,
                                aliexStoreInfo.getStoreSign(),
                                isLocalRun
                        );
                        if (data.storeInfo != null && !StringUtils.isEmpty(data.storeInfo.sellerId)) {
                            if (!hashMapStore.containsKey(data.storeInfo.sellerId)) {
                                hashMapStore.put(data.storeInfo.sellerId, data.storeInfo);
                            }
                        }
                    } else {
                        if (data.getResultCode() == PRODUCT_LIMIT_IN_DAY) {
                            isStop = true;
                            // báo trước onStop (onStop dừng executor, sau đó kết quả bị bỏ qua)
                            reportProductResult(productId, false, "hết quota request trong ngày: " + describeError(data));
                            crawlProcessListener.onStop(data.getMessage());
                            UpdateCrawlSignatureReq updateCrawlSignatureReq = new UpdateCrawlSignatureReq(
                                    linkSheetId,
                                    signature
                            );
                            updateCrawlSignatureReq.error = data.getMessage();
                            try {
                                ApiCall.getInstance().updateCrawlSignature(updateCrawlSignatureReq);
                            } catch (Exception ex) {
                                System.out.println("" + ex.getMessage());
                            }
                            return false;
                        } else {
                            saveErrorToCache(productId, keyCache);
                            productError = describeError(data);
                            processStoreInfoSvs.processErrorProducts(productId, aliexStoreInfo.getStoreSign(), page, data.getMessage());
                        }
                    }

                } catch (Exception e) {
                    saveErrorToCache(productId, keyCache);
                    if (!isLocalRun && Configs.isStopByNoShipping && page == 1 && j == 9 && !isHasShip) {
                        UpdateCrawlSignatureReq updateCrawlSignatureReq = new UpdateCrawlSignatureReq(
                                linkSheetId,
                                signature
                        );
                        updateCrawlSignatureReq.error = "Store có nhiều sản phẩm không có ship. Tool sẽ dừng crawl store này để tiết kiệm request!";
                        try {
                            ApiCall.getInstance().updateCrawlSignature(updateCrawlSignatureReq);
                        } catch (Exception ex) {
                            System.out.println("" + ex.getMessage());
                        }
                        CrawlExecutor.addSignatureToBanned(signature);
                        pushState(
                                signature,
                                pageNumber,
                                "Post."
                        );
                        return  false;
                    }
                    productError = describeError(e);
                    processStoreInfoSvs.processErrorProducts(productId, aliexStoreInfo.getStoreSign(), page, e.getMessage());
                }
            } else {
                if (!res.isErrorMarker()) { // phản hồi thành công đã lưu (giống lần gọi server đầu tiên)
                    productOk = true;
                    processStoreInfoSvs.processRapidProduct(
                            productId,
                            res,
                            aliexStoreInfo,
                            page,
                            aliexStoreInfo.getStoreSign(),
                            isLocalRun
                    );

                    if (res.storeInfo != null && !StringUtils.isEmpty(res.storeInfo.sellerId)) {
                        if (!hashMapStore.containsKey(res.storeInfo.sellerId)) {
                            hashMapStore.put(res.storeInfo.sellerId, res.storeInfo);
                        }
                    }
                }
            }

            if (!productOk && productError == null) {
                productError = "không lấy được dữ liệu sản phẩm";
            }
            reportProductResult(productId, productOk, productError);
            if (!isStop) {
                pushState(
                        signature,
                        pageNumber,
                        processStoreInfoSvs.getPercentProcess(size, j) + "%"
                );
            }
        }

        AliexPageInfo aliexPageInfo = new AliexPageInfo();
        aliexPageInfo.setPageIndex(page);
        aliexPageInfo.setTotalProduct(size);
        aliexPageInfo.setStoreSign(aliexStoreInfo.getStoreSign());

//        processStoreInfoSvs.processPageInfo(aliexPageInfo);
        ExportFileExecutor.executeThread(new ExportFileOldFlowThread(aliexPageInfo, processStoreInfoSvs));

        pushState(
                signature,
                pageNumber,
                "Done"
        );

        UpdateCrawlSignatureReq updateCrawlSignatureReq = new UpdateCrawlSignatureReq(
                linkSheetId,
                signature
        );
        updateCrawlSignatureReq.completedPages = pageNumber;

        if (!hashMapStore.isEmpty()) {
            updateCrawlSignatureReq.listStores = new ArrayList<>();
            String keyword = getStoreKeyword();
            for (RapidStoreSeller store : hashMapStore.values()) {
                updateCrawlSignatureReq.listStores.add(
                        new StoreInfoDataReq(
                                "https:" + store.storeUrl,
                                store.storeTitle,
                                keyword,
                                "" + store.storeAge,
                                store.storeRating != null ? "" + store.storeRating.sellerScore : "",
                                "" + store.storeFollowers,
                                store.storeRating != null ? "" + store.storeRating.sellerTotalNum : ""
                        ).withSellerId(store.sellerId, store.storeId)
                );
            }
        }

        try {
            ApiCall.getInstance().updateCrawlSignature(updateCrawlSignatureReq);
        } catch (Exception ex) {
            System.out.println("" + ex.getMessage());
        }

        successCount += processStoreInfoSvs.getSuccessCount(aliexStoreInfo.getStoreSign(), page);
//        processStoreInfoSvs.clearMapData();
        return true;
    }
}
