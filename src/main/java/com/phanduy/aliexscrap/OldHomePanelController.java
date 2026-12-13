package com.phanduy.aliexscrap;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.phanduy.aliexscrap.config.Configs;
import com.phanduy.aliexscrap.controller.DownloadManager;
import com.phanduy.aliexscrap.controller.FetchResumeStore;
import com.phanduy.aliexscrap.controller.SocketManager;
import com.phanduy.aliexscrap.controller.RemainRequestHub;
import com.phanduy.aliexscrap.interfaces.LocalFileRunner;
import com.phanduy.aliexscrap.controller.NetworkMonitor;
import com.phanduy.aliexscrap.controller.inputprocess.InputDataConfig;
import com.phanduy.aliexscrap.controller.inputprocess.SnakeReadOrderInfoSvs;
import com.phanduy.aliexscrap.controller.thread.CrawlExecutor;
import com.phanduy.aliexscrap.controller.thread.ExportFileExecutor;
import com.phanduy.aliexscrap.controller.thread.ProcessCrawlRapidNoCrawlThread;
import com.phanduy.aliexscrap.interfaces.CrawlProcessListener;
import com.phanduy.aliexscrap.interfaces.DownloadListener;
import com.phanduy.aliexscrap.model.ProductPage;
import com.phanduy.aliexscrap.model.aliex.store.inputdata.BaseStoreOrderInfo;
import com.phanduy.aliexscrap.model.request.CheckInfoReq;
import com.phanduy.aliexscrap.model.request.UpdateCrawlSignatureReq;
import com.phanduy.aliexscrap.model.response.CheckInfoResponse;
import com.phanduy.aliexscrap.model.response.ResponseObj;
import com.phanduy.aliexscrap.api.ApiCall;
import com.phanduy.aliexscrap.utils.*;
import com.phanduy.aliexscrap.utils.ComputerIdentifier;
import com.phanduy.aliexscrap.utils.ExcelUtils;
import com.phanduy.aliexscrap.utils.DataUtils;
import com.phanduy.aliexscrap.utils.StringUtils;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Separator;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.control.Tooltip;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import org.jetbrains.annotations.NotNull;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import java.net.URI;

import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.DosFileAttributeView;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.prefs.Preferences;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javafx.scene.control.TableCell;
import javafx.util.Callback;
import javafx.scene.layout.Region;
import javafx.scene.layout.HBox;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.geometry.Pos;
import org.jetbrains.annotations.Nullable;

import static com.phanduy.aliexscrap.api.ApiClient.SOCKET_URL;

import java.net.URL;
import java.io.InputStream;
import java.io.BufferedInputStream;
import java.io.FileOutputStream;
import java.util.stream.Stream;

public class OldHomePanelController {
    // Static reference để lưu trữ instance hiện tại
    private static OldHomePanelController instance;
    
    @FXML private TextField amzProductTemplate1Field;
    @FXML private TextField outputField;
    @FXML private TextField configFileField;
    @FXML private TextField diskField;
    @FXML private TextField productIdsField;

    @FXML private Button browseOutput;
    @FXML private Button browseConfigFile;
    @FXML private Button browseTemplate1;
    @FXML private Button startButton;
    @FXML private Button clearButton;
    @FXML private Button browseproductIdsFile;
    @FXML private Button fetchButton;
    @FXML private Button syncCache;

    @FXML private Label remainRequest;
    @FXML private Label remainRequestLabel;
    @FXML private Label downloadImageLabel;
    @FXML private Label statusLabel;
    // Run Local Product: tiến độ thành công / tổng số sản phẩm trong file
    @FXML private HBox localProgressBox;
    @FXML private Label localProgressLabel;
    @FXML private ImageView socketStatusIcon;

    @FXML private TableView<CrawlTaskStatus> crawlTable;
    @FXML private TableColumn<CrawlTaskStatus, String> signatureCol;
    @FXML private TableColumn<CrawlTaskStatus, Number> pageCol;
    @FXML private TableColumn<CrawlTaskStatus, String> progressCol;

    @FXML private Region leftSpacer;
    @FXML private Region rightSpacer;

    public static final String START_LABEL = "Start";
    public static final String STOP_LABEL = "Stop";

    private ObservableList<CrawlTaskStatus> crawlTaskList = FXCollections.observableArrayList();
    private Map<String, CrawlTaskStatus> crawlTaskMap = new ConcurrentHashMap<>();

    public static class CrawlTaskStatus {
        private final SimpleStringProperty signature;
        private final SimpleIntegerProperty pageNumber;
        private final SimpleStringProperty progress;

        public CrawlTaskStatus(String signature, int pageNumber, String progress) {
            this.signature = new SimpleStringProperty(signature);
            this.pageNumber = new SimpleIntegerProperty(pageNumber);
            this.progress = new SimpleStringProperty(progress);
        }
        public String getSignature() { return signature.get(); }
        public void setSignature(String value) { signature.set(value); }
        public SimpleStringProperty signatureProperty() { return signature; }
        public int getPageNumber() { return pageNumber.get(); }
        public void setPageNumber(int value) { pageNumber.set(value); }
        public SimpleIntegerProperty pageNumberProperty() { return pageNumber; }
        public String getProgress() { return progress.get(); }
        public void setProgress(String value) { progress.set(value); }
        public SimpleStringProperty progressProperty() { return progress; }
    }

    // Preferences API để cache setting
    private Preferences prefs;

    private SocketManager socketManager;
    private boolean isRunning = false;
    // Trạng thái Run Local Product (chạy khi chưa bấm Start)
    private boolean isLocalRunning = false;
    // "Fetching search data" của màn hình Search Products đang mượn luồng Run Local Product
    private volatile boolean isExternalRunning = false;
    // Đếm kết quả Run Local Product (cập nhật trên FX thread); localProgressRunId để bỏ qua kết quả của lần chạy cũ
    private int localProgressRunId = 0;
    private int localTotalProducts = 0;
    // Id đã lấy thành công / lỗi của lần Run Local Product (chạy tiếp sau khi hết quota không đếm lại)
    private final java.util.Set<String> localSuccessIds = new java.util.HashSet<>();
    private final java.util.Set<String> localFailIds = new java.util.HashSet<>();

    // ---- Hết quota request trong ngày: chờ có quota rồi tự chạy tiếp (Run, Run Local Product, chrome extension)
    /** Kiểm tra quota (checkInfo, không tốn request) mỗi 10 phút khi đang hết quota, giống Tự chạy tiếp của Search. */
    private static final long QUOTA_CHECK_MINUTES = 10;
    private static final String WAIT_QUOTA_LABEL = "Chờ quota";
    /** Server báo hết quota request trong ngày (getProduct / checkInfo trả PRODUCT_LIMIT_IN_DAY). */
    private volatile boolean quotaLimited = false;
    private final java.util.concurrent.atomic.AtomicBoolean quotaProbing = new java.util.concurrent.atomic.AtomicBoolean();
    private java.util.concurrent.ScheduledExecutorService quotaTimer;
    /** Trang (signature_page) đã chạy hết và đã đưa vào ghi file: chạy tiếp thì bỏ qua. */
    private final java.util.Set<String> completedPages = ConcurrentHashMap.newKeySet();
    /** Run Local Product đang chạy (để lưu lại các trang chưa xong khi hết quota). */
    private FetchResumeStore.LocalRun activeLocalRun;
    /** Chrome extension đang chờ quota (null = không chờ): trang mới extension gửi về chỉ lưu vào cache. */
    private volatile FetchResumeStore.Extension extensionWaiting;
    /** Lỗi cấu hình khi tự chạy tiếp lần trước: chỉ báo một lần. */
    private String lastAutoResumeError;
    // Đã check license thành công (updateAppInfo) — điều kiện để bật Run Local Product
    private boolean isAppInfoReady = false;
    private int localRunId = 0;
    private int localPendingTasks = 0;
    private boolean isFirstConnection = true; // Flag để phân biệt kết nối lần đầu và reconnect
    private SocketManager.SocketCallback socketCallback; // Lưu reference để có thể unregister
    private boolean isNetworkAvailable = true; // Trạng thái mạng
    
    // Socket status icons - có 3 trạng thái
    private static final String ICON_CONNECTED_PATH = "/com/phanduy/aliexscrap/icons/socket_connected.png";
    private static final String ICON_CONNECTING_PATH = "/com/phanduy/aliexscrap/icons/socket_connecting.png";
    private static final String ICON_ERROR_PATH = "/com/phanduy/aliexscrap/icons/socket_error.png";

//    ProcessCrawlRapidNoCrawlThread processCrawlThread;

    @FXML
    public void initialize() throws URISyntaxException {
        // Gán instance hiện tại
        instance = this;
        // Remain request dùng chung với màn hình Search Products
        mountSearchPanel();
        RemainRequestHub.getInstance().addListener(value -> Platform.runLater(() -> {
            remainRequest.setText("" + value);
            remainRequest.setVisible(true);
            remainRequestLabel.setVisible(true);
            refreshControlBlocks(); // hết quota: khoá cả Bảng điều khiển; có quota lại: mở
            if (value > 0) tryResumeWaiting(); // có quota trở lại: lượt đang chờ quota thì chạy tiếp
        }));
        
        prefs = Preferences.userNodeForPackage(OldHomePanelController.class);
        String version = VersionUtils.getAppVersionFromResource();
        prefs.put("Version", version);
        diskField.setText(ComputerIdentifier.getDiskSerialNumber());

        loadSettings();
        DownloadManager.getInstance().setListener(downloadListener);
        
        // Khởi tạo SocketManager
        initSocketManager();
        
        // Hiển thị trạng thái connecting ngay từ đầu
        updateSocketStatusIcon();
        
        // Bắt đầu auto reconnect ngay khi khởi tạo app
        socketManager.startAutoReconnect();
        
        // Thử kết nối ngay lập tức
        try {
            socketManager.connect();
        } catch (Exception e) {
            System.err.println("Initial connection failed, will retry: " + e.getMessage());
        }
        
        startButton.setDisable(true);
        fetchButton.setDisable(true);
        syncCache.setDisable(true);
        clearButton.setDisable(true);
        // Lượt lấy sản phẩm dừng vì hết quota (kể cả trước khi tắt app): chờ có quota để tự chạy tiếp
        restoreWaitingRuns();
        quotaTimer = java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "fetch-quota-check");
            t.setDaemon(true);
            return t;
        });
        quotaTimer.scheduleWithFixedDelay(() -> Platform.runLater(this::onQuotaTick),
                QUOTA_CHECK_MINUTES, QUOTA_CHECK_MINUTES, java.util.concurrent.TimeUnit.MINUTES);
        // Gọi check info lần đầu
        checkInfoAndSetup();

        // --- WebSocket STOMP logic ---

        // TableView binding
        signatureCol.setCellValueFactory(cellData -> cellData.getValue().signatureProperty());
        pageCol.setCellValueFactory(cellData -> cellData.getValue().pageNumberProperty());
        progressCol.setCellValueFactory(cellData -> cellData.getValue().progressProperty());
        crawlTable.setItems(crawlTaskList);

        // Căn giữa nội dung các cell cho 3 cột
        Callback<TableColumn<CrawlTaskStatus, String>, TableCell<CrawlTaskStatus, String>> centerStringCellFactory = col -> new TableCell<CrawlTaskStatus, String>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? "" : item);
                setStyle("-fx-alignment: CENTER;");
            }
        };
        Callback<TableColumn<CrawlTaskStatus, Number>, TableCell<CrawlTaskStatus, Number>> centerNumberCellFactory = col -> new TableCell<CrawlTaskStatus, Number>() {
            @Override
            protected void updateItem(Number item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? "" : item.toString());
                setStyle("-fx-alignment: CENTER;");
            }
        };
        signatureCol.setCellFactory(centerStringCellFactory);
        pageCol.setCellFactory(centerNumberCellFactory);
        progressCol.setCellFactory(centerStringCellFactory);

        // Đảm bảo layout statusLabel đúng khi khởi tạo
        updateStatusLabelLayout();
        // Theo dõi thay đổi visibility của startButton
        startButton.visibleProperty().addListener((obs, oldVal, newVal) -> updateStatusLabelLayout());

        // Listener để disable clearButton khi table rỗng
        crawlTaskList.addListener((javafx.collections.ListChangeListener<CrawlTaskStatus>) change -> {
            if (crawlTaskList.isEmpty()) {
                clearButton.setDisable(true);
            }
        });
    }

    private void initSocketManager() {
        socketManager = SocketManager.getInstance(SOCKET_URL);
        
        // Khởi tạo NetworkMonitor để lắng nghe sự kiện mất mạng
        NetworkMonitor networkMonitor = NetworkMonitor.getInstance();
        System.out.println("Starting network monitoring...");
        networkMonitor.startMonitoring(new NetworkMonitor.NetworkCallback() {
            @Override
            public void onNetworkLost() {
                System.out.println("NetworkMonitor callback: Network lost");
                onNetworkLostProcess();
            }
            
            @Override
            public void onNetworkRestored() {
                System.out.println("NetworkMonitor callback: Network restored");
                onNetworkRestoredProcess();
            }
        });
        
        socketCallback = new SocketManager.SocketCallback() {
            @Override
            public void onConnectionEstablished() {
                System.out.println("WebSocket connected successfully");
                setupWebSocketHandlers();
                
                Platform.runLater(() -> {
                    startButton.setDisable(false);
                    updateSocketStatus();
                    refreshFetchButtonState();
                    
                    // Nếu đang chạy tool và không phải kết nối lần đầu, clear tasks và reload cache
                    if (!isFirstConnection) {
                        clearTasksAndReloadCache();
                    }
                    
                    // Đánh dấu đã kết nối lần đầu
                    isFirstConnection = false;
                });
                
                // Gọi lại check info mỗi khi reconnect thành công
                System.out.println("Reconnect successful, checking info again...");
                checkInfoAndSetup();
            }
            
            @Override
            public void onConnectionLost() {
                System.out.println("WebSocket connection lost, attempting to reconnect...");
                Platform.runLater(() -> {
                    if (isRunning) {
                        updateSocketStatus();
                    }
                    refreshFetchButtonState();
                });
            }
            
            @Override
            public void onReconnectAttempt(int attemptNumber) {
                System.out.println("Reconnect attempt #" + attemptNumber);
                Platform.runLater(() -> {
                    if (isRunning) {
                        updateSocketStatus();
                    }
                });
            }
            
            @Override
            public void onReconnectFailed(String reason) {
                System.out.println("Reconnect failed: " + reason);
                Platform.runLater(() -> {
                    updateSocketStatus();
                    refreshFetchButtonState();
                });
            }
            
            @Override
            public void onMessage(String message) {
                // Xử lý message từ WebSocket
                handleWebSocketMessage(message);
            }
            
            @Override
            public void onError(Exception ex) {
                System.err.println("WebSocket error: " + ex.getMessage());
                Platform.runLater(() -> {
                    updateSocketStatus();
                    refreshFetchButtonState();
                });
            }
        };
        socketManager.registerCallback(socketCallback);
    }
    
    /**
     * Cleanup khi controller bị destroy
     */
    public void cleanup() {
        if (socketManager != null && socketCallback != null) {
            socketManager.unregisterCallback(socketCallback);
            socketManager.shutdown();
        }
    }
    
    /**
     * Cập nhật trạng thái mạng
     */
    private void updateNetworkStatus(boolean available) {
        System.out.println("updateNetworkStatus called: " + available);
        isNetworkAvailable = available;
        System.out.println("isNetworkAvailable set to: " + isNetworkAvailable);
        Platform.runLater(() -> {
            System.out.println("Platform.runLater in updateNetworkStatus executed");
            updateSocketStatusIcon();
        });
    }
    
    /**
     * Xử lý khi mất mạng
     */
    private void onNetworkLostProcess() {
        System.out.println("=== Network lost - updating UI ===");
        System.out.println("Current isNetworkAvailable: " + isNetworkAvailable);
        System.out.println("Thread: " + Thread.currentThread().getName());
        updateNetworkStatus(false);
        System.out.println("After update isNetworkAvailable: " + isNetworkAvailable);
        System.out.println("UI update completed");
    }
    
    /**
     * Xử lý khi mạng khôi phục
     */
    private void onNetworkRestoredProcess() {
        System.out.println("=== Network restored - updating UI ===");
        System.out.println("Current isNetworkAvailable: " + isNetworkAvailable);
        updateNetworkStatus(true);
        System.out.println("After update isNetworkAvailable: " + isNetworkAvailable);
    }
    
    /**
     * Check info và setup ứng dụng
     */
    private void checkInfoAndSetup() {
        ThreadManager.getInstance().submitTask(() -> {
            try {
                String version = VersionUtils.getAppVersionFromResource();
                CheckInfoResponse checkInfoResponse = ApiCall.getInstance().checkInfo(
                        new CheckInfoReq(
                                version,
                                ComputerIdentifier.getDiskSerialNumber(),
                                "newpltool"
                        )
                );
                
                if (checkInfoResponse == null) {
                    Platform.runLater(() -> {
                        updateSocketStatus();
                    });
                } else {
                    Platform.runLater(() -> {
                        int code = checkInfoResponse.getResultCode();
                        if (code != 1) {
                            switch (code) {
                                case CheckInfoResponse.SERIAL_INVALID:
                                    statusLabel.setVisible(true);
                                    statusLabel.setText("Máy tính cài đặt không hợp lệ. Liên hệ 0972071089 để được xác thực!");
                                    break;
                                case CheckInfoResponse.TIME_LIMIT:
                                    statusLabel.setVisible(true);
                                    statusLabel.setText("Máy tính đã hết thời gian sử dụng. Liên hệ 0972071089 để được xử lý!");
                                    break;
                                case CheckInfoResponse.PRODUCT_LIMIT:
                                    statusLabel.setVisible(true);
                                    statusLabel.setText("Gói sử dụng đã hết lưu lượng sử dụng. Liên hệ 0972071089 để được xử lý!");
                                    break;
                                case CheckInfoResponse.PRODUCT_LIMIT_IN_DAY:
                                    // Hết quota: kiểm tra lại mỗi 10 phút (hoặc ngay khi admin sửa gói), có quota thì
                                    // bật app và chạy tiếp lượt đang chờ
                                    quotaLimited = true;
                                    if (!StringUtils.isEmpty(checkInfoResponse.getOwner())) {
                                        // để nhận SUBSCRIPTION_UPDATED của owner cả khi mở app lúc đã hết quota
                                        prefs.put("owner", checkInfoResponse.getOwner());
                                    }
                                    RemainRequestHub.getInstance().reset(0);
                                    statusLabel.setVisible(true);
                                    statusLabel.setText("Quá hạn request cho một ngày!" + waitingNote());
                                    break;
                                case CheckInfoResponse.VERSION_INVALID:
                                    prefs.putBoolean("Latest", checkInfoResponse.isLatest());
                                    prefs.put("LatestVersion", checkInfoResponse.getLatestVersion());
                                    showInvalidVersion(
                                            "Vui lòng cập nhật version mới để sử dụng!",
                                            checkInfoResponse.getLatestVersion()
                                    );
                                    break;
                                default:
                                    showInvalidInfo("Server error!. Liên hệ 0972071089 để được xử lý!");
                            }
                        } else {
                            // Cập nhật thông tin thành công
                            updateAppInfo(checkInfoResponse);
                        }
                    });
                }
            } catch (Exception e) {
                System.out.println("Error checking info: " + e.getMessage());
                Platform.runLater(() -> {
                    updateSocketStatus();
                });
            }
        });
    }
    
    /**
     * Cập nhật thông tin ứng dụng từ check info response
     */
    private void updateAppInfo(CheckInfoResponse checkInfoResponse) {
        boolean wasLimited = quotaLimited;
        quotaLimited = checkInfoResponse.getRemainRequest() <= 0;
        if (wasLimited && !quotaLimited && !isLocalRunning && !isRunning) {
            // Thông báo hết quota / đang chờ quota không còn đúng (lượt đang chờ chạy tiếp thì tự ghi thông báo mới)
            statusLabel.setVisible(false);
            statusLabel.setText("");
        }
        prefs.putBoolean("Latest", checkInfoResponse.isLatest());
        prefs.put("LatestVersion", checkInfoResponse.getLatestVersion());
        prefs.put("owner", checkInfoResponse.getOwner());
        showUpdateSoftwareState();

        remainRequest.setText("" + checkInfoResponse.getRemainRequest());
        remainRequest.setVisible(true);
        remainRequestLabel.setVisible(true);
        RemainRequestHub.getInstance().reset(checkInfoResponse.getRemainRequest());

        CrawlExecutor.initExecutor(checkInfoResponse.getMaxThreads());
        ExportFileExecutor.initExecutor(1);

        // License hợp lệ: cho phép Run Local Product mà không cần bấm Start (nếu socket đã kết nối)
        isAppInfoReady = true;
        refreshFetchButtonState();
        tryResumeWaiting();
        
        System.out.println("App info updated: remainRequest=" + checkInfoResponse.getRemainRequest() + 
                          ", owner=" + checkInfoResponse.getOwner());
    }

    private void setupWebSocketHandlers() {
        // Gửi frame CONNECT STOMP với delay để đảm bảo WebSocket sẵn sàng
        ThreadManager.getInstance().submitTask(() -> {
            try {
                Thread.sleep(500); // Delay 500ms để WebSocket sẵn sàng
                
                // Kiểm tra WebSocket có sẵn sàng không
                if (socketManager.isConnected()) {
                    String connectFrame = "CONNECT\naccept-version:1.2\nheart-beat:10000,10000\n\n\u0000";
                    socketManager.send(connectFrame);
                    System.out.println("STOMP CONNECT frame sent after reconnect");
                } else {
                    System.err.println("WebSocket not ready, retrying in 1 second...");
                    Thread.sleep(1000);
                    if (socketManager.isConnected()) {
                        String connectFrame = "CONNECT\naccept-version:1.2\nheart-beat:10000,10000\n\n\u0000";
                        socketManager.send(connectFrame);
                        System.out.println("STOMP CONNECT frame sent after retry");
                    } else {
                        System.err.println("WebSocket still not ready after retry");
                    }
                }
            } catch (Exception e) {
                System.err.println("Error sending STOMP CONNECT frame: " + e.getMessage());
            }
        });
    }
    
    
    private void handleWebSocketMessage(String message) {
        System.out.println("Duyuno Received: " + message);
        if (message.startsWith("CONNECTED")) {
            System.out.println("Received CONNECTED frame, setting up subscriptions...");
            // Sau khi nhận CONNECTED, gửi SUBSCRIBE tới /topic/messages
            String subscribeFrame = "SUBSCRIBE\nid:sub-0\ndestination:/topic/messages\n\n\u0000";
            socketManager.send(subscribeFrame);

            String subscribeBroadcastFrame = "SUBSCRIBE\nid:sub-broadcast\ndestination:/topic/broadcast\n\n\u0000";
            socketManager.send(subscribeBroadcastFrame);

            // Subscribe để nhận response đăng ký
            String subscribeRegistrationFrame = "SUBSCRIBE\nid:sub-registration\ndestination:/queue/registration\n\n\u0000";
            socketManager.send(subscribeRegistrationFrame);

            // Gửi đăng ký machine với machineId và linkSheetId
            Platform.runLater(() -> {
                updateSocketStatus();
            });
        } else if (message.startsWith("MESSAGE")) {
            // Xử lý message thực tế từ topic
            System.out.println("Nhận message từ /topic/messages: " + message);
            System.out.println("Processing MESSAGE frame...");
            // Bóc tách phần JSON cuối cùng của message
            int jsonStart = message.lastIndexOf("\n{\"");
            if (jsonStart != -1) {
                String json = message.substring(jsonStart + 1).trim();
                try {
                    JsonObject obj = JsonParser.parseString(json).getAsJsonObject();
                    if (obj.has("action")) {
                        String action = obj.get("action").getAsString();
                        if (action.equalsIgnoreCase("CRAWLING") && isRunning) {
                            String diskSerialNumber = obj.has("diskSerialNumber") ? obj.get("diskSerialNumber").getAsString() : null;
                            String signature = obj.has("signature") ? obj.get("signature").getAsString() : null;
                            String linkSheetId = obj.has("linkSheetId") ? obj.get("linkSheetId").getAsString() : null;
//                                    String linkSheetName = obj.has("linkSheetName") ? obj.get("linkSheetName").getAsString() : null;
                            String pageNumber = obj.has("pageNumber") ? obj.get("pageNumber").getAsString() : null;
                            ArrayList<String> listProducts = parseListProducts(obj);
                            // id + title + ảnh chính từ extension: sản phẩm đủ 3 thông tin gọi getProduct/v3, thiếu thì v2
                            Map<String, com.phanduy.aliexscrap.model.LocalProductInfo> productInfos =
                                    com.phanduy.aliexscrap.model.LocalProductInfo.fromCrawlingMessage(obj);
                            prefs.put("linkSheetId", linkSheetId);

                            String machineId = ComputerIdentifier.getDiskSerialNumber(); // Thay bằng ID thực tế của máy

                            String registerFrame = "SEND\ndestination:/app/register\ncontent-type:application/json\n\n" +
                                    "{\"machineId\":\"" + machineId + "\",\"linkSheetId\":\"" + linkSheetId + "\"}\u0000";
                            socketManager.send(registerFrame);

                            if (ComputerIdentifier.getDiskSerialNumber().equals(diskSerialNumber) && signature != null && pageNumber != null) {
                                if (extensionWaiting != null) {
                                    // Đang chờ quota: chỉ lưu trang vào extension cache, có quota thì chạy cùng các trang khác
                                    queueExtensionPage(signature, pageNumber, listProducts, productInfos);
                                } else {
                                    startCrawling(signature, linkSheetId, pageNumber, listProducts, true, productInfos);
                                }
                            }
                        } else if (action.equalsIgnoreCase("TOOL_UPDATED")) {
                            // Admin vừa đổi version của tool: kiểm tra lại ngay để hiện (hoặc ẩn) nút Update v<bản mới>
                            String module = optString(obj, "module");
                            if (StringUtils.isEmpty(module) || "newpltool".equalsIgnoreCase(module)) {
                                System.out.println("Tool versions updated, checking version again");
                                checkLatestVersion();
                            }
                        } else if (action.equalsIgnoreCase("SUBSCRIPTION_UPDATED")) {
                            // Admin vừa sửa gói của owner (quota, hạn dùng...): check info lại ngay như lúc mở app,
                            // không phải đợi lần kiểm tra quota 10 phút; có quota thì lượt đang chờ tự chạy tiếp
                            String owner = optString(obj, "owner");
                            if (!StringUtils.isEmpty(owner) && owner.equalsIgnoreCase(prefs.get("owner", null))) {
                                System.out.println("Subscription of " + owner + " updated, checking info again");
                                checkInfoAndSetup();
                            }
                        } else if (action.equalsIgnoreCase("UPDATE_REQUEST")){
                            String owner = obj.has("owner") ? obj.get("owner").getAsString() : null;
                            System.out.println("Owner: " + owner);
                            if (!StringUtils.isEmpty(owner) && owner.equalsIgnoreCase(prefs.get("owner", null))) {
                                String remainRequestValue = obj.has("remainRequest") ? obj.get("remainRequest").getAsString() : null;
                                try {
                                    // Hub chỉ nhận giá trị nhỏ hơn giá trị hiện tại, rồi cập nhật label ở cả 2 màn hình
                                    RemainRequestHub.getInstance().publish(Integer.parseInt(remainRequestValue));
                                } catch (NumberFormatException ex) {
                                    System.out.println(message + ": " + ex.getMessage());
                                }
                            }

                        }
                    }
                } catch (Exception e) {
                    System.out.println("Lỗi parse JSON từ message: " + e.getMessage());
                }
            }
        }
    }
    

    private @Nullable String extractLastJsonObject(String message) {
        if (message == null) return null;
        int start = message.lastIndexOf('{');
        if (start < 0) return null;
        // Cắt từ dấu '{' cuối cùng tới hết chuỗi
        return message.substring(start).trim();
    }

    private @Nullable String optString(JsonObject o, String key) {
        if (o == null || key == null || !o.has(key) || o.get(key).isJsonNull()) return null;
        try { return o.get(key).getAsString(); } catch (Exception ignore) { return null; }
    }

    private ArrayList<String> parseListProducts(JsonObject obj) {
        ArrayList<String> out = new ArrayList<>();
        if (obj == null || !obj.has("listProducts") || obj.get("listProducts").isJsonNull()) return out;

        JsonElement lp = obj.get("listProducts");
        try {
            if (lp.isJsonArray()) {
                for (JsonElement el : lp.getAsJsonArray()) {
                    if (!el.isJsonNull()) out.add(el.getAsString());
                }
                return out;
            }
            // Trường hợp server gửi dưới dạng String: "[...]" hoặc "a, b, c"
            if (lp.isJsonPrimitive()) {
                String s = lp.getAsString();
                if (s != null) {
                    s = s.trim();
                    // Thử parse như JSON array string
                    if (s.startsWith("[") && s.endsWith("]")) {
                        try {
                            JsonArray arr = JsonParser.parseString(s).getAsJsonArray();
                            for (JsonElement el : arr) {
                                if (!el.isJsonNull()) out.add(el.getAsString());
                            }
                            return out;
                        } catch (Exception ignore) {
                            // rơi xuống split tay
                        }
                        // fallback: strip [] rồi split
                        s = s.substring(1, s.length() - 1);
                    }
                    // split theo dấu phẩy, trim từng phần tử
                    for (String part : s.split(",")) {
                        String v = part.trim();
                        if (!v.isEmpty()) {
                            // bỏ dấu ngoặc kép nếu có
                            if ((v.startsWith("\"") && v.endsWith("\"")) || (v.startsWith("'") && v.endsWith("'"))) {
                                v = v.substring(1, v.length() - 1);
                            }
                            out.add(v);
                        }
                    }
                }
            }
        } catch (Exception ignore) { /* để out rỗng */ }
        return out;
    }


    private void showInvalidInfo(String message) {
        Platform.runLater(
                () -> {
                    boolean ok = AlertUtil.showError("", message);
                    if (ok) {
                        Platform.exit();
                    }
                }
        );
    }

    private void showInvalidVersion(String message, String latestVersion) {
        Platform.runLater(
                () -> {
                    boolean confirmed = AlertUtil.showConfirmDialog("", message);
                    if (confirmed) {
                        downloadAndInstall(latestVersion, true);
                    } else {
                        Platform.exit();
                    }
                }
        );
    }

    /**
     * Tải file cài đặt bản latestVersion (có thanh tiến độ) về Downloads, chạy nó rồi thoát app.
     * exitOnFailure: bản đang dùng không còn hợp lệ thì tải lỗi cũng thoát; cập nhật tự chọn thì vẫn dùng tiếp.
     */
    private void downloadAndInstall(String latestVersion, boolean exitOnFailure) {
        String url = "https://iamhere.vn/AliexScrapInstaller-" + latestVersion + ".exe";
        String downloads = System.getProperty("user.home") + File.separator + "Downloads";
        File downloadsDir = new File(downloads);
        if (!downloadsDir.exists()) downloadsDir.mkdirs();
        String installer = downloads + File.separator + "AliexScrapInstaller-" + latestVersion + ".exe";

        DownloadTask task = new DownloadTask(url, installer);
        ProgressBar progressBar = new ProgressBar();
        progressBar.progressProperty().bind(task.progressProperty());
        Stage dialogStage = new Stage();
        dialogStage.initModality(Modality.APPLICATION_MODAL);
        dialogStage.setTitle("Đang tải bản cập nhật...");
        VBox vbox = new VBox(10, new Label("Đang tải bản cập nhật..."), progressBar);
        vbox.setPadding(new Insets(20));
        vbox.setAlignment(Pos.CENTER);
        dialogStage.setScene(new Scene(vbox, 350, 100));
        dialogStage.setResizable(false);

        task.setOnSucceeded(e -> {
            dialogStage.close();
            try {
                String absPath = new java.io.File(installer).getAbsolutePath();
                Runtime.getRuntime().exec("cmd /c start \"\" \"" + absPath + "\"");
                // Thoát để cài: nhớ lượt Search đang chạy (mở lại app thì chạy tiếp), đóng socket như khi tắt app
                shutdownSearchPanel();
                closeSocketConnection();
                System.exit(0);
            } catch (Exception ex) {
                AlertUtil.showError("Lỗi", "Không thể chạy file cài đặt: " + ex.getMessage());
                if (exitOnFailure) Platform.exit();
            }
        });
        task.setOnFailed(e -> {
            dialogStage.close();
            Throwable ex = task.getException();
            if (ex != null) ex.printStackTrace();
            AlertUtil.showError("Lỗi", "Không thể tải file cập nhật!");
            if (exitOnFailure) Platform.exit();
        });
        new Thread(task).start();
        dialogStage.showAndWait();
    }

    // Task download có progress
    private static class DownloadTask extends Task<Void> {
        private final String fileURL;
        private final String savePath;
        public DownloadTask(String fileURL, String savePath) {
            this.fileURL = fileURL;
            this.savePath = savePath;
        }
        @Override
        protected Void call() throws Exception {
            try {
                URL url = new URL(fileURL);
                java.net.HttpURLConnection conn = (java.net.HttpURLConnection) url.openConnection();
                conn.setRequestProperty("User-Agent", "Mozilla/5.0");
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(30000);
                int responseCode = conn.getResponseCode();
                if (responseCode != 200) throw new IOException("HTTP error: " + responseCode);
                long fileSize = conn.getContentLengthLong();
                try (InputStream in = new BufferedInputStream(conn.getInputStream());
                     FileOutputStream fileOutputStream = new FileOutputStream(savePath)) {
                    byte[] dataBuffer = new byte[8192];
                    int bytesRead;
                    long totalBytes = 0;
                    while ((bytesRead = in.read(dataBuffer, 0, 8192)) != -1) {
                        fileOutputStream.write(dataBuffer, 0, bytesRead);
                        totalBytes += bytesRead;
                        if (fileSize > 0) {
                            updateProgress(totalBytes, fileSize);
                        }
                    }
                }
                return null;
            } catch (Exception ex) {
                ex.printStackTrace(); // Log chi tiết lỗi download
                throw ex;
            }
        }
    }

    @FXML
    private void onOpenProductIdsFile() {
        FileOpener.openFileOrFolder(productIdsField.getText());
    }

    @FXML
    private void onOpenConfigFile() {
        FileOpener.openFileOrFolder(configFileField.getText());
    }

    @FXML
    private void onClearButton() {
        crawlTaskList.clear();
        crawlTaskMap.clear();
        clearButton.setDisable(true);
        CrawlExecutor.shutdownNow();
        if (isLocalRunning) {
            exitLocalRunningState(null);
        }
    }
    
    /**
     * Clear các task không phải Done và load lại extension cache
     * Được gọi khi socket reconnect thành công
     */
    private void clearTasksAndReloadCache() {
        Platform.runLater(() -> {
            // Đang Run Local Product: không xoá task local / không kéo extension cache vào
            if (isLocalRunning || isExternalRunning) {
                return;
            }
            if (!crawlTaskList.isEmpty()) {
                // Clear các task không phải Done
                crawlTaskList.removeIf(task -> !"Done".equals(task.getProgress()));

                // Clear map tương ứng
                crawlTaskMap.entrySet().removeIf(entry -> !"Done".equals(entry.getValue().getProgress()));

                // Update clearButton state
                if (crawlTaskList.isEmpty()) {
                    clearButton.setDisable(true);
                }

                // Load lại extension cache (tự động: không có cache thì thôi, không hiện popup).
                // Đang chờ quota thì không chạy: có quota tool tự chạy tiếp các trang này
                if (extensionWaiting == null) syncCache(false);

                System.out.println("Cleared non-Done tasks and reloaded extension cache after reconnect");
            }
        });
    }
    
    /**
     * Load extension cache data
     */
    private void loadExtensionCache() {
        try {
            ArrayList<ProductPage> pages = Utils.loadCacheData();
            if (pages != null && !pages.isEmpty()) {
                // Sort by signature first, then by pageNumber
                pages.sort((p1, p2) -> {
                    // First compare by signature
                    int signatureCompare = p1.getSignature().compareTo(p2.getSignature());
                    if (signatureCompare != 0) {
                        return signatureCompare;
                    }
                    // If signatures are equal, compare by pageNumber
                    return Integer.compare(Integer.parseInt(p1.getPageNumber()), Integer.parseInt(p2.getPageNumber()));
                });
                
                // Add to table
                for (ProductPage page : pages) {
                    CrawlTaskStatus status = new CrawlTaskStatus(page.getSignature(), Integer.parseInt(page.getPageNumber()), "Done");
                    crawlTaskMap.put(page.getSignature() + "_" + page.getPageNumber(), status);
                    crawlTaskList.add(status);
                }
                
                System.out.println("Loaded " + pages.size() + " cached pages from extension");
            }
        } catch (Exception e) {
            System.err.println("Error loading extension cache: " + e.getMessage());
        }
    }

    @FXML
    private void onClearCacheButton() {
        clearDirectoryKeepRoot(Configs.CACHE_PATH);
        AlertUtil.showAlert("Xóa cache", "Cache đã xóa!");
    }

    public boolean clearDirectoryKeepRoot(String dirPath) {
        Path root = Paths.get(dirPath);
        if (Files.notExists(root)) return true; // không có gì để xóa

        try (Stream<Path> walk = Files.walk(root)) {
            walk.filter(p -> !p.equals(root))                 // bỏ qua thư mục gốc
                    .sorted(Comparator.reverseOrder())           // xóa file trước, rồi đến folder
                    .forEach(p -> {
                        try {
                            tryDelete(p);
                        } catch (IOException e) {
                            throw new RuntimeException(e);
                        }
                    });
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    private static void tryDelete(Path p) throws IOException {
        try {
            Files.delete(p);
        } catch (IOException first) {
            // Trên Windows, file/folder read-only sẽ không xóa được -> bỏ cờ readonly rồi xóa lại
            DosFileAttributeView view = Files.getFileAttributeView(p, DosFileAttributeView.class, LinkOption.NOFOLLOW_LINKS);
            if (view != null) {
                try { view.setReadOnly(false); } catch (IOException ignore) {}
            }
            Files.delete(p);
        }
    }


    @FXML
    private void onOpenOutputFolder() {
        FileOpener.openFileOrFolder(outputField.getText());
    }

    @FXML
    private void onBrowserOutputFolder() {
        DirectoryChooser directoryChooser = getDirectoryChooser(outputField);

        // Show the dialog and get the selected directory
        Stage stage = (Stage) browseOutput.getScene().getWindow();
        File selectedDirectory = directoryChooser.showDialog(stage);

        // Process the selected directory
        if (selectedDirectory != null) {
            outputField.setText(selectedDirectory.getAbsolutePath());
            prefs.put("outputField", selectedDirectory.getAbsolutePath());
        }
    }

    @NotNull
    private DirectoryChooser getDirectoryChooser(TextField outputField) {
		String currentPath = outputField.getText();
		String folderPath = null;
		if (currentPath.isEmpty()) {
			folderPath = ".";
		} else {
			folderPath = currentPath.substring(0, currentPath.lastIndexOf("\\"));
		}

		DirectoryChooser directoryChooser = new DirectoryChooser();
		try {
			File init = getFallbackInitialDirectory(folderPath);
			directoryChooser.setInitialDirectory(init);
		} catch (Exception ignore) { }

        // Set the title for the DirectoryChooser dialog
        directoryChooser.setTitle("Select Output Folder");
        return directoryChooser;
    }

    @FXML
    private void onBrowserConfigFile() {
        String currentPath = configFileField.getText();
        String folderPath = null;
        if (currentPath.isEmpty()) {
            folderPath = ".";
        } else {
            folderPath = currentPath.substring(0, currentPath.lastIndexOf("\\"));
        }
        FileChooser fileChooser = new FileChooser();
		try {
			File init = getFallbackInitialDirectory(folderPath);
			fileChooser.setInitialDirectory(init);
		} catch (Exception ignore) { }

        // Set the title for the FileChooser dialog
        fileChooser.setTitle("Select Excel File");

        // Restrict the selection to Excel files
        fileChooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Excel Files", "*.xls", "*.xlsx")
        );

        // Show the dialog and get the selected file
        Stage stage = (Stage) browseConfigFile.getScene().getWindow();
        File selectedFile = fileChooser.showOpenDialog(stage);

        // Process the selected file
        if (selectedFile != null) {
            configFileField.setText(selectedFile.getAbsolutePath());
            prefs.put("configFileField", selectedFile.getAbsolutePath());
        }
    }

    @FXML
    private void onSyncCache() {
        syncCache(true);
    }

    /**
     * Chạy các trang trong extension cache. {@code alertWhenEmpty}: chỉ báo "Không có dữ liệu cache!" khi người
     * dùng bấm nút Run Extension Cache, không báo khi tự chạy lại sau lúc socket kết nối lại.
     */
    private void syncCache(boolean alertWhenEmpty) {
        syncCache(alertWhenEmpty, null);
    }

    /** cacheDate: chạy tiếp sau khi hết quota thì dùng lại cache sản phẩm của ngày đã chạy (null = hôm nay). */
    private void syncCache(boolean alertWhenEmpty, String cacheDate) {
        ArrayList<ProductPage> pages = Utils.loadCacheData();
        if (pages != null && !pages.isEmpty()) {
            // Sort by signature first, then by pageNumber
            pages.sort((p1, p2) -> {
                // First compare by signature
                int signatureCompare = p1.getSignature().compareTo(p2.getSignature());
                if (signatureCompare != 0) {
                    return signatureCompare;
                }
                // If signatures are equal, compare by pageNumber
                return Integer.compare(p1.getPageNumberInt(), p2.getPageNumberInt());
            });
            
            String linkSheetId = prefs.get("linkSheetId", null);
            if (!StringUtils.isEmpty(linkSheetId)) {
                for (ProductPage productPage : pages) {
                    startCrawling(productPage.getSignature(), linkSheetId, productPage.getPageNumber(), productPage.getIds(), false, false, null, null, null, null, null, productPage.getProductInfos(), null, false, cacheDate);
                }
            }
        } else if (alertWhenEmpty) {
            AlertUtil.showAlert("Cache Data", "Không có dữ liệu cache!");
        }
    }

    @FXML
    private void onFetchProductIdsFile() {
        if (isLocalRunning) {
            CrawlExecutor.shutdownNow();
            markUnfinishedTasksStopped();
            // Bấm Stop: không tự chạy tiếp lượt này nữa
            activeLocalRun = null;
            FetchResumeStore.clearLocalRun();
            exitLocalRunningState("Đã dừng Run Local Product!");
            return;
        }
        if (!prepareRunSettings()) {
            return;
        }

        String productIdsFilePath = productIdsField.getText();

        if (StringUtils.isEmpty(productIdsFilePath)) {
            AlertUtil.showError("", "Product IDs file not selected!");
            return;
        }

        File checkFile = new File(productIdsFilePath);
        if (!checkFile.exists()) {
            AlertUtil.showError("", "Product IDs file does not exist!");
            return;
        }

        // Lượt trước đang chờ quota: cùng file thì hỏi chạy tiếp hay chạy lại, khác file thì hỏi có bỏ lượt đó không
        FetchResumeStore.LocalRun waiting = FetchResumeStore.loadLocalRun();
        if (waiting != null) {
            boolean sameFile = waiting.filePath != null
                    && new File(waiting.filePath).getAbsoluteFile().equals(checkFile.getAbsoluteFile());
            if (sameFile) {
                Boolean resume = askResumeLocalRun(waiting);
                if (resume == null) return;
                if (resume) {
                    startLocalRun(waiting, false);
                    return;
                }
            } else if (!AlertUtil.showConfirmDialog("Run Local Product", "File " + waiting.fileName()
                    + " đang chờ quota để chạy tiếp (còn " + pendingPageCount(waiting) + " trang).\n"
                    + "Chạy file mới thì bỏ lượt đó. Tiếp tục?")) {
                return;
            }
            FetchResumeStore.clearLocalRun();
        }

        FetchResumeStore.LocalRun run = new FetchResumeStore.LocalRun();
        run.filePath = checkFile.getAbsolutePath();
        String fileName = checkFile.getName().replaceFirst("[.][^.]+$", "");
        // Signature riêng cho mỗi lần chạy: <tên file>_<yyyyMMddHHmmss>
        run.signature = fileName + "_" + new java.text.SimpleDateFormat("yyyyMMddHHmmss").format(new java.util.Date());
        // Cache theo tên file (không theo timestamp) để chạy lại cùng file vẫn dùng lại cache
        run.cacheName = "Local_" + fileName;
        run.cacheDate = FetchResumeStore.today();
        run.ignoreCache = isIgnoreCacheOn();
        startLocalRun(run, false);
    }

    /** Hộp thoại: file này đang chờ quota. true = chạy tiếp, false = chạy lại từ đầu, null = huỷ. */
    private Boolean askResumeLocalRun(FetchResumeStore.LocalRun waiting) {
        javafx.scene.control.ButtonType cont = new javafx.scene.control.ButtonType("Chạy tiếp",
                javafx.scene.control.ButtonBar.ButtonData.OK_DONE);
        javafx.scene.control.ButtonType fresh = new javafx.scene.control.ButtonType("Chạy lại từ đầu",
                javafx.scene.control.ButtonBar.ButtonData.OTHER);
        javafx.scene.control.ButtonType cancel = new javafx.scene.control.ButtonType("Huỷ",
                javafx.scene.control.ButtonBar.ButtonData.CANCEL_CLOSE);
        javafx.scene.control.Alert alert = new javafx.scene.control.Alert(
                javafx.scene.control.Alert.AlertType.CONFIRMATION, "", cont, fresh, cancel);
        alert.setTitle("Run Local Product");
        alert.setHeaderText("File " + waiting.fileName() + " đang chờ quota để chạy tiếp");
        alert.setContentText("Đã lấy được " + waiting.successIds.size() + "/" + waiting.totalProducts
                + " sản phẩm, còn " + pendingPageCount(waiting) + " trang chưa xong.\n\n"
                + "• Chạy tiếp: chạy các trang còn lại, sản phẩm đã lấy dùng lại cache (không tốn request).\n"
                + "• Chạy lại từ đầu: chạy lại cả file như lượt mới.");
        java.util.Optional<javafx.scene.control.ButtonType> picked = alert.showAndWait();
        if (!picked.isPresent() || picked.get() == cancel) return null;
        return picked.get() == cont;
    }

    /** Số trang của file chưa chạy xong (đọc lại file; đọc lỗi thì -1). */
    private static int pendingPageCount(FetchResumeStore.LocalRun run) {
        try {
            int pending = 0;
            for (ProductPage page : ExcelReader.readProductIdsFromExcel(run.filePath)) {
                if (!run.donePages.contains(page.getPageNumber())) pending++;
            }
            return pending;
        } catch (Exception e) {
            return -1;
        }
    }

    /**
     * Chạy Run Local Product: lượt mới, hoặc chạy tiếp lượt dừng vì hết quota (cùng signature, cùng ngày cache,
     * bỏ qua các trang đã xong). FX thread; đã gọi prepareRunSettings.
     * @return true nếu đã đưa ít nhất một trang vào chạy
     */
    private boolean startLocalRun(FetchResumeStore.LocalRun run, boolean auto) {
        boolean resume = !run.donePages.isEmpty() || !run.successIds.isEmpty() || !run.failIds.isEmpty();
        try {
            // Sử dụng SimpleExcelReader để đọc file
            ArrayList<ProductPage> pages = ExcelReader.readProductIdsFromExcel(run.filePath);

            if (pages.isEmpty()) {
                if (auto) {
                    FetchResumeStore.clearLocalRun();
                    statusLabel.setVisible(true);
                    statusLabel.setText("Không chạy tiếp được Run Local Product: file " + run.fileName() + " không còn product ID.");
                } else {
                    AlertUtil.showAlert("Info", "No product IDs found in the file!");
                }
                return false;
            }

            // Chỉ quản lý Stop riêng khi chưa bấm Start (không ở chế độ socket)
            boolean manageLocal = !isRunning;
            Runnable onDone = null;
            if (manageLocal) {
                localRunId++;
                localPendingTasks = 0;
                final int runId = localRunId;
                onDone = () -> Platform.runLater(() -> onLocalTaskDone(runId));
            }

            // {region, locale, googleSheetId} từ sheet Config của file ID (có giá trị mặc định); chạy tiếp thì giữ như lượt đầu
            if (run.region == null) {
                String[] localConfig = ExcelReader.readLocalRunConfig(run.filePath);
                run.region = localConfig[0];
                run.locale = localConfig[1];
                run.sheetId = localConfig[2];
            }
            // title/images theo ID: sản phẩm có đủ id + title + images thì gọi getProduct/v3, còn lại gọi v2
            java.util.Map<String, com.phanduy.aliexscrap.model.LocalProductInfo> localProductInfos =
                    ExcelReader.readLocalProductInfos(run.filePath);
            System.out.println("Run Local Product: " + localProductInfos.size() + " products have id + title + images (getProduct/v3)");
            System.out.println("Run Local Product region=" + run.region + " locale=" + run.locale + " googleSheetId=" + run.sheetId);
            System.out.println("Run Local Product signature=" + run.signature + (resume ? " (resume, cache " + run.cacheDate + ")" : ""));

            // Tiến độ: thành công / tổng số sản phẩm trong file
            int totalProducts = 0;
            for (ProductPage productPage : pages) {
                totalProducts += productPage.getIds().size();
            }
            run.totalProducts = totalProducts;
            startLocalProgress(totalProducts, run);
            final int progressRunId = localProgressRunId;
            com.phanduy.aliexscrap.interfaces.ProductResultListener productResultListener =
                    (productId, success, error) -> Platform.runLater(() -> onLocalProductResult(progressRunId, productId, success));

            activeLocalRun = run;
            // Lượt đang chạy thì không còn "chờ quota"; hết quota lần nữa thì lưu lại
            FetchResumeStore.clearLocalRun();
            int submitted = 0;
            for (ProductPage productPage : pages) {
                if (run.donePages.contains(productPage.getPageNumber())) continue;
                // linkSheetId = GoogleSheetID để gọi ggsheet/updateCrawlSignature (kèm thông tin store)
                if (startCrawling(run.signature, run.sheetId, productPage.getPageNumber(), productPage.getIds(), false, true, onDone, run.region, run.locale, run.cacheName, productResultListener, localProductInfos, null, run.ignoreCache, run.cacheDate)) {
                    submitted++;
                }
            }
            if (submitted == 0) {
                activeLocalRun = null;
                finishLocalProgress(null);
            }

            if (manageLocal && submitted > 0) {
                localPendingTasks += submitted;
                enterLocalRunningState();
                if (resume) {
                    statusLabel.setText((auto ? "Có quota: tự chạy tiếp" : "Chạy tiếp") + " Run Local Product (file "
                            + run.fileName() + ", " + submitted + " trang còn lại)...");
                }
            }
            return submitted > 0;
        } catch (Exception e) {
            if (auto) {
                statusLabel.setVisible(true);
                statusLabel.setText("Không chạy tiếp được Run Local Product (file " + run.fileName() + "): " + e.getMessage());
            } else {
                AlertUtil.showError("Error", "Failed to read product IDs file: " + e.getMessage());
            }
            e.printStackTrace();
            return false;
        }
    }

    @FXML
    private void onBrowserProductIdsFile() {
        String currentPath = productIdsField.getText();
        String folderPath = null;
        if (currentPath.isEmpty()) {
            folderPath = ".";
        } else {
            folderPath = currentPath.substring(0, currentPath.lastIndexOf("\\"));
        }
        FileChooser fileChooser = new FileChooser();
		try {
			File init = getFallbackInitialDirectory(folderPath);
			fileChooser.setInitialDirectory(init);
		} catch (Exception ignore) { }

        // Set the title for the FileChooser dialog
        fileChooser.setTitle("Select Excel File");

        // Restrict the selection to Excel files
        fileChooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Excel Files", "*.xls", "*.xlsx")
        );

        // Show the dialog and get the selected file
        Stage stage = (Stage) browseproductIdsFile.getScene().getWindow();
        File selectedFile = fileChooser.showOpenDialog(stage);

        // Process the selected file
        if (selectedFile != null) {
            productIdsField.setText(selectedFile.getAbsolutePath());
            prefs.put("productIdsField", selectedFile.getAbsolutePath());
        }
    }

    @FXML
    private void onOpenAmzProductTempFile1() {
        FileOpener.openFileOrFolder(amzProductTemplate1Field.getText());
    }

    @FXML
    private void onBrowserAmzProductTempFile1() {
        String currentPath = amzProductTemplate1Field.getText();
        String folderPath = null;
        if (currentPath.isEmpty()) {
            folderPath = ".";
        } else {
            folderPath = currentPath.substring(0, currentPath.lastIndexOf("\\"));
        }
        FileChooser fileChooser = new FileChooser();
		try {
			File init = getFallbackInitialDirectory(folderPath);
			fileChooser.setInitialDirectory(init);
		} catch (Exception ignore) { }

        // Set the title for the FileChooser dialog
        fileChooser.setTitle("Select Excel File");

        // Restrict the selection to Excel files
        fileChooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Excel Files", "*.xls", "*.xlsx")
        );

        // Show the dialog and get the selected file
        Stage stage = (Stage) browseTemplate1.getScene().getWindow();
        File selectedFile = fileChooser.showOpenDialog(stage);

        // Process the selected file
        if (selectedFile != null) {
            amzProductTemplate1Field.setText(selectedFile.getAbsolutePath());
            prefs.put("amzProductTemplate1Field", selectedFile.getAbsolutePath());
        }
    }

    private File getFallbackInitialDirectory(String preferredPath) {
        ArrayList<String> candidates = new ArrayList<>();
        if (preferredPath != null && !preferredPath.isEmpty()) {
            candidates.add(preferredPath);
        }
        String userHome = System.getProperty("user.home");
        candidates.add(userHome + File.separator + "Desktop");
        candidates.add(userHome + File.separator + "Documents");
        candidates.add(userHome);
        for (String p : candidates) {
            try {
                if (p == null) continue;
                File f = new File(p);
                if (f.exists() && f.isDirectory() && f.canRead()) {
                    return f;
                }
            } catch (SecurityException ignore) { }
        }
        return new File(userHome);
    }

    private void saveSettings() {
        prefs.put("outputField", outputField.getText());
        prefs.put("configFileField", configFileField.getText());

        System.out.println("Settings Saved!");
    }

    private void loadSettings() {
        outputField.setText(prefs.get("outputField", ""));
        configFileField.setText(prefs.get("configFileField", ""));
        productIdsField.setText(prefs.get("productIdsField", ""));
        amzProductTemplate1Field.setText(prefs.get("amzProductTemplate1Field", ""));
        System.out.println("Settings Loaded!");
    }

    // Method public để đóng socket từ bên ngoài
    public void closeSocketConnection() {
        if (socketManager != null) {
            socketManager.disconnect();
        }
    }
    
    // Method để bật/tắt auto reconnect
    public void setAutoReconnect(boolean enabled) {
        if (socketManager != null) {
            if (enabled) {
                socketManager.startAutoReconnect();
            } else {
                socketManager.stopAutoReconnect();
            }
        }
    }
    
    // Method để kiểm tra trạng thái auto reconnect
    public boolean isAutoReconnectEnabled() {
        return socketManager != null && socketManager.isReconnecting();
    }
    
    // Method để lấy thông tin reconnect
    public String getReconnectStatus() {
        if (socketManager == null) {
            return "Socket not initialized";
        }
        return socketManager.getConnectionStatus();
    }
    
    // Method để cập nhật socket status trên UI
    public void updateSocketStatus() {
        Platform.runLater(() -> {
            updateSocketStatusIcon();
        });
    }
    
    // Method để cập nhật icon socket status - chỉ có 2 trạng thái
    private void updateSocketStatusIcon() {
        System.out.println("updateSocketStatusIcon called - isNetworkAvailable: " + isNetworkAvailable + ", socketManager: " + (socketManager != null));
        
        if (socketManager == null) {
            System.out.println("Socket manager is null, showing connecting status");
            setSocketStatusIcon(ICON_CONNECTING_PATH, "Socket initializing...");
            statusLabel.setText("Đang mất kết nối không thể nhận tín hiệu từ extension!");
            statusLabel.setStyle("-fx-text-fill: orange;"); // Màu cam cho connecting
            return;
        }
        
        // Kiểm tra trạng thái mạng trước
        if (!isNetworkAvailable) {
            System.out.println("Network not available, showing error status");
            setSocketStatusIcon(ICON_ERROR_PATH, "No network connection");
            statusLabel.setText("Mất kết nối mạng!");
            statusLabel.setStyle("-fx-text-fill: red;"); // Màu đỏ cho mất mạng
            return;
        }
        
        if (socketManager.isConnected()) {
            setSocketStatusIcon(ICON_CONNECTED_PATH, "Socket connected");
            statusLabel.setText("Chờ nhận tín hiệu từ extension hoặc run local cache!");
            statusLabel.setStyle("-fx-text-fill: blue;"); // Màu xanh cho connected
        } else {
            // Tất cả các trạng thái khác đều hiển thị connecting
            String tooltip = "Socket connecting...";
            if (socketManager.isReconnecting()) {
                tooltip = "Socket reconnecting... (attempt " + socketManager.getReconnectAttempts() + ")";
            }
            statusLabel.setText("Đang mất kết nối không thể nhận tín hiệu từ extension!");
            statusLabel.setStyle("-fx-text-fill: orange;"); // Màu cam cho connecting
            setSocketStatusIcon(ICON_CONNECTING_PATH, tooltip);
        }
    }
    
    // Method để set icon và tooltip
    private void setSocketStatusIcon(String iconPath, String tooltip) {
        try {
            // Load image từ resources
            Image image = new Image(getClass().getResourceAsStream(iconPath));
            socketStatusIcon.setImage(image);
            socketStatusIcon.setFitWidth(12);
            socketStatusIcon.setFitHeight(12);
            socketStatusIcon.setPreserveRatio(true);
            socketStatusIcon.setSmooth(true);
            
            // Set tooltip
            Tooltip.install(socketStatusIcon, new Tooltip(tooltip));

        } catch (Exception e) {
            System.err.println("Error loading icon: " + iconPath + " - " + e.getMessage());
            // Fallback: sử dụng text nếu không load được icon
            socketStatusIcon.setImage(null);
            // Tạm thời sử dụng text fallback
            System.out.println("Using text fallback for socket status: " + tooltip);
        }
    }
    
    // Method để force reset reconnecting flag (for debugging)
    public void forceResetReconnecting() {
        if (socketManager != null) {
            socketManager.forceResetReconnecting();
        }
    }
    
    // Method static để lấy instance hiện tại
    public static OldHomePanelController getInstance() {
        return instance;
    }

    /**
     * Run Local Product chỉ bấm được khi: license đã check OK, socket đã kết nối
     * (để quản lý và đồng bộ remain request) và không có lần chạy local nào đang chạy.
     * Mất socket khi đang chạy local: không dừng lần chạy đó, chỉ không cho bắt đầu lần mới.
     */
    private void refreshFetchButtonState() {
        boolean socketConnected = socketManager != null && socketManager.isConnected();
        // Đang Run Local Product: nút là Stop, luôn bấm được
        fetchButton.setDisable(!isLocalRunning && (!isAppInfoReady || !socketConnected || isExternalRunning));
        refreshControlBlocks();
    }

    /**
     * Run Local Product đang chạy: khoá luồng Start (socket), nút Start thành Stop.
     */
    private void enterLocalRunningState() {
        isLocalRunning = true;
        // Dừng bằng chính nút Run Local Product (block chrome extension bị khoá khi block này chạy)
        fetchButton.setText(STOP_LABEL);
        fetchButton.setDisable(false);
        syncCache.setDisable(true);
        refreshControlBlocks();
        statusLabel.setVisible(true);
        statusLabel.setText("Đang chạy Run Local Product..." + (isIgnoreCacheOn() ? " (Ignore Cache: BẬT)" : ""));
    }

    /** Ô Ignore Cache ở Configs đang tick (đọc được từ mọi thread). */
    private boolean isIgnoreCacheOn() {
        return searchPanelController != null && searchPanelController.isIgnoreCache();
    }

    private void exitLocalRunningState(String message) {
        finishLocalProgress(message);
        isLocalRunning = false;
        localPendingTasks = 0;
        localRunId++; // bỏ qua callback của lần chạy cũ
        fetchButton.setText(LOCAL_RUN_LABEL);
        startButton.setText(START_LABEL);
        startButton.setDisable(socketManager == null || !socketManager.isConnected());
        refreshFetchButtonState();
        statusLabel.setVisible(message != null);
        statusLabel.setText(message != null ? message : "");
        if (!crawlTaskList.isEmpty()) {
            clearButton.setDisable(false);
        }
    }

    /**
     * Sau khi Stop: các page đang chạy/đang chờ chuyển thành Stop
     * (thread cũ không còn đẩy trạng thái lên nữa). Chạy trên FX thread.
     */
    private void markUnfinishedTasksStopped() {
        markUnfinishedTasks("Stop");
    }

    /**
     * Bỏ khỏi bảng trạng thái các dòng chưa xong (Chờ quota, Stop) của những lần chạy trước của cùng file
     * (signature = tên file + "_" + yyyyMMddHHmmss). FX thread.
     */
    void removeStaleFileRows(String fileName) {
        java.util.regex.Pattern sameFile = java.util.regex.Pattern.compile(
                java.util.regex.Pattern.quote(fileName) + "_\\d{14}");
        crawlTaskList.removeIf(task -> {
            String progress = task.getProgress();
            boolean stale = task.getSignature() != null && sameFile.matcher(task.getSignature()).matches()
                    && (WAIT_QUOTA_LABEL.equals(progress) || "Stop".equals(progress));
            if (stale) crawlTaskMap.remove(task.getSignature() + "_" + task.getPageNumber());
            return stale;
        });
    }

    /** Các page đang chạy / đang chờ chuyển thành {@code label} (Stop, Chờ quota). FX thread. */
    private void markUnfinishedTasks(String label) {
        for (CrawlTaskStatus task : crawlTaskList) {
            String progress = task.getProgress();
            if (progress == null
                    || "Waiting".equals(progress)
                    || "...".equals(progress)
                    || (progress.endsWith("%") && !progress.endsWith("100%"))) {
                task.setProgress(label);
            }
        }
    }

    /** Bắt đầu đếm tiến độ cho lần Run Local Product (chạy tiếp: đếm tiếp từ số đã lưu). Chạy trên FX thread. */
    private void startLocalProgress(int totalProducts, FetchResumeStore.LocalRun run) {
        localProgressRunId++;
        localTotalProducts = totalProducts;
        localSuccessIds.clear();
        localFailIds.clear();
        localSuccessIds.addAll(run.successIds);
        localFailIds.addAll(run.failIds);
        localProgressBox.setVisible(true);
        localProgressBox.setManaged(true);
        updateLocalProgressUi(null);
    }

    /** Kết quả 1 sản phẩm từ thread crawl (đã chuyển sang FX thread). */
    private void onLocalProductResult(int runId, String productId, boolean success) {
        if (runId != localProgressRunId) {
            return; // kết quả của lần chạy cũ
        }
        if (success) {
            localSuccessIds.add(productId);
            localFailIds.remove(productId);
        } else if (!localSuccessIds.contains(productId)) {
            localFailIds.add(productId);
        }
        updateLocalProgressUi(null);
    }

    /** Lần chạy kết thúc (hoàn tất / dừng): giữ lại số liệu cuối, ghi thêm trạng thái. */
    private void finishLocalProgress(String message) {
        if (localProgressBox.isVisible()) {
            localProgressRunId++; // từ giờ bỏ qua kết quả đến muộn
            updateLocalProgressUi(message == null ? "Đã kết thúc" : message.replace("!", ""));
        }
    }

    private void updateLocalProgressUi(String finishedNote) {
        localProgressLabel.setText("Thành công: " + localSuccessIds.size() + "/" + localTotalProducts + " sản phẩm");
    }

    // Chạy trên FX thread
    private void onLocalTaskDone(int runId) {
        if (!isLocalRunning || runId != localRunId) {
            return;
        }
        localPendingTasks--;
        if (localPendingTasks <= 0) {
            activeLocalRun = null;
            exitLocalRunningState("Run Local Product hoàn tất!");
        }
    }

    /**
     * Kiểm tra Config file, Amazon template, Output folder và áp dụng đường dẫn vào Configs.
     * Dùng chung cho Start và Run Local Product.
     * @return true nếu hợp lệ
     */
    private boolean prepareRunSettings() {
        if (isExternalRunning) {
            AlertUtil.showError("", "Đang lấy thông tin các sản phẩm vừa tìm kiếm, vui lòng đợi hoặc dừng trước!");
            return false;
        }
        String error = validateConfigAndTemplate();
        if (error != null) {
            AlertUtil.showError("", error);
            return false;
        }

        Configs.excelSampleFilePath = amzProductTemplate1Field.getText();

        String output = FileOpener.getFileNameWithoutExtension(outputField.getText());
        if (StringUtils.isEmpty(output)) {
            AlertUtil.showError("", "Output folder not selected!");
            return false;
        }

        Configs.TOOL_DATA_PATH = outputField.getText();
        Configs.updateDataPath();
        return true;
    }

    /** @return null nếu Config file và Amazon template hợp lệ, ngược lại là thông báo lỗi */
    private String validateConfigAndTemplate() {
        String configFile = configFileField.getText();
        if (StringUtils.isEmpty(configFile)) {
            return "Config file not selected!";
        }
        if (!new File(configFile).exists()) {
            return "Config file does not exist!";
        }
        String templateFilePath = amzProductTemplate1Field.getText();
        if (StringUtils.isEmpty(templateFilePath)) {
            return "Amazon template not selected!";
        }
        if (!new File(templateFilePath).exists()) {
            return "Template file does not exist!";
        }
        return null;
    }

    public LocalFileRunner getLocalFileRunner() {
        return localFileRunner;
    }

    /**
     * Cho màn hình Search Products chạy "Fetching search data": mỗi file kết quả search chạy như Run Local Product
     * (Config file + Amazon template của màn hình chính), xuất sản phẩm vào thư mục Output sản phẩm của Search Products.
     */
    /** Fetching search data: thời gian tối đa chờ ghi xong file kết quả của 1 file search. */
    private static final long EXPORT_WAIT_MS = 5 * 60 * 1000L;

    private final LocalFileRunner localFileRunner = new LocalFileRunner() {
        @Override
        public String beginExternalRun(String productOutputFolder) {
            if (isExternalRunning) return "Fetching search data đang chạy!";
            if (isRunning) return "Màn hình chính đang ở chế độ Start (nhận từ extension), hãy Stop trước!";
            if (isLocalRunning) return "Run Local Product đang chạy ở màn hình chính, hãy đợi hoặc dừng trước!";
            if (!isAppInfoReady) return "Chưa kiểm tra xong license ở màn hình chính!";
            String error = validateConfigAndTemplate();
            if (error != null) return "Màn hình chính: " + error;

            Configs.excelSampleFilePath = amzProductTemplate1Field.getText();
            Configs.TOOL_DATA_PATH = productOutputFolder;
            Configs.updateDataPath();

            isExternalRunning = true;
            startButton.setDisable(true);
            refreshFetchButtonState();
            syncCache.setDisable(true);
            statusLabel.setVisible(true);
            statusLabel.setText("Đang lấy thông tin các sản phẩm vừa tìm kiếm...");
            return null;
        }

        @Override
        public void endExternalRun() {
            if (!isExternalRunning) return;
            isExternalRunning = false;
            startButton.setDisable(socketManager == null || !socketManager.isConnected());
            refreshFetchButtonState();
            statusLabel.setVisible(false);
            statusLabel.setText("");
            if (!crawlTaskList.isEmpty()) {
                clearButton.setDisable(false);
            }
        }

        @Override
        public int countProducts(File file) {
            try {
                int total = 0;
                for (ProductPage page : ExcelReader.readProductIdsFromExcel(file.getAbsolutePath())) {
                    total += page.getIds().size();
                }
                return total;
            } catch (Exception e) {
                return -1;
            }
        }

        @Override
        public String runFileBlocking(File file, boolean ignoreCache, String cacheDate, com.phanduy.aliexscrap.interfaces.ProductResultListener listener) throws InterruptedException {
            String path = file.getAbsolutePath();
            ArrayList<ProductPage> pages;
            try {
                pages = ExcelReader.readProductIdsFromExcel(path);
            } catch (Exception e) {
                return "không đọc được file: " + e.getMessage();
            }
            if (pages.isEmpty()) {
                return "file không có product ID";
            }
            // {region, locale, googleSheetId} từ sheet Config (file search ghi sẵn theo thị trường đã chọn)
            String[] localConfig = ExcelReader.readLocalRunConfig(path);
            java.util.Map<String, com.phanduy.aliexscrap.model.LocalProductInfo> localProductInfos =
                    ExcelReader.readLocalProductInfos(path);
            String fileName = file.getName().replaceFirst("[.][^.]+$", "");
            String runSignature = fileName + "_" + new java.text.SimpleDateFormat("yyyyMMddHHmmss").format(new java.util.Date());
            String localCacheName = "Local_" + fileName;
            // Mỗi lần chạy file là một signature mới: dòng "Chờ quota" / "Stop" của lần chạy trước cùng file không
            // còn ai cập nhật, bỏ đi để bảng chỉ còn dòng của lần chạy này
            Platform.runLater(() -> removeStaleFileRows(fileName));

            // Stop / Clear / mất license đều gọi CrawlExecutor.shutdownNow() → tăng generation → thoát chờ
            int generation = CrawlExecutor.getRunGeneration();
            java.util.concurrent.Semaphore done = new java.util.concurrent.Semaphore(0);
            java.util.concurrent.FutureTask<Integer> submit = new java.util.concurrent.FutureTask<>(() -> {
                int submitted = 0;
                for (ProductPage productPage : pages) {
                    if (startCrawling(runSignature, localConfig[2], productPage.getPageNumber(), productPage.getIds(),
                            false, true, done::release, localConfig[0], localConfig[1], localCacheName,
                            listener, localProductInfos,
                            pages.size() == 1 ? fileName : fileName + "_page" + productPage.getPageNumber(), ignoreCache,
                            cacheDate)) {
                        submitted++;
                    }
                }
                return submitted;
            });
            Platform.runLater(submit); // startCrawling cập nhật UI nên chạy trên FX thread
            int submitted;
            try {
                submitted = submit.get();
            } catch (java.util.concurrent.ExecutionException e) {
                return "lỗi khởi tạo crawl: " + e.getCause();
            }
            if (submitted == 0) {
                return "không khởi tạo được crawl (kiểm tra Config file ở màn hình chính)";
            }
            while (!done.tryAcquire(submitted, 500, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                if (CrawlExecutor.getRunGeneration() != generation) {
                    return "đã dừng";
                }
            }
            // Bấm dừng: các task bị huỷ vẫn báo xong (done.release), nên phải xem lại có bị dừng không
            if (CrawlExecutor.getRunGeneration() != generation) {
                return "đã dừng";
            }
            // Chờ ghi xong file kết quả (ExportFileExecutor ghi sau khi crawl xong từng trang)
            if (!com.phanduy.aliexscrap.controller.thread.ExportFileExecutor.awaitPending(EXPORT_WAIT_MS)) {
                return CrawlExecutor.getRunGeneration() != generation ? "đã dừng" : "chưa ghi xong file kết quả";
            }
            return null;
        }

        @Override
        public boolean isQuotaLimited() {
            return quotaLimited;
        }

        @Override
        public void stopExternalRun() {
            CrawlExecutor.shutdownNow();
            Platform.runLater(OldHomePanelController.this::markUnfinishedTasksStopped);
        }
    };

    @FXML
    private void onStart() throws URISyntaxException {
//        if (client != null && client.isOpen()) {
//            client.close();
//            client = null;
//            CrawlExecutor.shutdownNow();
//            startButton.setText("Listen");
//            fetchButton.setDisable(true);
//            syncCache.setDisable(true);
//            // Enable clearButton nếu table có data
//            if (!crawlTaskList.isEmpty()) {
//                clearButton.setDisable(false);
//            }
//            return;
//        }
        if (isLocalRunning) {
            CrawlExecutor.shutdownNow();
            markUnfinishedTasksStopped();
            exitLocalRunningState("Đã dừng Run Local Product!");
            return;
        }

        if (isRunning) {
            // Bấm Stop: không tự chạy tiếp các trang đang chờ quota nữa (vẫn còn trong extension cache)
            clearExtensionWaiting();
            isRunning = false;
            startButton.setText(START_LABEL);
            syncCache.setDisable(true);
            updateSocketStatus();
            refreshFetchButtonState(); // mở lại các block khác của Bảng điều khiển
            CrawlExecutor.shutdownNow();
            markUnfinishedTasksStopped();
            
            // Dừng auto reconnect khi stop
            if (socketManager != null) {
                socketManager.stopAutoReconnect();
            }
            
            if (!crawlTaskList.isEmpty()) {
                clearButton.setDisable(false);
            }
            return;
        }

        startExtensionMode();
    }

    /** Bật chế độ Start (nhận trang từ chrome extension). FX thread. @return false nếu cấu hình chưa hợp lệ */
    private boolean startExtensionMode() {
        if (!prepareRunSettings()) {
            return false;
        }

        startButton.setText(STOP_LABEL);
        statusLabel.setVisible(true);
        statusLabel.setText("Chờ nhận tín hiệu từ extension hoặc run local cache!");
        updateSocketStatus();
        isRunning = true;
        refreshFetchButtonState();
        syncCache.setDisable(false);
        
        // Bật auto reconnect khi start
        setAutoReconnect(true);
        return true;
//        initSocket();
//        client.connect();
    }

    /** Chạy theo trang extension gửi về (socket) hoặc trang trong cache; productInfos có title + ảnh thì gọi v3. */
    private void startCrawling(String signature, String linkSheetId, String pageNumber, ArrayList<String> listProducts, boolean fromRemote,
                               Map<String, com.phanduy.aliexscrap.model.LocalProductInfo> productInfos) {
        startCrawling(signature, linkSheetId, pageNumber, listProducts, fromRemote, false, null, null, null, null, null, productInfos, null, false, null);
    }

    /**
     * @return true nếu task đã được đưa vào executor
     */
    private boolean startCrawling(String signature, String linkSheetId, String pageNumber, ArrayList<String> listProducts, boolean fromRemote, boolean isLocalRun, Runnable onDone, String localRegion, String localLocale, String localCacheName, com.phanduy.aliexscrap.interfaces.ProductResultListener productResultListener, java.util.Map<String, com.phanduy.aliexscrap.model.LocalProductInfo> localProductInfos, String outputFileName, boolean ignoreCache, String cacheDate) {
        downloadImageLabel.setText("");
        DownloadManager.getInstance().clearData();

        InputDataConfig inputDataConfig = null;
        try {
            inputDataConfig = SnakeReadOrderInfoSvs.getInstance().readStoreOrderLinks(configFileField.getText());
        } catch (Exception ex) {
            try (java.io.FileWriter fw = new java.io.FileWriter("error.log", true)) {
                fw.write("Exception while reading inputDataConfig: " + ex.toString() + "\n");
                for (StackTraceElement ste : ex.getStackTrace()) {
                    fw.write("    at " + ste.toString() + "\n");
                }
            } catch (Exception e) {}
            AlertUtil.showError("", "Error reading config file!");
            return false;
        }
        DataUtils.updateAllStores(inputDataConfig.listStores);

        String templateFilePath = amzProductTemplate1Field.getText();
        boolean isOldTemplate = ExcelUtils.isOldTemplate(templateFilePath);
        if (isOldTemplate) {
            inputDataConfig.params.put("template", "");
        } else {
            inputDataConfig.params.put("template", "NewTemplate");
        }
        BaseStoreOrderInfo storeOrderInfo = null;
        try {
            storeOrderInfo = inputDataConfig.listStores.get(0);
        } catch (Exception ex) {
            try (java.io.FileWriter fw = new java.io.FileWriter("error.log", true)) {
                fw.write("Exception when getting storeOrderInfo: " + ex.toString() + "\n");
                for (StackTraceElement ste : ex.getStackTrace()) {
                    fw.write("    at " + ste.toString() + "\n");
                }
            } catch (Exception e) {}
            AlertUtil.showError("", "Error getting storeOrderInfo!");
            return false;
        }

        String key = signature + "_" + pageNumber;
        if (!crawlTaskMap.containsKey(key)) {
            CrawlTaskStatus status = new CrawlTaskStatus(signature, Integer.parseInt(pageNumber), "Waiting");
            crawlTaskMap.put(key, status);
            Platform.runLater(() -> crawlTaskList.add(status));
            if (fromRemote) {
                Utils.saveProducts(signature, pageNumber, listProducts, localProductInfos);
            }
        } else {
            // Chạy lại page đã có trong bảng (vd sau khi Stop): reset trạng thái về Waiting
            CrawlTaskStatus existing = crawlTaskMap.get(key);
            Platform.runLater(() -> existing.setProgress("Waiting"));
        }

        try {
            ProcessCrawlRapidNoCrawlThread crawlThread = new ProcessCrawlRapidNoCrawlThread(
                    storeOrderInfo,
                    inputDataConfig.params,
                    signature,
                    linkSheetId,
                    pageNumber,
                    crawlProcessListener,
                    listProducts,
                    fromRemote,
                    isLocalRun
            );
            // Run Local Product (file ID) và extension (socket / cache) đều có thể có title + ảnh: đủ thì gọi v3
            crawlThread.setLocalProductInfos(localProductInfos);
            // Ignore Cache (Configs) áp dụng cho mọi cách lấy sản phẩm: Run, Run Local Product, chrome extension
            crawlThread.setIgnoreCache(ignoreCache || isIgnoreCacheOn());
            // Chạy tiếp sau khi hết quota: dùng lại cache của ngày đã chạy (sản phẩm đã lấy không tốn request lại)
            crawlThread.setCacheDate(cacheDate);
            if (isLocalRun) {
                crawlThread.setLocalRunInfo(localRegion, localLocale, localCacheName);
                crawlThread.setOutputFileName(outputFileName);
                crawlThread.setProductResultListener(productResultListener);
            }
            completedPages.remove(key);
            CrawlExecutor.executeThread(crawlThread, () -> {
                if (crawlThread.isPageCompleted()) completedPages.add(key);
                if (onDone != null) onDone.run();
            });
            return true;
        } catch (Exception ex) {
            try (java.io.FileWriter fw = new java.io.FileWriter("error.log", true)) {
                fw.write("Exception when creating or starting thread crawl: " + ex.toString() + "\n");
                for (StackTraceElement ste : ex.getStackTrace()) {
                    fw.write("    at " + ste.toString() + "\n");
                }
            } catch (Exception e) {}
            AlertUtil.showError("", "Error initializing crawl!");
            return false;
        }
    }

    CrawlProcessListener crawlProcessListener = new CrawlProcessListener() {
        @Override
        public void onPushState(String signature, String pageNumber, String status) {
            String key = signature + "_" + pageNumber;
            CrawlTaskStatus taskStatus = crawlTaskMap.get(key);
            if (taskStatus != null) {
                Platform.runLater(() -> {
                    taskStatus.setProgress(status);
                    taskStatus.setSignature(signature);
                    taskStatus.setPageNumber(Integer.parseInt(pageNumber));
                });
            }
        }

        @Override
        public void onStop(String result) {
            // Hết quota request trong ngày: dừng các trang đang chạy, chờ có quota rồi tự chạy tiếp
            Platform.runLater(() -> onDailyQuotaReached(result));
        }

        @Override
        public void updateRemainRequest(int remainRequestCount) {
            // Response thiếu remainRequest sẽ là 0: bỏ qua (giá trị 0 thật vẫn đến qua socket UPDATE_REQUEST)
            if (remainRequestCount > 0) {
                RemainRequestHub.getInstance().publish(remainRequestCount);
            }
        }
    };

    DownloadListener downloadListener = new DownloadListener() {
        @Override
        public void onComplete(String key) {
            Platform.runLater(() -> {
                updateDownloadState();
            });
        }
    };

    public void updateDownloadState() {
//        if (StringUtils.isEmpty(Configs.vpsIp)) {
//            lblDownloadState.setText("");
//        } else {
//            lblDownloadState.setText("" + DownloadManager.getInstance().getTotalComplete() + "/" + DownloadManager.getInstance().getTotalDownload());
//        }
        downloadImageLabel.setText("Downloaded Images: " + DownloadManager.getInstance().getTotalComplete());
    }

    /** Phần Search: các khối của nó được gắn vào 3 cột của màn hình này (xem {@link #mountSearchPanel}). */
    private SearchProductsController searchPanelController;
    @FXML private VBox searchConfigSlot;
    @FXML private VBox searchControlSlot;
    @FXML private VBox fetchControlSlot;
    @FXML private HBox searchStatusSlot;
    @FXML private VBox logsSlot;
    @FXML private VBox ignoreCacheSlot;
    @FXML private VBox autoResumeSlot;
    @FXML private VBox localBlock;
    @FXML private VBox extensionBlock;
    @FXML private HBox clearBox;
    @FXML private VBox configsPanel;
    @FXML private Separator configsSeparator;
    @FXML private Button toggleConfigsButton;
    @FXML private Button updateSoftwareButton;
    /** Đang hỏi server version mới nhất (bấm Show Configs liên tục thì không gửi chồng). */
    private final java.util.concurrent.atomic.AtomicBoolean checkingVersion = new java.util.concurrent.atomic.AtomicBoolean();
    private static final String HIDE_CONFIGS_LABEL = "Hide Configs";
    private static final String SHOW_CONFIGS_LABEL = "Show Configs";

    /** Nút Hide Configs / Show Configs: ẩn / hiện cột Configs, cột Logs giãn ra lấp chỗ trống. */
    @FXML
    private void onToggleConfigs() {
        boolean show = !configsPanel.isVisible();
        configsPanel.setVisible(show);
        configsPanel.setManaged(show);
        configsSeparator.setVisible(show);
        configsSeparator.setManaged(show);
        toggleConfigsButton.setText(show ? HIDE_CONFIGS_LABEL : SHOW_CONFIGS_LABEL);
        if (show) checkLatestVersion();
    }

    /**
     * Chạy nền: hỏi server version mới nhất (check info như lúc mở app), lưu Latest / LatestVersion rồi cập nhật
     * nút "Update <bản mới>". Lỗi mạng / server không trả version: giữ kết quả lần check trước.
     */
    private void checkLatestVersion() {
        if (!checkingVersion.compareAndSet(false, true)) return;
        Thread t = new Thread(() -> {
            try {
                CheckInfoResponse info = ApiCall.getInstance().checkInfo(new CheckInfoReq(
                        VersionUtils.getAppVersionFromResource(), ComputerIdentifier.getDiskSerialNumber(), "newpltool"));
                if (info != null && info.getLatestVersion() != null && !info.getLatestVersion().trim().isEmpty()) {
                    prefs.putBoolean("Latest", info.isLatest());
                    prefs.put("LatestVersion", info.getLatestVersion().trim());
                }
            } catch (Exception e) {
                System.out.println("Check version failed: " + e.getMessage());
            } finally {
                checkingVersion.set(false);
            }
            Platform.runLater(this::showUpdateSoftwareState);
        }, "check-latest-version");
        t.setDaemon(true);
        t.start();
    }

    /** Có bản mới hơn thì hiện nút "Update <bản mới>" (vd: Update 1.2.8) ở đầu cột Configs; chưa biết bản mới nhất thì không hiện. */
    private void showUpdateSoftwareState() {
        if (updateSoftwareButton == null) return;
        String latestVersion = prefs.get("LatestVersion", "").trim();
        boolean show = !latestVersion.isEmpty() && !prefs.getBoolean("Latest", true);
        updateSoftwareButton.setVisible(show);
        updateSoftwareButton.setManaged(show);
        if (show) {
            updateSoftwareButton.setText("Update v" + latestVersion);
            updateSoftwareButton.setTooltip(new Tooltip("Cập nhật lên bản " + latestVersion
                    + " (đang dùng " + VersionUtils.getAppVersionFromResource() + ")"));
        }
    }

    /** Nút Update <bản mới>: hỏi lại rồi tải bản mới, cài xong app tự thoát. */
    @FXML
    private void onUpdateSoftware() {
        String latestVersion = prefs.get("LatestVersion", "").trim();
        if (latestVersion.isEmpty()) return;
        boolean confirmed = AlertUtil.showConfirmDialog("Update " + latestVersion,
                "Cập nhật lên bản " + latestVersion + " (đang dùng " + VersionUtils.getAppVersionFromResource()
                        + ")?\nApp sẽ tải bản cài đặt rồi tự đóng để cài.");
        if (confirmed) downloadAndInstall(latestVersion, false);
    }
    private static final String LOCAL_RUN_LABEL = "Run Local Product";

    // ---------------------------------------------------------------------------------------------
    // Hết quota request trong ngày: chờ có quota rồi tự chạy tiếp

    /**
     * Một trang báo hết quota (các trang chạy song song có thể cùng báo): dừng các trang đang chạy, lưu lại
     * phần chưa xong của luồng đang chạy, chờ có quota. FX thread.
     */
    private void onDailyQuotaReached(String message) {
        System.out.println("Daily quota reached: " + message);
        quotaLimited = true;
        // Hub về 0 trước khi dừng: Run của phần Search thấy hết quota thay vì "đã dừng"
        RemainRequestHub.getInstance().reset(0);
        CrawlExecutor.shutdownNow();
        markUnfinishedTasks(WAIT_QUOTA_LABEL);
        if (isLocalRunning && activeLocalRun != null) {
            FetchResumeStore.LocalRun run = activeLocalRun;
            activeLocalRun = null;
            saveLocalRunForResume(run);
            exitLocalRunningState(null);
            statusLabel.setVisible(true);
            statusLabel.setText("Hết quota request trong ngày. Run Local Product (file " + run.fileName() + ") "
                    + resumeHint(pendingPageCount(run) + " trang còn lại"));
        } else if (isRunning && extensionWaiting == null) {
            FetchResumeStore.Extension ext = new FetchResumeStore.Extension();
            ext.cacheDate = FetchResumeStore.today();
            extensionWaiting = ext;
            FetchResumeStore.saveExtension(ext);
            statusLabel.setVisible(true);
            statusLabel.setText("Hết quota request trong ngày. Chrome extension "
                    + resumeHint("các trang chưa xong (kể cả trang extension gửi thêm)"));
        }
        if (!crawlTaskList.isEmpty()) {
            clearButton.setDisable(false);
        }
    }

    /** "sẽ tự chạy tiếp ... khi có quota", hoặc cách chạy tiếp bằng tay khi đã tắt ô Tự chạy tiếp. */
    private String resumeHint(String what) {
        return isAutoResumeEnabled()
                ? "sẽ tự chạy tiếp " + what + " khi có quota (tool kiểm tra mỗi " + QUOTA_CHECK_MINUTES
                + " phút, kể cả khi tắt app rồi mở lại)."
                : "đang chờ quota: bật ô Tự chạy tiếp, hoặc khi có quota thì bấm lại nút để chạy tiếp " + what + ".";
    }

    /** Lưu lượt Run Local Product để chạy tiếp: các trang đã xong và id đã lấy / lỗi. */
    private void saveLocalRunForResume(FetchResumeStore.LocalRun run) {
        String prefix = run.signature + "_";
        for (String key : completedPages) {
            if (key.startsWith(prefix)) {
                String page = key.substring(prefix.length());
                if (!run.donePages.contains(page)) run.donePages.add(page);
            }
        }
        run.successIds = new ArrayList<>(localSuccessIds);
        run.failIds = new ArrayList<>(localFailIds);
        FetchResumeStore.saveLocalRun(run);
    }

    /** Trang extension gửi về lúc đang chờ quota: lưu vào extension cache, hiện "Chờ quota". Thread socket. */
    private void queueExtensionPage(String signature, String pageNumber, ArrayList<String> listProducts,
                                    Map<String, com.phanduy.aliexscrap.model.LocalProductInfo> productInfos) {
        Utils.saveProducts(signature, pageNumber, listProducts, productInfos);
        String key = signature + "_" + pageNumber;
        Platform.runLater(() -> {
            CrawlTaskStatus status = crawlTaskMap.get(key);
            if (status == null) {
                status = new CrawlTaskStatus(signature, Integer.parseInt(pageNumber), WAIT_QUOTA_LABEL);
                crawlTaskMap.put(key, status);
                crawlTaskList.add(status);
            } else {
                status.setProgress(WAIT_QUOTA_LABEL);
            }
        });
    }

    private void clearExtensionWaiting() {
        extensionWaiting = null;
        FetchResumeStore.clearExtension();
    }

    /** Ô "Tự chạy tiếp" ở Configs (block Tìm kiếm sản phẩm): dùng chung cho Search, Run, Run Local Product, extension. */
    private boolean isAutoResumeEnabled() {
        return searchPanelController == null || searchPanelController.isAutoResumeEnabled();
    }

    /** Mở app: lượt Run Local Product / chrome extension dừng vì hết quota trước khi tắt app thì chờ chạy tiếp. */
    private void restoreWaitingRuns() {
        extensionWaiting = FetchResumeStore.loadExtension();
        FetchResumeStore.LocalRun run = FetchResumeStore.loadLocalRun();
        if (run != null) {
            localTotalProducts = run.totalProducts;
            localSuccessIds.clear();
            localSuccessIds.addAll(run.successIds);
            localProgressBox.setVisible(true);
            localProgressBox.setManaged(true);
            updateLocalProgressUi(null);
        }
        String note = waitingNote();
        if (!note.isEmpty()) {
            statusLabel.setVisible(true);
            statusLabel.setText(note.trim());
        }
    }

    /** Mô tả các lượt đang chờ quota (rỗng nếu không có), để ghi kèm thông báo hết quota. */
    private String waitingNote() {
        StringBuilder sb = new StringBuilder();
        FetchResumeStore.LocalRun run = FetchResumeStore.loadLocalRun();
        if (run != null) {
            sb.append(" Run Local Product (file ").append(run.fileName()).append(") ")
                    .append(resumeHint(pendingPageCount(run) + " trang còn lại"));
        }
        if (extensionWaiting != null) {
            sb.append(" Chrome extension ").append(resumeHint("các trang còn trong extension cache"));
        }
        return sb.toString();
    }

    /** Mỗi 10 phút: đang hết quota thì hỏi lại server (checkInfo, không tốn request); có quota thì chạy tiếp. */
    private void onQuotaTick() {
        // Số request còn lại về 0 (kể cả do Search báo) cũng hỏi lại server: có quota thì mở lại Bảng điều khiển
        if (isQuotaExhausted() || !isAppInfoReady) {
            probeQuota();
        } else {
            tryResumeWaiting();
        }
    }

    /** checkInfo chạy nền, không hiện popup: có quota thì cập nhật như lúc mở app (rồi tự chạy tiếp lượt đang chờ). */
    private void probeQuota() {
        if (!quotaProbing.compareAndSet(false, true)) return;
        ThreadManager.getInstance().submitTask(() -> {
            try {
                CheckInfoResponse info = ApiCall.getInstance().checkInfo(new CheckInfoReq(
                        VersionUtils.getAppVersionFromResource(), ComputerIdentifier.getDiskSerialNumber(), "newpltool"));
                if (info != null && info.getResultCode() == 1 && info.getRemainRequest() > 0) {
                    Platform.runLater(() -> {
                        statusLabel.setVisible(false);
                        statusLabel.setText("");
                        updateAppInfo(info); // RemainRequestHub.reset → các lượt đang chờ quota chạy tiếp
                    });
                }
            } catch (Exception e) {
                System.out.println("Quota check failed: " + e.getMessage());
            } finally {
                quotaProbing.set(false);
            }
        });
    }

    /**
     * FX thread: có quota, socket đã kết nối và không block nào đang chạy thì chạy tiếp lượt đang chờ quota:
     * chrome extension (các trang trong extension cache) hoặc Run Local Product (các trang chưa xong).
     * Run của phần Search do SearchProductsController tự chạy tiếp.
     */
    private void tryResumeWaiting() {
        if (quotaLimited || !isAppInfoReady || RemainRequestHub.getInstance().get() <= 0) return;
        if (!isAutoResumeEnabled()) return;
        if (socketManager == null || !socketManager.isConnected()) return;
        if (isLocalRunning || isExternalRunning) return;
        if (searchPanelController != null && (searchPanelController.isSearchBusy() || searchPanelController.isFetchBusy())) return;
        if (extensionWaiting != null) {
            resumeExtension();
            return;
        }
        if (isRunning) return;
        FetchResumeStore.LocalRun run = FetchResumeStore.loadLocalRun();
        if (run == null) return;
        String error = autoResumeConfigError();
        if (error != null) {
            reportAutoResumeError("Run Local Product (file " + run.fileName() + ")", error);
            return;
        }
        lastAutoResumeError = null;
        if (prepareRunSettings()) startLocalRun(run, true);
    }

    /** Chạy tiếp các trang của chrome extension (bật lại Start nếu app đã được mở lại). FX thread. */
    private void resumeExtension() {
        FetchResumeStore.Extension ext = extensionWaiting;
        if (!isRunning) {
            String error = autoResumeConfigError();
            if (error != null) {
                reportAutoResumeError("chrome extension", error);
                return;
            }
            if (!startExtensionMode()) return;
        }
        lastAutoResumeError = null;
        clearExtensionWaiting();
        ArrayList<ProductPage> pending = Utils.loadCacheData();
        statusLabel.setVisible(true);
        statusLabel.setText(pending == null || pending.isEmpty()
                ? "Có quota trở lại. Chờ nhận tín hiệu từ extension hoặc run local cache!"
                : "Có quota: tự chạy tiếp " + pending.size() + " trang của chrome extension...");
        syncCache(false, ext.cacheDate);
    }

    /** Lỗi cấu hình khiến không tự chạy tiếp được (không hiện popup). */
    private String autoResumeConfigError() {
        String error = validateConfigAndTemplate();
        if (error != null) return error;
        if (StringUtils.isEmpty(FileOpener.getFileNameWithoutExtension(outputField.getText()))) {
            return "Output folder not selected!";
        }
        return null;
    }

    private void reportAutoResumeError(String what, String error) {
        String text = "Có quota nhưng chưa tự chạy tiếp được " + what + ": " + error
                + " Sửa cấu hình rồi tool sẽ thử lại sau " + QUOTA_CHECK_MINUTES + " phút.";
        if (text.equals(lastAutoResumeError)) return;
        lastAutoResumeError = text;
        statusLabel.setVisible(true);
        statusLabel.setText(text);
    }

    /**
     * Bảng điều khiển: block nào đang chạy thì các block còn lại bị khoá (mờ đi), tránh bấm nhầm.
     * Block đang chạy vẫn bấm được để Stop. Gọi lại mỗi khi một block bắt đầu / dừng.
     */
    /** Hết quota request trong ngày: server báo hết, hoặc số request còn lại về 0. */
    private boolean isQuotaExhausted() {
        return quotaLimited || RemainRequestHub.getInstance().get() == 0;
    }

    private void refreshControlBlocks() {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(this::refreshControlBlocks);
            return;
        }
        if (searchPanelController == null || localBlock == null) return;
        boolean search = searchPanelController.isSearchBusy();
        boolean fetch = searchPanelController.isFetchBusy() || isExternalRunning;
        boolean local = isLocalRunning;
        boolean extension = isRunning;
        boolean any = search || fetch || local || extension;
        // Hết quota request trong ngày: khoá hết các block chạy (Hide/Show Configs vẫn bấm được). Lượt đang chờ quota
        // tự chạy tiếp khi có quota (ô Tự chạy tiếp), lúc đó các block mở lại
        boolean noQuota = isQuotaExhausted();
        searchControlSlot.setDisable(noQuota || any && !search);
        fetchControlSlot.setDisable(noQuota || any && !fetch);
        localBlock.setDisable(noQuota || any && !local);
        extensionBlock.setDisable(noQuota || any && !extension);
        // Bảng trạng thái (cột Logs) luôn xem được; Clear dừng cả CrawlExecutor nên khoá khi Run đang chạy
        if (clearBox != null) clearBox.setDisable(fetch);
    }

    /**
     * Nạp phần Search (SearchProductsPanel.fxml, controller riêng) rồi gắn từng khối của nó vào đúng cột:
     * cấu hình tìm kiếm vào cột Cấu hình, Search và Fetch vào cột Điều khiển, Logs vào cột phải.
     */
    private void mountSearchPanel() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/phanduy/aliexscrap/SearchProductsPanel.fxml"));
            loader.load();
            searchPanelController = loader.getController();
        } catch (IOException e) {
            e.printStackTrace();
            AlertUtil.showError("", "Cannot load Search: " + e.getMessage());
            return;
        }
        // Search nằm ngay trên màn hình này: Fetch bên Search dùng luồng Run Local Product
        searchPanelController.setLocalFileRunner(localFileRunner);
        SearchProductsController.Blocks b = searchPanelController.blocks();
        searchConfigSlot.getChildren().setAll(b.config);
        searchControlSlot.getChildren().setAll(b.searchControl);
        fetchControlSlot.getChildren().setAll(b.fetchControl);
        searchStatusSlot.getChildren().setAll(b.status);
        logsSlot.getChildren().setAll(b.logs);
        ignoreCacheSlot.getChildren().setAll(b.ignoreCache);
        autoResumeSlot.getChildren().setAll(b.autoResume);
        searchPanelController.setBusyListener(this::refreshControlBlocks);
        searchPanelController.setOtherBlockBusy(() -> isLocalRunning || isRunning);
    }

    /** Gọi khi tắt app: huỷ / nhớ lượt Search đang chạy, dừng Fetch. */
    public void shutdownSearchPanel() {
        if (searchPanelController != null) searchPanelController.shutdown();
    }

    private void updateStatusLabelLayout() {
        boolean startVisible = startButton.isVisible();
        leftSpacer.setVisible(true);
        rightSpacer.setVisible(startVisible);
        leftSpacer.setManaged(true);
        rightSpacer.setManaged(startVisible);
    }
}
