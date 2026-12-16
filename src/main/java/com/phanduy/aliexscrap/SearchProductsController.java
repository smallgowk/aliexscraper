package com.phanduy.aliexscrap;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.phanduy.aliexscrap.api.ApiClient;
import com.phanduy.aliexscrap.api.ApiResponse;
import com.phanduy.aliexscrap.api.ApiService;
import com.phanduy.aliexscrap.controller.FetchResumeStore;
import com.phanduy.aliexscrap.controller.RemainRequestHub;
import com.phanduy.aliexscrap.controller.SocketManager;
import com.phanduy.aliexscrap.interfaces.LocalFileRunner;
import com.phanduy.aliexscrap.model.ProductPage;
import com.phanduy.aliexscrap.model.request.RapidSearchCrawlReq;
import com.phanduy.aliexscrap.search.KeywordBatch;
import com.phanduy.aliexscrap.search.SavedSearchSession;
import com.phanduy.aliexscrap.search.SearchSessionStore;
import com.phanduy.aliexscrap.utils.ExcelReader;
import com.phanduy.aliexscrap.utils.AlertUtil;
import com.phanduy.aliexscrap.utils.ComputerIdentifier;
import com.phanduy.aliexscrap.utils.FileOpener;
import com.phanduy.aliexscrap.utils.StringUtils;
import com.phanduy.aliexscrap.rewrite.ClaudeCodeRewriter;
import com.phanduy.aliexscrap.rewrite.DescriptionFileProcessor;
import javafx.event.ActionEvent;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.Node;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;
import javafx.util.Duration;
import retrofit2.Call;
import retrofit2.Response;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import java.util.prefs.Preferences;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Màn hình Search Products: lấy nhiều sản phẩm nhất có thể theo từ khóa bằng API Crawl chạy nền
 * (pltool/rapid/search/crawl/*, xem rapid-search-max-products.md). Server tự chia truy vấn theo sort
 * và khoảng giá để vượt giới hạn ~1.200 sản phẩm của search thường; client chỉ start → poll status →
 * lấy items. Cứ đủ 60 sản phẩm thì ghi 1 file {keyword}_{timestamp}_page{n}.xlsx (Sheet1, cột ProductIds | Title | Image).
 * Dùng .xlsx với ô kiểu String (không dùng .csv) để Excel không đổi id 16 chữ số thành số dạng 3.25681E+15.
 * Chạy độc lập, không dùng chung executor/trạng thái với màn hình chính.
 */
public class SearchProductsController {

    private static final String MODULE = "newpltool";
    private static final String CURRENCY = "USD";
    private static final int IDS_PER_FILE = 60;
    /** Sản phẩm quảng cáo: đủ 30 id là ghi 1 file SearchResultAd ngay trong lúc job chạy. */
    static final int AD_IDS_PER_FILE = 30;
    private static final int MAX_RETRY = 3;

    // Không giới hạn số request cho mỗi lần tìm: gửi mức tối đa server nhận (20000 / lần start, resume);
    // job tự dừng khi hết quota request trong ngày (RapidRequestQuota trên server).
    private static final int MAX_REQUESTS = 20000;
    // Cố định 3 luồng (mặc định của server), không cho người dùng chỉnh
    private static final int PARALLELISM = 3;
    // Đếm lại số file trong Output Folder\SearchResults mỗi 2 giây (kể cả khi không chạy)
    private static final double RESULTS_COUNT_REFRESH_SECONDS = 2;
    // Chỉ có một cách chạy tiếp lượt tìm đang dừng: bấm Search, tool hỏi "Chạy tiếp" hay "Tìm lại từ đầu".
    static final String HOW_TO_CONTINUE = "bấm Search (giữ nguyên từ khóa và bộ lọc) rồi chọn \"Chạy tiếp\"";
    private static final long POLL_INTERVAL_MS = 4000;     // tài liệu: poll mỗi 3–5 giây
    // Sau khi bấm Stop (đã gửi cancel): server chỉ chuyển sang CANCELLED khi các trang Rapid đang lấy xong
    // (vài giây), nên vẫn hỏi status nhưng thưa (1 giây/lần), và thôi theo dõi sau 60 giây.
    static final long STOP_POLL_INTERVAL_MS = 1000;
    static final long STOP_WAIT_LIMIT_MS = 60_000;
    private static final int MAX_STATUS_FAILS = 5;
    // Lấy items trong lúc job chạy: mỗi lần poll đọc lại từ trước vị trí đã đọc ITEMS_TAIL_MARGIN item đến hết
    // (bỏ trùng theo itemId), vì các luồng ghi song song có thể chèn item vào cuối lệch thứ tự một chút.
    // Đủ 60 id là ghi file ngay. Khi job dừng sẽ quét lại toàn bộ để không sót.
    private static final int ITEMS_PAGE_SIZE = 200;
    private static final int ITEMS_TAIL_MARGIN = 100;
    // Quét lại toàn bộ khi job dừng. Không để trang quá lớn: server (nginx) cắt response trên ~170 KB
    // (khoảng 300 sản phẩm), client báo "unexpected end of stream" và không bao giờ lấy được kết quả.
    private static final int SWEEP_PAGE_SIZE = 200;

    private static final String STATUS_RUNNING = "RUNNING";
    private static final String STATUS_PAUSED = "PAUSED";
    private static final String STATUS_DONE = "DONE";
    private static final String STATUS_CANCELLED = "CANCELLED";
    /** Server không còn job (đã xoá): bỏ bản lưu trên máy. */
    private static final String STATUS_GONE = "NOT_FOUND";
    // Lý do tạm dừng server trả về (pauseReason)
    private static final String REASON_DAILY_LIMIT = "DAILY_LIMIT";
    private static final String REASON_BUDGET = "BUDGET";
    private static final String REASON_SERVER_RESTART = "SERVER_RESTART";
    /** Kết quả server từ chối vì hết quota request trong ngày (CheckInfoResponse.PRODUCT_LIMIT_IN_DAY). */
    private static final int RESULT_LIMIT_IN_DAY = com.phanduy.aliexscrap.model.response.CheckInfoResponse.PRODUCT_LIMIT_IN_DAY;
    /**
     * Tự chạy tiếp: lượt tìm dừng vì hết quota ngày (quota làm mới mỗi ngày đúng giờ gói RapidAPI của tài khoản làm mới) thì cứ mỗi 10 phút
     * thử chạy tiếp; server từ chối khi chưa có quota mới, không tốn request.
     */
    private static final long AUTO_RESUME_CHECK_MINUTES = 10;
    /** Danh sách từ khóa đang tìm (KeywordBatch, JSON trong prefs). */
    private static final String PREF_BATCH = "searchKeywordBatch";
    /** Cách xử lý lượt tìm cũ của một từ khóa: hỏi người dùng / tự chạy tiếp / luôn tạo lượt mới. */
    private static final int MODE_ASK = 0;
    private static final int MODE_CONTINUE = 1;
    private static final int MODE_FRESH = 2;
    /** Job đang chạy lúc tắt app (lưu trong prefs): mở lại thì tự chạy tiếp. */
    private static final String PREF_CLOSED_JOB = "searchClosedWhileRunningJob";
    private static final int CHOICE_CONTINUE = 0;
    private static final int CHOICE_FRESH = 1;
    private static final int CHOICE_CANCEL = 2;

    // Thư mục con trong Output Folder: kết quả Search và file sản phẩm của Fetching search data
    private static final String SEARCH_RESULTS_DIR = "SearchResults";
    private static final String SEARCH_PRODUCTS_DIR = "SearchProducts";
    /**
     * Sản phẩm quảng cáo (search type "ad"): title có thêm từ khóa ở đầu và ảnh có thể không phải ảnh chính,
     * nên ghi riêng vào Output Folder\SearchResultAd để khách xử lý sau (Fetching search data không đọc thư mục này).
     */
    private static final String SEARCH_RESULT_AD_DIR = "SearchResultAd";
    /** File search đã Fetching xong được chuyển từ SearchResults sang đây, để lần Fetching sau không chạy lại. */
    private static final String SEARCH_RESULT_FETCHED_DIR = "SearchResultFetched";

    private static final String REGION_US = "US";
    private static final String REGION_SA = "SA";

    @FXML private TextField keywordField;
    @FXML private ComboBox<String> regionCombo;
    // Bộ lọc giống web AliExpress: Delivery & service → Choice, Quality & trust → ★★★★ & up
    @FXML private CheckBox choiceCheckBox;
    @FXML private CheckBox fourStarsCheckBox;
    /** Fetching search data: không đọc cache, luôn gọi server (vẫn lưu đè cache). Mặc định tắt, không ghi nhớ. */
    @FXML private CheckBox ignoreCacheCheckBox;
    /** Bản sao của ô Ignore Cache, đọc được từ thread crawl (socket / executor) của màn hình chính. */
    private volatile boolean ignoreCacheOn;

    /**
     * Ô Ignore Cache (Configs, block Lấy thông tin chi tiết sản phẩm): áp dụng cho mọi cách lấy sản phẩm,
     * gồm nút Run, Run Local Product và chrome extension (Start / Run Extension Cache).
     */
    public boolean isIgnoreCache() {
        return ignoreCacheOn;
    }
    /** Rewrite description: thư mục chờ (khách thả file vào) và thư mục file đã viết lại xong, trong Output Folder. */
    private static final String REWRITE_INBOX_DIR = "RewriteDescription";
    /** Tạm ẩn Rewrite description (khách chưa dùng): không hiện mục này, không tự bật lại khi mở tool. */
    static final boolean REWRITE_FEATURE_ENABLED = false;
    private static final String REWRITE_DONE_DIR = "RewriteDescriptionDone";
    private static final long REWRITE_SCAN_SECONDS = 5;
    /** File sửa gần đây hơn mức này coi như đang được chép vào, để lần quét sau. */
    private static final long REWRITE_FILE_SETTLE_MS = 3000;
    /** Số sản phẩm gọi Claude Code cùng lúc. */
    private static final int REWRITE_PARALLELISM = 3;
    @FXML private CheckBox autoRewriteCheckBox;
    @FXML private Label rewriteStatusLabel;
    /** Model Claude dùng để viết lại; "Mặc định" = model mặc định của tài khoản Claude trên máy. */
    @FXML private ComboBox<String> rewriteModelCombo;
    private static final String REWRITE_MODEL_DEFAULT = "Mặc định";
    private ScheduledExecutorService rewriteWatcher;
    private volatile boolean rewriteStopRequested;
    private volatile String rewriteOutputFolder = "";
    /** File lỗi đọc / ghi → lastModified lúc lỗi: bỏ qua đến khi file thay đổi. */
    private final Map<String, Long> rewriteSkipped = new ConcurrentHashMap<>();
    @FXML private TextField outputFolderField;
    @FXML private Button browseOutputButton;
    @FXML private Button openOutputButton;
    @FXML private Button helpButton;
    @FXML private Button startStopButton;
    /** Tự chạy tiếp lượt tìm đang dừng khi có quota ngày mới / khi mở lại app. Mặc định bật, ghi nhớ. */
    @FXML private CheckBox autoResumeCheckBox;
    private volatile boolean autoResumeEnabled = true;
    private ScheduledExecutorService autoResumeTimer;
    private final SearchSessionStore sessionStore = SearchSessionStore.defaultStore();
    private volatile boolean persistErrorLogged = false;
    @FXML private Button fetchDataButton;
    @FXML private Label searchProgressLabel;   // tiến độ Search (khu vực Search)
    @FXML private Label fetchProgressLabel;    // tiến độ Fetch (khu vực Fetching Detail)
    @FXML private Label remainRequestLabel;
    @FXML private Label searchResultsCountLabel;

    private Timeline resultsCountTimeline;
    @FXML private TextArea logArea;
    @FXML private Label socketStatusLabel;

    // Các khối của phần Search, màn hình chính gắn vào các cột của nó (xem SearchProductsPanel.fxml)
    @FXML private VBox searchConfigBlock;
    @FXML private VBox searchControlBlock;
    @FXML private VBox fetchControlBlock;
    @FXML private HBox searchStatusBox;
    @FXML private VBox logsBlock;

    /** Các khối của phần Search để màn hình chính gắn vào cột Cấu hình / Điều khiển / Logs. */
    public static final class Blocks {
        public final Node config;
        public final Node searchControl;
        public final Node fetchControl;
        public final Node status;
        public final Node logs;
        public final Node ignoreCache;
        /** Ô Tự chạy tiếp: setting chung, nằm ngay dưới Disk SN. */
        public final Node autoResume;

        Blocks(Node config, Node searchControl, Node fetchControl, Node status, Node logs, Node ignoreCache,
               Node autoResume) {
            this.config = config;
            this.searchControl = searchControl;
            this.fetchControl = fetchControl;
            this.status = status;
            this.logs = logs;
            this.ignoreCache = ignoreCache;
            this.autoResume = autoResume;
        }
    }

    /** Màn hình chính nghe để khoá các block khác của Bảng điều khiển (refreshControlBlocks). */
    private Runnable busyListener;
    /** Block khác (Run Local Product, chrome extension) đang chạy: không tự chạy tiếp lượt tìm. */
    private java.util.function.BooleanSupplier otherBlockBusy = () -> false;

    public void setBusyListener(Runnable listener) {
        this.busyListener = listener;
    }

    public void setOtherBlockBusy(java.util.function.BooleanSupplier otherBlockBusy) {
        this.otherBlockBusy = otherBlockBusy;
    }

    /** Block Tìm kiếm sản phẩm đang chạy (kể cả lúc tải lại lịch sử search gần nhất). */
    public boolean isSearchBusy() {
        return running || restoring;
    }

    /** Block Lấy thông tin các sản phẩm vừa tìm kiếm đang chạy. */
    public boolean isFetchBusy() {
        return fetching;
    }

    /** Ô Tự chạy tiếp: dùng chung cho Search, Run, Run Local Product và chrome extension. */
    public boolean isAutoResumeEnabled() {
        return autoResumeEnabled;
    }

    private void notifyBusy() {
        if (busyListener != null) busyListener.run();
    }

    public Blocks blocks() {
        return new Blocks(searchConfigBlock, searchControlBlock, fetchControlBlock, searchStatusBox, logsBlock,
                ignoreCacheCheckBox, autoResumeCheckBox);
    }

    private final Preferences prefs = Preferences.userNodeForPackage(SearchProductsController.class);
    private final ApiService apiService = ApiClient.getClientNoLog().create(ApiService.class);
    private final String diskSerial = ComputerIdentifier.getDiskSerialNumber().replaceAll(" ", "-");

    private static final String SEARCH_LABEL = "Search";
    private static final String FETCH_LABEL = "Run";
    private static final String FETCH_STOP_LABEL = "Stop";

    private volatile boolean running = false;
    private volatile boolean stopRequested = false;
    /**
     * Đang tải lại lịch sử search gần nhất lúc mở màn hình: khoá mọi nút / ô nhập để không thao tác lẫn.
     * Chỉ đọc / ghi trên FX thread (luồng search báo xong qua Platform.runLater).
     */
    private boolean restoring = false;
    private Thread searchThread;

    // "Fetching search data": chạy từng file trong thư mục Kết quả search qua luồng Run Local Product (màn hình chính).
    // Không chạy cùng lúc với Search.
    private LocalFileRunner localFileRunner;
    private volatile boolean fetching = false;
    private volatile boolean fetchStopRequested = false;

    private final IntConsumer remainListener = value -> Platform.runLater(() -> {
        remainRequestLabel.setText("Còn " + value + " request trong ngày");
        if (value > 0) tryAutoResume(); // có quota trở lại: lượt tìm đang chờ quota thì chạy tiếp
    });

    /**
     * Phiên crawl hiện tại: giữ lại sau khi job PAUSED để Resume tiếp tục ghi file nối tiếp
     * (cùng tiền tố tên file, đánh số page tiếp theo, không ghi trùng id đã lưu).
     */
    static class CrawlSession {
        /** Tổng số item server có (lần tải danh sách gần nhất), -1 khi chưa biết. Không lưu lại. */
        transient int serverTotalItems = -1;
        String jobId;
        String keyword;
        File folder;
        String filePrefix;
        /** Lựa chọn thị trường trên màn hình (US / SA) và Output Folder, để lưu / mở lại phiên. */
        String regionOption;
        String outputFolder;
        String region;
        String locale;
        boolean choiceOnly;
        boolean fourStarsUp;
        String lastStatus;
        /** Lý do server tạm dừng job (DAILY_LIMIT, BUDGET...), khi lastStatus = PAUSED. */
        String pauseReason;
        /** Job đang chạy thì app bị tắt: mở lại thì tự chạy tiếp. */
        boolean closedByApp;
        /** Đã báo "chờ quota ngày mới" (tự chạy tiếp thử lại mỗi 10 phút, không ghi log lặp lại). */
        boolean waitingQuotaLogged;
        /** Tự chạy tiếp bị lỗi không phải do quota: thôi tự thử, chờ người dùng bấm Chạy tiếp. */
        boolean autoResumeBlocked;
        /**
         * Id đã có trong file của Output Folder, khi không còn bản lưu trên máy (đổi máy / cài lại): đọc lại các
         * item của server thì coi như đã ghi, không ghi trùng. Chỉ dùng ở lần quét đầu tiên.
         */
        final Set<String> preWritten = new HashSet<>();
        final Set<String> seenIds = new HashSet<>();
        // Mỗi phần tử là 1 dòng: {id, title, image, delivery, quality}
        final List<String[]> buffer = new ArrayList<>();
        int filePage = 0;
        int totalSaved = 0;
        // Sản phẩm quảng cáo: thư mục SearchResultAd. Đủ 30 id là ghi 1 file; phần lẻ ghi khi job dừng
        // (Done / Pause / Stop). Quảng cáo của sản phẩm đã có ở kết quả thường thì bỏ.
        File adFolder;
        final Set<String> seenAdIds = new HashSet<>();
        final List<String[]> adBuffer = new ArrayList<>();
        int adFilePage = 0;
        int adSaved = 0;
        int filesWritten = 0;   // số file search đã ghi thành công
        int itemCount = 0;      // số sản phẩm job đã tìm được
    }

    private volatile CrawlSession session;

    // Theo dõi socket: chỉ cho Start khi socket đã kết nối (để quản lý/đồng bộ remain request)
    // Phần Search được tạo trước màn hình chính (fx:include): phải tạo socket với địa chỉ server thật,
    // không dùng getInstance() vì nó tạo socket tới localhost và màn hình chính sẽ dùng lại socket đó
    private final SocketManager socketManager =
            SocketManager.getInstance(com.phanduy.aliexscrap.api.ApiClient.SOCKET_URL);
    private final SocketManager.SocketCallback socketCallback = new SocketManager.SocketCallback() {
        @Override public void onConnectionEstablished() {
            refreshSocketState();
            Platform.runLater(SearchProductsController.this::tryAutoResume);
        }
        @Override public void onConnectionLost() { refreshSocketState(); }
        @Override public void onReconnectAttempt(int attemptNumber) { refreshSocketState(); }
        @Override public void onReconnectFailed(String reason) { refreshSocketState(); }
        @Override public void onMessage(String message) { }
        @Override public void onError(Exception ex) { refreshSocketState(); }
    };

    @FXML
    public void initialize() {
        regionCombo.getItems().addAll(REGION_US, REGION_SA);
        String savedRegion = prefs.get("searchRegion", REGION_US);
        // Bản cũ lưu "AR" cho thị trường Ả Rập
        regionCombo.setValue("AR".equals(savedRegion) ? REGION_SA : savedRegion);
        keywordField.setText(prefs.get("searchKeyword", ""));
        outputFolderField.setText(prefs.get("searchOutputFolder", ""));
        choiceCheckBox.setSelected(prefs.getBoolean("searchChoiceOnly", false));
        fourStarsCheckBox.setSelected(prefs.getBoolean("searchFourStarsUp", false));
        searchProgressLabel.setText("");
        fetchProgressLabel.setText("");
        remainRequestLabel.setText("");
        ignoreCacheOn = ignoreCacheCheckBox.isSelected();
        ignoreCacheCheckBox.selectedProperty().addListener((obs, o, n) -> ignoreCacheOn = n);
        startStopButton.setText(SEARCH_LABEL);
        fetchDataButton.setText(FETCH_LABEL);

        socketManager.registerCallback(socketCallback);
        RemainRequestHub.getInstance().addListener(remainListener);
        updateStartButtonState();

        autoResumeEnabled = prefs.getBoolean("searchAutoResume", true);
        autoResumeCheckBox.setSelected(autoResumeEnabled);
        autoResumeCheckBox.selectedProperty().addListener((obs, o, n) -> {
            autoResumeEnabled = n;
            prefs.putBoolean("searchAutoResume", n);
            if (n) tryAutoResume();
        });
        autoResumeTimer = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "search-auto-resume");
            t.setDaemon(true);
            return t;
        });
        autoResumeTimer.scheduleWithFixedDelay(() -> Platform.runLater(this::tryAutoResume),
                AUTO_RESUME_CHECK_MINUTES, AUTO_RESUME_CHECK_MINUTES, TimeUnit.MINUTES);
        // Lượt tìm dở lần trước (tắt app, hết quota hôm qua...): mở lại để chạy tiếp
        Platform.runLater(this::restoreLastSession);
        Platform.runLater(this::logWaitingFetch);

        outputFolderField.textProperty().addListener((obs, o, n) -> refreshSearchResultsCount());
        refreshSearchResultsCount();
        resultsCountTimeline = new Timeline(new KeyFrame(Duration.seconds(RESULTS_COUNT_REFRESH_SECONDS),
                e -> refreshSearchResultsCount()));
        resultsCountTimeline.setCycleCount(Animation.INDEFINITE);
        resultsCountTimeline.play();

        rewriteStatusLabel.setText("");
        rewriteModelCombo.getItems().add(REWRITE_MODEL_DEFAULT);
        rewriteModelCombo.getItems().addAll(ClaudeCodeRewriter.MODEL_ALIASES);
        String savedModel = prefs.get("rewriteModel", "");
        rewriteModelCombo.setValue(savedModel.isEmpty() ? REWRITE_MODEL_DEFAULT : savedModel);
        rewriteModelCombo.valueProperty().addListener((obs, o, n) -> onRewriteModelChanged(o, n));
        rewriteOutputFolder = outputFolderField.getText() == null ? "" : outputFolderField.getText().trim();
        outputFolderField.textProperty().addListener((obs, o, n) -> rewriteOutputFolder = n == null ? "" : n.trim());
        // Mở tool lên tự bật lại nếu lần trước đang bật
        if (REWRITE_FEATURE_ENABLED && prefs.getBoolean("rewriteAuto", false)) {
            autoRewriteCheckBox.setSelected(true);
            startRewriteWatcher();
        }
    }

    /** File kết quả search (.xlsx, bỏ file khoá tạm ~$ của Excel) nằm ngay trong thư mục (không tính thư mục con). */
    private static File[] listSearchResultFiles(File searchFolder) {
        File[] files = searchFolder.listFiles(f -> f.isFile()
                && f.getName().toLowerCase().endsWith(".xlsx")
                && !f.getName().startsWith("~$"));
        return files == null ? new File[0] : files;
    }

    /** Số tầng thư mục con tối đa được duyệt (chặn vòng lặp do shortcut / junction trỏ ngược lên). */
    private static final int MAX_SEARCH_FOLDER_DEPTH = 8;

    /**
     * Mọi file kết quả search trong thư mục, theo thứ tự Run: file lẻ nằm ngay trong thư mục trước (theo thời gian
     * tạo, cùng lúc thì theo tên), sau đó mới tới từng thư mục con (theo tên, vd: thư mục từ khóa); trong mỗi thư mục
     * con cũng file lẻ trước rồi mới tới thư mục con của nó.
     */
    static List<File> searchResultFilesLooseFirst(File folder) {
        List<File> out = new ArrayList<>();
        collectSearchResultFiles(folder, 0, out);
        return out;
    }

    private static void collectSearchResultFiles(File folder, int depth, List<File> out) {
        if (folder == null || !folder.isDirectory() || depth > MAX_SEARCH_FOLDER_DEPTH) return;
        List<File> loose = new ArrayList<>(Arrays.asList(listSearchResultFiles(folder)));
        loose.sort(Comparator.comparingLong(File::lastModified).thenComparing(File::getName));
        out.addAll(loose);
        File[] subs = folder.listFiles(File::isDirectory);
        if (subs == null) return;
        Arrays.sort(subs, Comparator.comparing((File f) -> f.getName().toLowerCase()).thenComparing(File::getName));
        for (File sub : subs) collectSearchResultFiles(sub, depth + 1, out);
    }

    /** Tên Windows không cho đặt cho thư mục (từ khóa "con", "aux"... thì thêm "_" phía sau). */
    private static final Set<String> RESERVED_WINDOWS_NAMES = new HashSet<>(Arrays.asList(
            "con", "prn", "aux", "nul", "com1", "com2", "com3", "com4", "com5", "com6", "com7", "com8", "com9",
            "lpt1", "lpt2", "lpt3", "lpt4", "lpt5", "lpt6", "lpt7", "lpt8", "lpt9"));

    /** Thư mục riêng của một từ khóa trong SearchResults, vd: SearchResults\iphone case. */
    static File keywordFolder(File searchResultsFolder, String keyword) {
        String name = sanitizeFileName(keyword == null ? "" : keyword);
        if (RESERVED_WINDOWS_NAMES.contains(name.toLowerCase())) name = name + "_";
        return new File(searchResultsFolder, name);
    }

    /**
     * Nơi đặt file khi chuyển sang SearchResultFetched: giữ nguyên thư mục con so với SearchResults,
     * vd: SearchResults\iphone case\a.xlsx → SearchResultFetched\iphone case\a.xlsx. File lẻ thì nằm ngay trong
     * SearchResultFetched như trước.
     */
    static File fetchedTarget(File file, File searchFolder, File fetchedFolder) {
        java.nio.file.Path base = searchFolder.getAbsoluteFile().toPath().normalize();
        java.nio.file.Path path = file.getAbsoluteFile().toPath().normalize();
        java.nio.file.Path rel = path.startsWith(base) ? base.relativize(path) : path.getFileName();
        return fetchedFolder.toPath().resolve(rel).toFile();
    }

    /** Chạy trên FX thread: hiển thị số file đang có trong Output Folder\SearchResults. */
    private void refreshSearchResultsCount() {
        String outputFolder = outputFolderField.getText() == null ? "" : outputFolderField.getText().trim();
        if (outputFolder.isEmpty()) {
            searchResultsCountLabel.setText("");
            return;
        }
        File searchFolder = new File(outputFolder, SEARCH_RESULTS_DIR);
        int count = searchFolder.isDirectory() ? searchResultFilesLooseFirst(searchFolder).size() : 0;
        searchResultsCountLabel.setText("File trong " + SEARCH_RESULTS_DIR + ": " + count);
    }

    /** Màn hình chính truyền vào để Fetching search data dùng luồng Run Local Product. */
    public void setLocalFileRunner(LocalFileRunner runner) {
        this.localFileRunner = runner;
    }

    /**
     * Gọi khi đóng cửa sổ: nếu đang chạy thì huỷ job trên server (để không tiếp tục tốn quota),
     * bỏ đăng ký socket callback.
     */
    public void shutdown() {
        // Đang tìm mà tắt app: nhớ job để lần mở sau tự chạy tiếp
        CrawlSession current = session;
        if (running && current != null && current.jobId != null) prefs.put(PREF_CLOSED_JOB, current.jobId);
        if (autoResumeTimer != null) autoResumeTimer.shutdownNow();
        stopRequested = true;
        if (fetching) {
            fetchStopRequested = true;
            if (localFileRunner != null) localFileRunner.stopExternalRun();
        }
        socketManager.unregisterCallback(socketCallback);
        RemainRequestHub.getInstance().removeListener(remainListener);
        if (resultsCountTimeline != null) resultsCountTimeline.stop();
        stopRewriteWatcher();
    }

    private boolean isSocketConnected() {
        return socketManager != null && socketManager.isConnected();
    }

    private void refreshSocketState() {
        if (Platform.isFxApplicationThread()) {
            updateStartButtonState();
        } else {
            Platform.runLater(this::updateStartButtonState);
        }
    }

    /**
     * Chưa chạy: nút Search chỉ bật khi socket đã kết nối (chạy tiếp lượt tìm đang dừng cũng qua nút Search).
     * Đang chạy: nút Stop luôn bấm được (mất socket giữa chừng không chặn việc dừng).
     */
    private void updateStartButtonState() {
        if (restoring) return; // đang tải lại lịch sử: giữ khoá, mở lại ở endRestoring()
        boolean connected = isSocketConnected();
        if (!running) {
            // Search và Fetching search data không chạy cùng lúc
            startStopButton.setDisable(!connected || fetching);
        }
        if (!fetching) {
            fetchDataButton.setDisable(!connected || running);
        }
        socketStatusLabel.setText(connected ? "" : "Socket chưa kết nối - không thể Search / Fetch");
        socketStatusLabel.setVisible(!connected);
        socketStatusLabel.setManaged(!connected);
    }

    @FXML
    private void onBrowseOutputFolder() {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Select Root Search Folder");
        File current = new File(outputFolderField.getText());
        if (current.isDirectory()) {
            chooser.setInitialDirectory(current);
        }
        File selected = chooser.showDialog((Stage) browseOutputButton.getScene().getWindow());
        if (selected != null) {
            outputFolderField.setText(selected.getAbsolutePath());
            prefs.put("searchOutputFolder", selected.getAbsolutePath());
        }
    }

    /** Mở cửa sổ hướng dẫn sử dụng màn hình này (không khoá màn hình, đọc song song được). */
    @FXML
    private void onHelp() {
        com.phanduy.aliexscrap.search.SearchHelp.show(helpButton.getScene().getWindow());
    }

    @FXML
    private void onOpenOutputFolder() {
        FileOpener.openFileOrFolder(outputFolderField.getText());
    }


    @FXML
    private void onStartStop() {
        if (running) {
            stopRequested = true;
            startStopButton.setDisable(true);
            log("Đang dừng: chờ server lấy xong các trang đang dở (thường vài giây), rồi lưu nốt sản phẩm đã tìm được...");
            return;
        }
        if (fetching) {
            return;
        }
        if (!isSocketConnected()) {
            AlertUtil.showError("", "Socket chưa kết nối, chưa thể quản lý remain request. Vui lòng thử lại sau!");
            updateStartButtonState();
            return;
        }

        String keyword = keywordField.getText() == null ? "" : keywordField.getText().trim();
        if (keyword.isEmpty()) {
            AlertUtil.showError("", "Keyword is empty!");
            return;
        }
        // Nhiều từ khóa cách nhau dấu phẩy: chỉ cho chữ cái, dấu cách, dấu phẩy
        List<String> keywords = KeywordBatch.parse(keyword);
        if (keywords == null || keywords.isEmpty()) {
            AlertUtil.showError("", "Invalid Input");
            return;
        }
        String outputFolder = outputFolderField.getText() == null ? "" : outputFolderField.getText().trim();
        if (outputFolder.isEmpty()) {
            AlertUtil.showError("", "Output folder not selected!");
            return;
        }
        // Kết quả search lưu vào Output Folder\SearchResults (chưa có thì tạo)
        File folder = new File(outputFolder, SEARCH_RESULTS_DIR);
        if (!folder.isDirectory() && !folder.mkdirs()) {
            AlertUtil.showError("", "Cannot create folder " + folder.getAbsolutePath() + "!");
            return;
        }
        String regionOption = regionCombo.getValue() == null ? REGION_US : regionCombo.getValue();
        prefs.put("searchKeyword", keyword);
        prefs.put("searchRegion", regionOption);
        prefs.put("searchOutputFolder", outputFolder);
        boolean choiceOnly = choiceCheckBox.isSelected();
        boolean fourStarsUp = fourStarsCheckBox.isSelected();
        prefs.putBoolean("searchChoiceOnly", choiceOnly);
        prefs.putBoolean("searchFourStarsUp", fourStarsUp);

        launch(() -> startSearch(keywords, regionOption, choiceOnly, fourStarsUp, outputFolder));
    }

    /**
     * Chạy trên luồng search. Một từ khóa: như trước (có lượt tìm dở thì hỏi chạy tiếp). Nhiều từ khóa: tìm lần
     * lượt; danh sách này đang tìm dở (cùng thị trường, bộ lọc, Output Folder) thì hỏi chạy tiếp từ từ khóa
     * đang dở hay tìm lại cả danh sách.
     */
    private void startSearch(List<String> keywords, String regionOption, boolean choiceOnly, boolean fourStarsUp,
                             String outputFolder) {
        KeywordBatch saved = loadBatch();
        if (keywords.size() > 1 && saved != null && saved.sameAs(keywords, regionOption, choiceOnly, fourStarsUp, outputFolder)) {
            int choice = askContinueBatch(saved);
            if (choice == CHOICE_CANCEL) {
                log("Đã huỷ.");
                return;
            }
            if (choice == CHOICE_CONTINUE) {
                saved.fresh = false;
                saved.waitingStart = false;
                saveBatch(saved);
                log("Chạy tiếp danh sách " + saved.size() + " từ khóa từ \"" + saved.current() + "\" ("
                        + (saved.index + 1) + "/" + saved.size() + ")");
                runKeyword(saved, MODE_CONTINUE);
                return;
            }
            KeywordBatch b = newBatch(keywords, regionOption, choiceOnly, fourStarsUp, outputFolder);
            b.fresh = true;
            saveBatch(b);
            log("Tìm lại từ đầu danh sách " + b.size() + " từ khóa: " + b.text());
            runKeyword(b, MODE_FRESH);
            return;
        }
        KeywordBatch b = newBatch(keywords, regionOption, choiceOnly, fourStarsUp, outputFolder);
        if (b.size() > 1) {
            saveBatch(b);
            log("Tìm lần lượt " + b.size() + " từ khóa: " + b.text());
        } else {
            clearBatch();
        }
        runKeyword(b, MODE_ASK);
    }

    private static KeywordBatch newBatch(List<String> keywords, String regionOption, boolean choiceOnly,
                                         boolean fourStarsUp, String outputFolder) {
        KeywordBatch b = new KeywordBatch();
        b.keywords = new ArrayList<>(keywords);
        b.regionOption = regionOption;
        b.choiceOnly = choiceOnly;
        b.fourStarsUp = fourStarsUp;
        b.outputFolder = outputFolder;
        return b;
    }

    /**
     * Chạy trên luồng search: tìm từ khóa đang đến lượt của danh sách. {@code mode}: lượt tìm cũ của từ khóa này
     * (đang dừng / đang chạy) thì hỏi (MODE_ASK, như khi tìm một từ khóa), tự chạy tiếp (MODE_CONTINUE) hay bỏ
     * qua mà tạo lượt mới (MODE_FRESH). Xong từ khóa (server báo DONE) thì pollJob chuyển sang từ khóa sau.
     */
    private void runKeyword(KeywordBatch b, int mode) {
        String keyword = b.current();
        String regionOption = b.regionOption;
        boolean choiceOnly = b.choiceOnly;
        boolean fourStarsUp = b.fourStarsUp;
        String outputFolder = b.outputFolder;
        // "SA" = thị trường Ả Rập: region SA, locale ar_MA (giống Configs.regionMap)
        String region = REGION_SA.equals(regionOption) ? "SA" : "US";
        String locale = REGION_SA.equals(regionOption) ? "ar_MA" : "en_US";
        // Đang chờ quota để bắt đầu từ khóa này (tự thử lại mỗi 10 phút): không ghi log lặp lại mỗi lần thử
        boolean quiet = b.waitingStart;
        if (b.size() > 1 && !quiet) log("Từ khóa " + (b.index + 1) + "/" + b.size() + ": \"" + keyword + "\"");
        if (mode != MODE_FRESH) {
            // Cùng từ khóa, thị trường, bộ lọc mà còn lượt tìm đang dừng (hết quota hôm trước, tắt app...)
            Resumable previous = findResumable(keyword, regionOption, region, locale, choiceOnly, fourStarsUp, outputFolder);
            if (previous != null) {
                int choice = mode == MODE_ASK ? askContinue(previous) : CHOICE_CONTINUE;
                if (choice == CHOICE_CANCEL) {
                    log("Đã huỷ.");
                    return;
                }
                if (choice == CHOICE_CONTINUE) {
                    continueSession(previous);
                    return;
                }
                sessionStore.delete(previous.session.jobId);
            }
        }
        CrawlSession s = newSession(keyword, regionOption, region, locale, choiceOnly, fourStarsUp, outputFolder);
        session = s;
        if (!quiet) log("Bắt đầu tìm \"" + keyword + "\" (thị trường " + regionOption + filterText(s) + ")");
        RapidSearchCrawlReq startReq = RapidSearchCrawlReq.start(diskSerial, MODULE, keyword,
                region, locale, CURRENCY, MAX_REQUESTS, PARALLELISM);
        // Lọc ngay trên server lúc Search, không tốn thêm request
        startReq.fourStarsUp = fourStarsUp;
        // Rapid chỉ cho biết hàng Choice ở thị trường US. Thị trường khác: kiểm tra lúc Fetching search data
        // (sheet Config ghi "Choice only" = Yes)
        startReq.choiceOnly = choiceOnly && "US".equals(region);
        if (choiceOnly && !"US".equals(region) && !quiet) {
            log("Thị trường " + regionOption + ": Rapid không lọc được Choice lúc Search, "
                    + "tool sẽ kiểm tra Choice cho từng sản phẩm lúc Fetch.");
        }
        if (stopRequested) {
            log("Đã dừng trước khi bắt đầu tìm.");
            return;
        }
        ApiResponse<JsonElement> body = callApi("start", () -> apiService.rapidCrawlStart(startReq));
        if (b.size() > 1 && isDailyLimit(body)) {
            // Hết quota ngày lúc sang từ khóa mới: tự chạy tiếp sẽ bắt đầu từ khóa này khi có quota
            if (!b.waitingStart) {
                log("Chưa có quota request ngày mới để tìm \"" + keyword + "\"" + (autoResumeEnabled
                        ? ": tool tự thử lại mỗi " + AUTO_RESUME_CHECK_MINUTES + " phút (kể cả khi tắt app rồi mở lại)."
                        : ". Bật \"Tự chạy tiếp\", hoặc khi quota được làm mới thì " + HOW_TO_CONTINUE + "."));
            }
            b.waitingStart = true;
            saveBatch(b);
            return;
        }
        JsonObject job = jobOf(body, "start");
        if (job == null) return;
        if (b.waitingStart) {
            b.waitingStart = false;
            saveBatch(b);
            log("Đã có quota: bắt đầu tìm từ khóa " + (b.index + 1) + "/" + b.size() + " \"" + keyword + "\"");
        }
        s.jobId = str(job, "id");
        s.lastStatus = STATUS_RUNNING;
        prefs.remove(PREF_CLOSED_JOB);
        persist(s);
        int remain = body.getRemainRequest();
        if (remain >= 0) RemainRequestHub.getInstance().publish(remain);
        log("Đã bắt đầu tìm (còn " + remain + " request trong ngày)");
        pollJob(s);
    }

    /**
     * Chạy trên luồng search, khi lượt tìm {@code s} xong hẳn (DONE): là từ khóa đang tìm của danh sách thì sang
     * từ khóa sau, hết danh sách thì báo xong. Bấm Stop thì không sang.
     */
    private void nextKeyword(CrawlSession s) {
        KeywordBatch b = loadBatch();
        if (b == null || !b.isCurrent(s.keyword, s.outputFolder)) return;
        if (!b.hasNext()) {
            clearBatch();
            log("Đã tìm xong cả " + b.size() + " từ khóa: " + b.text() + ".");
            return;
        }
        b.index++;
        b.waitingStart = false;
        saveBatch(b);
        if (stopRequested) {
            log("Đã dừng. Từ khóa tiếp theo: \"" + b.current() + "\" (" + (b.index + 1) + "/" + b.size() + "). "
                    + "Muốn tìm tiếp: " + HOW_TO_CONTINUE + ".");
            return;
        }
        runKeyword(b, b.fresh ? MODE_FRESH : MODE_CONTINUE);
    }

    private KeywordBatch loadBatch() {
        return KeywordBatch.fromJson(prefs.get(PREF_BATCH, null));
    }

    private void saveBatch(KeywordBatch b) {
        prefs.put(PREF_BATCH, b.toJson());
    }

    private void clearBatch() {
        prefs.remove(PREF_BATCH);
    }

    /** Hộp thoại trên FX thread: danh sách từ khóa đang tìm dở. Chạy tiếp / Tìm lại từ đầu / Huỷ. */
    private int askContinueBatch(KeywordBatch b) {
        CompletableFuture<Integer> answer = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                ButtonType cont = new ButtonType("Chạy tiếp", ButtonBar.ButtonData.OK_DONE);
                ButtonType fresh = new ButtonType("Tìm lại từ đầu", ButtonBar.ButtonData.OTHER);
                ButtonType cancel = new ButtonType("Huỷ", ButtonBar.ButtonData.CANCEL_CLOSE);
                Alert alert = new Alert(Alert.AlertType.CONFIRMATION, "", cont, fresh, cancel);
                alert.setTitle("Search Products");
                alert.setHeaderText("Danh sách " + b.size() + " từ khóa này đang tìm dở");
                String done = b.index > 0 ? " Đã xong: " + String.join(", ", b.keywords.subList(0, b.index)) + "." : "";
                alert.setContentText("Đang ở từ khóa " + (b.index + 1) + "/" + b.size() + ": \"" + b.current() + "\"."
                        + done + "\n\n"
                        + "• Chạy tiếp: tìm tiếp \"" + b.current() + "\" từ chỗ đã dừng, rồi các từ khóa còn lại.\n"
                        + "• Tìm lại từ đầu: tìm lại cả danh sách từ \"" + b.keywords.get(0)
                        + "\", tốn lại request và có thể trùng sản phẩm đã có.");
                Optional<ButtonType> picked = alert.showAndWait();
                answer.complete(!picked.isPresent() || picked.get() == cancel ? CHOICE_CANCEL
                        : picked.get() == fresh ? CHOICE_FRESH : CHOICE_CONTINUE);
            } catch (Exception e) {
                answer.complete(CHOICE_CANCEL);
            }
        });
        return answer.join();
    }

    // ---------------------------------------------------------------------------------------------
    // Chạy tiếp lượt tìm của hôm trước / sau khi tắt app

    /** Lượt tìm có thể chạy tiếp: phiên (bản lưu trên máy, hoặc dựng lại) và trạng thái job trên server. */
    static class Resumable {
        CrawlSession session;
        String status;
        int itemCount;
    }

    private CrawlSession newSession(String keyword, String regionOption, String region, String locale,
                                    boolean choiceOnly, boolean fourStarsUp, String outputFolder) {
        CrawlSession s = new CrawlSession();
        s.choiceOnly = choiceOnly;
        s.fourStarsUp = fourStarsUp;
        s.keyword = keyword;
        s.regionOption = regionOption;
        s.outputFolder = outputFolder;
        // Mỗi từ khóa một thư mục riêng: SearchResults\{từ khóa}
        s.folder = keywordFolder(new File(outputFolder, SEARCH_RESULTS_DIR), keyword);
        s.adFolder = new File(outputFolder, SEARCH_RESULT_AD_DIR);
        s.filePrefix = sanitizeFileName(keyword) + "_" + new SimpleDateFormat("yyyyMMddHHmmss").format(new Date());
        // Ghi vào sheet Config của file kết quả để Fetching search data lấy đúng thị trường
        s.region = region;
        s.locale = locale;
        return s;
    }

    /**
     * Hỏi server lượt tìm đang dừng / đang chạy của tài khoản (kể cả tìm trên máy khác). Có bản lưu trên máy thì
     * dùng (ghi tiếp page cũ, không trùng id); không có thì dựng lại từ các file đã có trong Output Folder.
     * Server cũ (chưa có API) / mất mạng: chỉ dùng bản lưu trên máy.
     */
    private Resumable findResumable(String keyword, String regionOption, String region, String locale,
                                    boolean choiceOnly, boolean fourStarsUp, String outputFolder) {
        boolean serverAnswered = false;
        JsonObject job = null;
        try {
            Response<ApiResponse<JsonElement>> response = apiService.rapidCrawlFind(RapidSearchCrawlReq.find(diskSerial,
                    MODULE, keyword, region, fourStarsUp, choiceOnly && "US".equals(region))).execute();
            ApiResponse<JsonElement> body = response.body();
            if (body != null && body.status == 200) {
                serverAnswered = true;
                JsonElement data = body.getData();
                if (data != null && data.isJsonObject() && str(data.getAsJsonObject(), "id") != null) {
                    job = data.getAsJsonObject();
                }
            }
        } catch (Exception ignore) {
            // không hỏi được server: dùng bản lưu trên máy
        }
        Resumable r = new Resumable();
        if (job != null) {
            String jobId = str(job, "id");
            SavedSearchSession saved = sessionStore.load(jobId);
            if (saved != null && sameFolder(saved.outputFolder, outputFolder)) {
                r.session = fromSaved(saved);
            } else {
                r.session = newSession(keyword, regionOption, region, locale, choiceOnly, fourStarsUp, outputFolder);
                r.session.jobId = jobId;
                log("Đang đọc các file kết quả search đã có để không ghi trùng sản phẩm...");
                r.session.preWritten.addAll(idsInOutputFolder(outputFolder));
            }
            r.status = str(job, "status");
            r.itemCount = num(job, "itemCount");
            r.session.lastStatus = r.status;
            r.session.pauseReason = str(job, "pauseReason");
            return r;
        }
        if (serverAnswered) return null;
        for (SavedSearchSession saved : sessionStore.loadAll()) {
            if (saved.keyword == null || !saved.keyword.trim().equalsIgnoreCase(keyword.trim())) continue;
            if (!region.equalsIgnoreCase(saved.region) || saved.choiceOnly != choiceOnly
                    || saved.fourStarsUp != fourStarsUp || !sameFolder(saved.outputFolder, outputFolder)) continue;
            r.session = fromSaved(saved);
            r.status = saved.lastStatus;
            r.itemCount = saved.itemCount;
            return r;
        }
        return null;
    }

    private static boolean sameFolder(String a, String b) {
        if (a == null || b == null) return false;
        return new File(a).getAbsoluteFile().equals(new File(b).getAbsoluteFile());
    }

    /** Hộp thoại trên FX thread, chờ người dùng chọn: Chạy tiếp / Tìm lại từ đầu / Huỷ. */
    private int askContinue(Resumable r) {
        CompletableFuture<Integer> answer = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                ButtonType cont = new ButtonType("Chạy tiếp", ButtonBar.ButtonData.OK_DONE);
                ButtonType fresh = new ButtonType("Tìm lại từ đầu", ButtonBar.ButtonData.OTHER);
                ButtonType cancel = new ButtonType("Huỷ", ButtonBar.ButtonData.CANCEL_CLOSE);
                Alert alert = new Alert(Alert.AlertType.CONFIRMATION, "", cont, fresh, cancel);
                alert.setTitle("Search Products");
                alert.setHeaderText("Từ khóa \"" + r.session.keyword + "\" có lượt tìm chưa xong");
                String state = STATUS_RUNNING.equals(r.status) ? "vẫn đang chạy trên server"
                        : statusText(r.status).toLowerCase() + reasonText(r.session.pauseReason);
                alert.setContentText("Lượt trước đã tìm được " + r.itemCount + " sản phẩm"
                        + (r.session.filesWritten > 0 ? ", đã ghi " + r.session.filesWritten + " file" : "")
                        + " (" + state + ").\n\n"
                        + "• Chạy tiếp: tìm thêm từ chỗ đã dừng, không ghi lại sản phẩm đã có.\n"
                        + "• Tìm lại từ đầu: tạo lượt tìm mới, tốn lại request và có thể trùng sản phẩm đã có.");
                Optional<ButtonType> picked = alert.showAndWait();
                answer.complete(!picked.isPresent() || picked.get() == cancel ? CHOICE_CANCEL
                        : picked.get() == fresh ? CHOICE_FRESH : CHOICE_CONTINUE);
            } catch (Exception e) {
                answer.complete(CHOICE_CANCEL);
            }
        });
        return answer.join();
    }

    private static String reasonText(String pauseReason) {
        if (REASON_DAILY_LIMIT.equals(pauseReason)) return ": hết quota request trong ngày";
        if (REASON_BUDGET.equals(pauseReason)) return ": dùng hết số request tối đa của lượt tìm";
        if (REASON_SERVER_RESTART.equals(pauseReason)) return ": server khởi động lại";
        return "";
    }

    /** Chạy trên luồng search: chạy tiếp lượt đã chọn. */
    private void continueSession(Resumable r) {
        CrawlSession s = r.session;
        session = s;
        if (STATUS_RUNNING.equals(r.status)) {
            log("Lượt tìm \"" + s.keyword + "\" vẫn đang chạy trên server: tiếp tục theo dõi và ghi file.");
            pollJob(s);
            return;
        }
        log("Chạy tiếp lượt tìm \"" + s.keyword + "\" (đã có " + r.itemCount + " sản phẩm)");
        catchUp(s);
        doResume(s, false);
    }

    /** Lấy nốt sản phẩm server đã tìm được mà chưa có trong file (vd: job còn chạy sau khi tắt app), lưu lại. */
    private void catchUp(CrawlSession s) {
        ensureFolder(s);
        sweepAllItems(s);
        flushRemainder(s);
        s.preWritten.clear();
        persist(s);
    }

    private static void ensureFolder(CrawlSession s) {
        if (s.folder != null && !s.folder.isDirectory()) s.folder.mkdirs();
    }

    /**
     * Chạy trên luồng search: gọi resume rồi theo dõi. Server từ chối vì chưa có quota ngày mới thì chỉ báo
     * (một lần) và chờ lần thử sau; lỗi khác khi tự chạy tiếp thì thôi tự thử.
     */
    private void doResume(CrawlSession s, boolean auto) {
        if (stopRequested) {
            // Bấm Stop lúc đang đọc lại kết quả cũ: không chạy tiếp (không tốn request)
            log("Đã dừng, không chạy tiếp \"" + s.keyword + "\".");
            return;
        }
        ApiResponse<JsonElement> body = callApi("resume",
                () -> apiService.rapidCrawlResume(RapidSearchCrawlReq.resume(s.jobId, diskSerial, MODULE,
                        MAX_REQUESTS, PARALLELISM)));
        if (isDailyLimit(body)) {
            if (!s.waitingQuotaLogged) {
                s.waitingQuotaLogged = true;
                log("Chưa có quota request ngày mới" + (autoResumeEnabled
                        ? ": tool tự thử chạy tiếp mỗi " + AUTO_RESUME_CHECK_MINUTES + " phút (kể cả khi tắt app rồi mở lại)."
                        : ". Bật \"Tự chạy tiếp\", hoặc khi quota được làm mới thì " + HOW_TO_CONTINUE + "."));
            }
            if (STATUS_PAUSED.equals(s.lastStatus)) s.pauseReason = REASON_DAILY_LIMIT;
            persist(s);
            return;
        }
        if (jobOf(body, "resume") == null) {
            if (auto) {
                s.autoResumeBlocked = true;
                log("Không tự chạy tiếp được. Muốn thử lại: " + HOW_TO_CONTINUE + ".");
            }
            return;
        }
        if (auto) log("Tự chạy tiếp \"" + s.keyword + "\"");
        s.waitingQuotaLogged = false;
        s.autoResumeBlocked = false;
        s.closedByApp = false;
        prefs.remove(PREF_CLOSED_JOB);
        s.lastStatus = STATUS_RUNNING;
        s.pauseReason = null;
        persist(s);
        pollJob(s);
    }

    private static boolean isDailyLimit(ApiResponse<JsonElement> body) {
        if (body == null || body.getData() == null || !body.getData().isJsonObject()) return false;
        JsonElement code = body.getData().getAsJsonObject().get("resultCode");
        try {
            return code != null && !code.isJsonNull() && code.getAsInt() == RESULT_LIMIT_IN_DAY;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Lượt tìm này có được tự chạy tiếp không: dừng vì hết quota ngày / hết request của lượt / server restart,
     * hoặc app bị tắt khi đang chạy. Bấm Stop thì không tự chạy tiếp.
     */
    static boolean shouldAutoResume(CrawlSession s) {
        if (STATUS_CANCELLED.equals(s.lastStatus)) return s.closedByApp;
        if (!STATUS_PAUSED.equals(s.lastStatus)) return false;
        return s.closedByApp || REASON_DAILY_LIMIT.equals(s.pauseReason) || REASON_BUDGET.equals(s.pauseReason)
                || REASON_SERVER_RESTART.equals(s.pauseReason);
    }

    /** FX thread: đủ điều kiện thì tự chạy tiếp (mỗi 10 phút, khi có quota trở lại, khi socket kết nối, khi mở app). */
    private void tryAutoResume() {
        // Lượt tìm trước, rồi tới Run (lấy thông tin sản phẩm) đang chờ quota; mỗi lúc chỉ một block chạy
        if (!trySearchAutoResume()) tryFetchAutoResume();
    }

    /** @return true nếu đã chạy tiếp lượt tìm (hoặc danh sách từ khóa) */
    private boolean trySearchAutoResume() {
        KeywordBatch b = loadBatch();
        if (b != null && b.waitingStart && autoResumeEnabled && !running && !fetching && !otherBlockBusy.getAsBoolean()
                && isSocketConnected()) {
            // Danh sách từ khóa chờ quota để bắt đầu từ khóa tiếp theo (server từ chối thì không tốn request)
            launch(() -> runKeyword(b, b.fresh ? MODE_FRESH : MODE_CONTINUE));
            return true;
        }
        CrawlSession s = session;
        if (!autoResumeEnabled || running || fetching || s == null || s.jobId == null || s.autoResumeBlocked) return false;
        // Block khác đang chạy: đợi lần kiểm tra sau (mỗi 10 phút), mỗi lúc chỉ một block chạy
        if (otherBlockBusy.getAsBoolean()) return false;
        if (!isSocketConnected() || !shouldAutoResume(s)) return false;
        launch(() -> doResume(s, true));
        return true;
    }

    /** FX thread, lúc mở màn hình: mở lại lượt tìm dở gần nhất (lấy nốt sản phẩm chưa ghi, rồi tự chạy tiếp nếu được). */
    private void restoreLastSession() {
        if (running || fetching || session != null) return;
        KeywordBatch batch = loadBatch();
        if (batch != null && batch.waitingStart) {
            // Đã xong từ khóa trước, chờ quota ngày mới để bắt đầu từ khóa này
            keywordField.setText(batch.text());
            if (batch.regionOption != null) regionCombo.setValue(batch.regionOption);
            choiceCheckBox.setSelected(batch.choiceOnly);
            fourStarsCheckBox.setSelected(batch.fourStarsUp);
            if (batch.outputFolder != null) outputFolderField.setText(batch.outputFolder);
            log("Đã tải lại lịch sử search gần nhất: danh sách " + batch.size() + " từ khóa (" + batch.text()
                    + "), đang chờ quota ngày mới để tìm từ khóa " + (batch.index + 1) + "/" + batch.size() + " \""
                    + batch.current() + "\"." + (autoResumeEnabled ? " Tool sẽ tự bắt đầu khi có quota."
                    : " Muốn tìm tiếp: " + HOW_TO_CONTINUE + "."));
            updateStartButtonState();
            tryAutoResume();
            return;
        }
        List<SavedSearchSession> saved = sessionStore.loadAll();
        if (saved.isEmpty()) return;
        CrawlSession s = fromSaved(saved.get(0));
        s.closedByApp = s.jobId.equals(prefs.get(PREF_CLOSED_JOB, ""));
        session = s;
        showSessionInForm(s);
        log(restoredIntro(s));
        if (batch != null && batch.isCurrent(s.keyword, s.outputFolder) && batch.size() > 1) {
            log("Từ khóa này là từ khóa " + (batch.index + 1) + "/" + batch.size() + " trong danh sách: " + batch.text()
                    + ". Xong từ khóa này tool sẽ tìm tiếp các từ khóa sau.");
        }
        if (isStoppedAndSaved(s)) {
            // Đã dừng và đã ghi hết sản phẩm: chỉ hiện lại (bấm Search để chạy tiếp), không theo dõi / tải lại gì
            log(restoredNextStep(s));
            updateStartButtonState();
            tryAutoResume();
            return;
        }
        restoring = true;
        applyRestoreLock();
        launch(() -> {
            log(restoredNextStep(s));
            // Đang chạy: theo dõi tiếp; đã dừng: lấy nốt sản phẩm chưa ghi rồi báo trạng thái
            pollJob(s);
        }, () -> {
            endRestoring();
            tryAutoResume();
        });
    }

    /** Dòng log đầu tiên khi mở màn hình: nói rõ đây là lịch sử search gần nhất được tải lại. */
    static String restoredIntro(CrawlSession s) {
        return "Đã tải lại lịch sử search gần nhất: từ khóa \"" + s.keyword + "\" (thị trường "
                + (s.regionOption != null ? s.regionOption : s.region) + filterText(s) + "), tìm được "
                + s.itemCount + " sản phẩm, đã ghi " + s.totalSaved + " id vào " + s.filesWritten + " file.";
    }

    /** Dòng log thứ hai: tool sẽ làm gì với lượt tìm vừa tải lại. */
    static String restoredNextStep(CrawlSession s) {
        if (isStoppedAndSaved(s)) {
            return "Lượt tìm này đang dừng, tool KHÔNG tự tìm tiếp. Muốn tìm thêm: " + HOW_TO_CONTINUE + "."
                    + " Muốn tìm từ khóa khác: sửa từ khóa / bộ lọc rồi bấm Search.";
        }
        if (s.closedByApp || STATUS_RUNNING.equals(s.lastStatus)) {
            return "Lần trước app bị tắt khi lượt tìm này đang chạy: đang kiểm tra trên server để theo dõi tiếp"
                    + " và ghi các sản phẩm còn thiếu vào file.";
        }
        int missing = Math.max(0, s.itemCount - itemsRead(s));
        return "Lượt tìm này đang dừng nhưng còn " + missing + " sản phẩm chưa ghi vào file: đang lấy nốt từ server"
                + " (không tốn request, không tìm thêm).";
    }

    /**
     * Lượt tìm đã dừng (PAUSED / bấm Stop) trong lúc app còn mở và đã đọc đủ mọi sản phẩm server tìm được:
     * mở app không cần hỏi server hay quét lại. Tắt app khi đang chạy, hoặc còn sản phẩm chưa đọc
     * (vd: lần quét trước lỗi mạng) thì vẫn theo dõi / quét lại như cũ.
     */
    static boolean isStoppedAndSaved(CrawlSession s) {
        boolean stopped = STATUS_PAUSED.equals(s.lastStatus) || STATUS_CANCELLED.equals(s.lastStatus);
        return stopped && !s.closedByApp && itemsRead(s) >= s.itemCount;
    }

    private void showSessionInForm(CrawlSession s) {
        KeywordBatch b = loadBatch();
        keywordField.setText(b != null && b.isCurrent(s.keyword, s.outputFolder) ? b.text() : s.keyword);
        if (s.regionOption != null) regionCombo.setValue(s.regionOption);
        choiceCheckBox.setSelected(s.choiceOnly);
        fourStarsCheckBox.setSelected(s.fourStarsUp);
        if (s.outputFolder != null && !s.outputFolder.isEmpty()) outputFolderField.setText(s.outputFolder);
        updateSearchProgress(s);
    }

    /** Lưu tiến độ xuống đĩa (để tắt app rồi mở lại vẫn chạy tiếp). Lỗi chỉ báo một lần. */
    private void persist(CrawlSession s) {
        if (s == null || s.jobId == null) return;
        try {
            sessionStore.save(toSaved(s));
        } catch (Exception e) {
            if (!persistErrorLogged) {
                persistErrorLogged = true;
                log("Không lưu được tiến độ lượt tìm (tắt app sẽ không chạy tiếp được): " + e.getMessage());
            }
        }
    }

    static SavedSearchSession toSaved(CrawlSession s) {
        SavedSearchSession d = new SavedSearchSession();
        d.jobId = s.jobId;
        d.keyword = s.keyword;
        d.regionOption = s.regionOption;
        d.region = s.region;
        d.locale = s.locale;
        d.choiceOnly = s.choiceOnly;
        d.fourStarsUp = s.fourStarsUp;
        d.outputFolder = s.outputFolder;
        d.filePrefix = s.filePrefix;
        d.lastStatus = s.lastStatus;
        d.pauseReason = s.pauseReason;
        d.seenIds = new ArrayList<>(s.seenIds);
        d.seenAdIds = new ArrayList<>(s.seenAdIds);
        d.buffer = new ArrayList<>(s.buffer);
        d.adBuffer = new ArrayList<>(s.adBuffer);
        d.filePage = s.filePage;
        d.totalSaved = s.totalSaved;
        d.adFilePage = s.adFilePage;
        d.adSaved = s.adSaved;
        d.filesWritten = s.filesWritten;
        d.itemCount = s.itemCount;
        return d;
    }

    static CrawlSession fromSaved(SavedSearchSession d) {
        CrawlSession s = new CrawlSession();
        s.jobId = d.jobId;
        s.keyword = d.keyword;
        s.region = d.region;
        s.regionOption = d.regionOption != null ? d.regionOption : ("SA".equals(d.region) ? REGION_SA : REGION_US);
        s.locale = d.locale;
        s.choiceOnly = d.choiceOnly;
        s.fourStarsUp = d.fourStarsUp;
        s.outputFolder = d.outputFolder;
        s.folder = keywordFolder(new File(d.outputFolder, SEARCH_RESULTS_DIR), d.keyword);
        s.adFolder = new File(d.outputFolder, SEARCH_RESULT_AD_DIR);
        s.filePrefix = d.filePrefix;
        s.lastStatus = d.lastStatus;
        s.pauseReason = d.pauseReason;
        s.seenIds.addAll(d.seenIds);
        s.seenAdIds.addAll(d.seenAdIds);
        s.buffer.addAll(d.buffer);
        s.adBuffer.addAll(d.adBuffer);
        s.filePage = d.filePage;
        s.totalSaved = d.totalSaved;
        s.adFilePage = d.adFilePage;
        s.adSaved = d.adSaved;
        s.filesWritten = d.filesWritten;
        s.itemCount = d.itemCount;
        return s;
    }

    /** Id đã có trong các file kết quả search (SearchResults, SearchResultFetched, SearchResultAd) của Output Folder. */
    static Set<String> idsInOutputFolder(String outputFolder) {
        Set<String> ids = new HashSet<>();
        for (String sub : new String[]{SEARCH_RESULTS_DIR, SEARCH_RESULT_FETCHED_DIR, SEARCH_RESULT_AD_DIR}) {
            File dir = new File(outputFolder, sub);
            if (!dir.isDirectory()) continue;
            for (File f : searchResultFilesLooseFirst(dir)) {
                try {
                    for (ProductPage page : ExcelReader.readProductIdsFromExcel(f.getAbsolutePath())) {
                        ids.addAll(page.getIds());
                    }
                } catch (Exception ignore) {
                    // file không đúng định dạng: bỏ qua
                }
            }
        }
        return ids;
    }

    /**
     * Fetching search data: với từng file .xlsx trong thư mục Kết quả search, chạy luồng Run Local Product của
     * màn hình chính (file có id + title + image → getProduct/v3, chỉ có id → v2), xuất vào thư mục Output sản phẩm.
     * Chạy lần lượt từng file; bấm lại nút để dừng.
     */
    @FXML
    private void onFetchSearchData() {
        if (fetching) {
            fetchStopRequested = true;
            fetchDataButton.setDisable(true);
            log("Đang dừng Fetch...");
            if (localFileRunner != null) localFileRunner.stopExternalRun();
            return;
        }
        if (running) return;
        if (localFileRunner == null) {
            AlertUtil.showError("", "Không kết nối được với màn hình chính, hãy mở lại app!");
            return;
        }
        if (!isSocketConnected()) {
            AlertUtil.showError("", "Socket chưa kết nối, chưa thể quản lý remain request. Vui lòng thử lại sau!");
            updateStartButtonState();
            return;
        }
        String outputFolder = outputFolderField.getText() == null ? "" : outputFolderField.getText().trim();
        if (outputFolder.isEmpty()) {
            AlertUtil.showError("", "Output folder not selected!");
            return;
        }
        // Run đang chờ quota của cùng thư mục: chạy tiếp với cache của ngày đã chạy (sản phẩm đã lấy không tốn request lại)
        FetchResumeStore.SearchFetch waiting = FetchResumeStore.loadSearchFetch();
        String cacheDate = waiting != null && sameFolder(waiting.outputFolder, outputFolder) && waiting.cacheDate != null
                ? waiting.cacheDate : FetchResumeStore.today();
        String error = startFetch(outputFolder, ignoreCacheCheckBox.isSelected(), cacheDate, false);
        if (error != null) {
            AlertUtil.showError("", error);
        }
    }

    /**
     * Bắt đầu Run: đọc file kết quả từ Output Folder\SearchResults, lưu sản phẩm vào Output Folder\SearchProducts.
     * auto: tự chạy tiếp sau khi hết quota (không hiện popup). FX thread.
     * @return null nếu đã bắt đầu, ngược lại là lý do không chạy được
     */
    private String startFetch(String outputFolder, boolean ignoreCache, String cacheDate, boolean auto) {
        File searchFolder = new File(outputFolder, SEARCH_RESULTS_DIR);
        // File lẻ ngay trong SearchResults chạy trước, rồi mới tới các thư mục con (thư mục từ khóa)
        List<File> files = searchResultFilesLooseFirst(searchFolder);
        if (files.isEmpty()) {
            if (auto) {
                // Không còn file nào chưa chạy: lượt chờ quota coi như xong
                FetchResumeStore.clearSearchFetch();
                log("Run đang chờ quota: không còn file nào trong " + searchFolder.getAbsolutePath() + ", thôi chạy tiếp.");
                return null;
            }
            return !searchFolder.isDirectory()
                    ? "Chưa có thư mục " + searchFolder.getAbsolutePath() + " (hãy Search trước)!"
                    : "Không có file .xlsx nào trong " + searchFolder.getAbsolutePath() + " (kể cả các thư mục con)!";
        }
        File productFolder = new File(outputFolder, SEARCH_PRODUCTS_DIR);
        if (!auto) prefs.put("searchOutputFolder", outputFolder);

        // Màn hình chính đặt thư mục xuất = SearchProducts (Configs.updateDataPath tự tạo nếu chưa có)
        String error = localFileRunner.beginExternalRun(productFolder.getAbsolutePath());
        if (error != null) {
            return error;
        }
        fetchResumeError = null;
        if (auto) {
            log("Có quota: tự chạy tiếp Run (lấy thông tin các sản phẩm vừa tìm kiếm), " + files.size()
                    + " file còn trong " + SEARCH_RESULTS_DIR + ".");
        }
        setFetchingUi(true);
        fetchStopRequested = false;

        Thread thread = new Thread(() -> {
            try {
                runFetch(files, outputFolder, productFolder, ignoreCache, cacheDate);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log("Fetch bị ngắt.");
            } catch (Exception e) {
                log("Lỗi Fetch: " + e.getMessage());
                e.printStackTrace();
            } finally {
                Platform.runLater(() -> {
                    localFileRunner.endExternalRun();
                    setFetchingUi(false);
                });
            }
        }, "search-fetch-data");
        thread.setDaemon(true);
        thread.start();
        return null;
    }

    /** Lý do lần tự chạy tiếp Run trước không chạy được (chỉ ghi log một lần). */
    private String fetchResumeError;

    /**
     * FX thread: Run dừng vì hết quota đang chờ, có quota trở lại và không block nào chạy thì tự chạy tiếp các file
     * còn trong SearchResults (cùng cache của ngày đã chạy).
     */
    private void tryFetchAutoResume() {
        FetchResumeStore.SearchFetch waiting = FetchResumeStore.loadSearchFetch();
        if (waiting == null || !autoResumeEnabled || running || fetching || restoring || localFileRunner == null) return;
        if (otherBlockBusy.getAsBoolean() || !isSocketConnected()) return;
        if (localFileRunner.isQuotaLimited() || RemainRequestHub.getInstance().get() <= 0) return;
        String error = startFetch(waiting.outputFolder, waiting.ignoreCache, waiting.cacheDate, true);
        if (error != null && !error.equals(fetchResumeError)) {
            fetchResumeError = error;
            log("Có quota nhưng chưa tự chạy tiếp được Run: " + error + " Tool sẽ thử lại sau "
                    + AUTO_RESUME_CHECK_MINUTES + " phút.");
        }
    }

    /** Mở app: báo Run đang chờ quota (lượt dừng vì hết quota trước khi tắt app). */
    private void logWaitingFetch() {
        FetchResumeStore.SearchFetch waiting = FetchResumeStore.loadSearchFetch();
        if (waiting == null) return;
        log("Run (lấy thông tin các sản phẩm vừa tìm kiếm) đã dừng vì hết quota, đang chờ quota để chạy tiếp các file còn trong "
                + new File(waiting.outputFolder, SEARCH_RESULTS_DIR).getAbsolutePath() + "."
                + (autoResumeEnabled ? " Tool sẽ tự chạy tiếp khi có quota." : " Bật ô Tự chạy tiếp, hoặc khi có quota thì bấm Run."));
    }

    /** Chạy trên background thread. */
    private void runFetch(List<File> files, String outputFolder, File productFolder, boolean ignoreCache,
                          String cacheDate) throws InterruptedException {
        int[] fileTotals = new int[files.size()];
        int totalProducts = 0;
        for (int i = 0; i < files.size(); i++) {
            fileTotals[i] = Math.max(0, localFileRunner.countProducts(files.get(i)));
            totalProducts += fileTotals[i];
        }
        log("Fetch: " + files.size() + " file, " + totalProducts + " sản phẩm → "
                + productFolder.getAbsolutePath());
        log(ignoreCacheText(ignoreCache));

        AtomicInteger success = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();
        final int total = totalProducts;
        File fetchedFolder = new File(productFolder.getParentFile(), SEARCH_RESULT_FETCHED_DIR);
        File searchFolder = new File(productFolder.getParentFile(), SEARCH_RESULTS_DIR);
        int filesDone = 0;
        String endNote = null;

        for (int i = 0; i < files.size(); i++) {
            if (fetchStopRequested) {
                endNote = "Đã dừng";
                break;
            }
            if (RemainRequestHub.getInstance().get() == 0 || localFileRunner.isQuotaLimited()) {
                endNote = QUOTA_END_NOTE;
                break;
            }
            File file = files.get(i);
            final int fileIndex = i + 1;
            AtomicInteger fileSuccess = new AtomicInteger();
            AtomicInteger fileFailed = new AtomicInteger();
            updateFetchProgress(fileIndex, files.size(), success.get(), failed.get(), total);
            log("File " + fileIndex + "/" + files.size() + ": " + file.getName() + " (" + fileTotals[i] + " sản phẩm)");

            String result = localFileRunner.runFileBlocking(file, ignoreCache, cacheDate, (productId, ok, error) -> {
                if (ok) {
                    success.incrementAndGet();
                    fileSuccess.incrementAndGet();
                } else {
                    failed.incrementAndGet();
                    fileFailed.incrementAndGet();
                    // Ghi rõ sản phẩm lỗi và nguyên nhân
                    log("  ✗ Lỗi sản phẩm " + productId + " (" + file.getName() + "): "
                            + (StringUtils.isEmpty(error) ? "không rõ nguyên nhân" : error));
                }
                updateFetchProgress(fileIndex, files.size(), success.get(), failed.get(), total);
            });
            boolean quotaEmpty = RemainRequestHub.getInstance().get() == 0 || localFileRunner.isQuotaLimited();
            String keepReason = keepInSearchResultsReason(result, fetchStopRequested, fileSuccess.get(),
                    fileFailed.get(), fileTotals[i], quotaEmpty);
            if (result == null && keepReason == null) {
                filesDone++;
                log("  → xong: thành công " + fileSuccess.get() + "/" + fileTotals[i]
                        + (fileFailed.get() > 0 ? ", lỗi " + fileFailed.get() : ""));
                moveToFetched(file, searchFolder, fetchedFolder);
            } else if (result == null) {
                log("  → giữ file trong " + SEARCH_RESULTS_DIR + " (" + keepReason + ", lần Fetch sau sẽ chạy lại)"
                        + ": thành công " + fileSuccess.get() + "/" + fileTotals[i]
                        + (fileFailed.get() > 0 ? ", lỗi " + fileFailed.get() : ""));
                if (fetchStopRequested) {
                    endNote = "Đã dừng";
                    break;
                }
                if (quotaEmpty) {
                    endNote = QUOTA_END_NOTE;
                    break;
                }
            } else {
                // Hết quota thì các trang đang chạy bị dừng: file giữ lại trong SearchResults để chạy tiếp
                boolean quotaStop = quotaEmpty && !fetchStopRequested;
                log("  → " + (quotaStop ? "hết quota request giữa chừng, giữ file trong " + SEARCH_RESULTS_DIR : result)
                        + " (thành công " + fileSuccess.get() + "/" + fileTotals[i] + ")");
                if (fetchStopRequested) {
                    endNote = "Đã dừng";
                    break;
                }
                if (quotaStop) {
                    endNote = QUOTA_END_NOTE;
                    break;
                }
                if ("đã dừng".equals(result)) {
                    endNote = "Đã dừng";
                    break;
                }
            }
        }
        updateFetchProgress(Math.min(files.size(), filesDone), files.size(), success.get(), failed.get(), total);
        log((endNote == null ? "Hoàn tất" : endNote) + " Fetch: " + filesDone + "/" + files.size()
                + " file, thành công " + success.get() + "/" + total + " sản phẩm"
                + (failed.get() > 0 ? ", lỗi " + failed.get() : ""));
        if (QUOTA_END_NOTE.equals(endNote)) {
            // Chờ có quota: chạy tiếp các file còn trong SearchResults, dùng lại cache của ngày đã chạy
            FetchResumeStore.SearchFetch waiting = new FetchResumeStore.SearchFetch();
            waiting.outputFolder = outputFolder;
            waiting.ignoreCache = ignoreCache;
            waiting.cacheDate = cacheDate;
            FetchResumeStore.saveSearchFetch(waiting);
            log(autoResumeEnabled
                    ? "→ Tool sẽ tự chạy tiếp Run khi có quota (kiểm tra mỗi " + AUTO_RESUME_CHECK_MINUTES
                    + " phút, kể cả khi tắt app rồi mở lại); sản phẩm đã lấy dùng lại cache, không tốn request lại."
                    : "→ Bật ô Tự chạy tiếp để tool tự chạy tiếp khi có quota, hoặc khi có quota thì bấm Run.");
        } else {
            FetchResumeStore.clearSearchFetch();
        }
    }

    private static final String QUOTA_END_NOTE = "Dừng: đã hết quota request trong ngày.";

    /**
     * Chuyển file search đã Fetching xong sang SearchResultFetched (cùng thư mục Output). File nằm trong thư mục con
     * (vd: thư mục từ khóa) thì tạo thư mục cùng tên trong SearchResultFetched trước rồi mới chuyển vào; thư mục con
     * bên SearchResults không còn gì thì xoá đi cho gọn.
     */
    private void moveToFetched(File file, File searchFolder, File fetchedFolder) {
        File target = fetchedTarget(file, searchFolder, fetchedFolder);
        File targetDir = target.getParentFile();
        String shownDir = SEARCH_RESULT_FETCHED_DIR + (targetDir.equals(fetchedFolder) ? ""
                : File.separator + fetchedFolder.toPath().relativize(targetDir.toPath()));
        try {
            java.nio.file.Files.createDirectories(targetDir.toPath());
            java.nio.file.Files.move(file.toPath(), target.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            log("  → đã chuyển " + file.getName() + " sang " + shownDir);
        } catch (IOException e) {
            log("  → không chuyển được " + file.getName() + " sang " + shownDir + ": " + e
                    + " (file đang mở trong Excel?). Lần Fetching sau sẽ chạy lại file này.");
            return;
        }
        removeEmptyFolders(file.getParentFile(), searchFolder);
    }

    /** Xoá thư mục con đã trống của SearchResults (từ dưới lên), không bao giờ xoá chính SearchResults. */
    static void removeEmptyFolders(File dir, File searchFolder) {
        java.nio.file.Path base = searchFolder.getAbsoluteFile().toPath().normalize();
        File current = dir;
        while (current != null) {
            java.nio.file.Path p = current.getAbsoluteFile().toPath().normalize();
            if (!p.startsWith(base) || p.equals(base)) return;
            String[] left = current.list();
            if (left == null || left.length > 0) return;
            try {
                java.nio.file.Files.delete(p); // chỉ xoá được thư mục trống
            } catch (IOException e) {
                return;
            }
            current = current.getParentFile();
        }
    }

    /** Dòng log cấu hình Ignore Cache lúc bấm Fetch (luôn ghi, bật hay tắt). */
    static String ignoreCacheText(boolean ignoreCache) {
        return ignoreCache
                ? "Ignore Cache: BẬT - gọi server cho mọi sản phẩm (tốn request), kết quả lấy được ghi đè cache"
                : "Ignore Cache: TẮT - sản phẩm đã có trong cache thì dùng cache (không tốn request)";
    }

    /**
     * File trong SearchResults chỉ được chuyển sang SearchResultFetched khi Fetch thật sự duyệt hết mọi id trong
     * file. Trả lý do giữ lại file (null = chuyển được):
     * bấm Dừng Fetch, còn id chưa chạy tới, hết quota giữa chừng (các id lỗi có thể chỉ vì hết quota),
     * hoặc chưa lấy được sản phẩm nào.
     */
    static String keepInSearchResultsReason(String result, boolean stopRequested, int success, int failed,
                                            int total, boolean quotaEmpty) {
        if (result != null) return result;
        if (stopRequested) return "đã bấm Stop";
        if (success + failed < total) return "còn " + (total - success - failed) + " sản phẩm chưa chạy tới";
        if (quotaEmpty) return "hết quota request giữa chừng";
        if (success == 0) return "chưa lấy được sản phẩm nào";
        return null;
    }

    private void updateFetchProgress(int fileIndex, int fileCount, int success, int failed, int total) {
        // 2 dòng cạnh nút Run: "File 100/137" / "Thành công: 1000/2000 | Lỗi: 10"
        String text = "File " + fileIndex + "/" + fileCount
                + "\nThành công: " + success + "/" + total + " | Lỗi: " + failed;
        Platform.runLater(() -> fetchProgressLabel.setText(text));
    }

    private void setFetchingUi(boolean isFetching) {
        fetching = isFetching;
        fetchDataButton.setText(isFetching ? FETCH_STOP_LABEL : FETCH_LABEL);
        fetchDataButton.setDisable(false);
        updateStartButtonState(); // khoá / mở Search, Chạy tiếp
        keywordField.setDisable(isFetching);
        regionCombo.setDisable(isFetching);
        choiceCheckBox.setDisable(isFetching);
        fourStarsCheckBox.setDisable(isFetching);
        ignoreCacheCheckBox.setDisable(isFetching);
        outputFolderField.setDisable(isFetching);
        browseOutputButton.setDisable(isFetching);
        notifyBusy();
    }

    private void launch(Runnable work) {
        launch(work, null);
    }

    /** {@code thenOnFx}: chạy trên FX thread sau khi xong (đã bỏ trạng thái đang chạy). */
    private void launch(Runnable work, Runnable thenOnFx) {
        setRunningUi(true);
        stopRequested = false;
        searchThread = new Thread(() -> {
            try {
                work.run();
            } catch (Exception e) {
                log("Lỗi: " + e.getMessage());
                e.printStackTrace();
            } finally {
                Platform.runLater(() -> {
                    setRunningUi(false);
                    if (thenOnFx != null) thenOnFx.run();
                });
            }
        }, "search-products");
        searchThread.setDaemon(true);
        searchThread.start();
    }

    private void setRunningUi(boolean isRunning) {
        running = isRunning;
        startStopButton.setText(isRunning ? "Stop" : SEARCH_LABEL);
        startStopButton.setDisable(false);
        updateStartButtonState(); // hết chạy mà socket đang mất thì khoá Start; ẩn/hiện Resume
        keywordField.setDisable(isRunning);
        regionCombo.setDisable(isRunning);
        choiceCheckBox.setDisable(isRunning);
        fourStarsCheckBox.setDisable(isRunning);
        outputFolderField.setDisable(isRunning);
        browseOutputButton.setDisable(isRunning);
        if (restoring) applyRestoreLock();
        notifyBusy();
    }

    /** Khoá hết nút và ô nhập trong lúc tải lại lịch sử search gần nhất. */
    private void applyRestoreLock() {
        startStopButton.setText("Đang tải...");
        for (javafx.scene.control.Control c : new javafx.scene.control.Control[]{keywordField, regionCombo,
                choiceCheckBox, fourStarsCheckBox, outputFolderField, browseOutputButton, openOutputButton,
                startStopButton, fetchDataButton, ignoreCacheCheckBox, autoResumeCheckBox}) {
            if (c != null) c.setDisable(true);
        }
        notifyBusy();
    }

    /** FX thread: tải xong lịch sử (hoặc job vẫn đang chạy trên server): trả các nút về đúng trạng thái. */
    private void endRestoring() {
        if (!restoring) return;
        restoring = false;
        openOutputButton.setDisable(false);
        autoResumeCheckBox.setDisable(false);
        ignoreCacheCheckBox.setDisable(fetching);
        setRunningUi(running); // đặt lại ô nhập, nút Search/Stop, Fetch
    }

    /**
     * Chạy trên background thread: poll status mỗi ~4 giây, lấy dần items đã ổn định và ghi file mỗi 60 id.
     * Khi job dừng (DONE / PAUSED / CANCELLED) thì quét lại toàn bộ items để không sót, ghi nốt phần còn lại.
     * Bấm Stop → gọi cancel (giữ lại sản phẩm đã lấy).
     */
    private void pollJob(CrawlSession s) {
        ensureFolder(s);
        int statusFails = 0;
        boolean cancelSent = false;
        long cancelSentAt = 0;
        String status = null;
        String message = null;
        String pauseReason = null;
        int lastItemCount = -1;
        int lastRequestsUsed = -1;

        while (true) {
            if (stopRequested && !cancelSent) {
                cancelSent = true;
                cancelSentAt = System.currentTimeMillis();
                ApiResponse<JsonElement> cancel = callApi("cancel",
                        () -> apiService.rapidCrawlCancel(RapidSearchCrawlReq.job(s.jobId)));
                if (cancel != null && cancel.status != 200) {
                    log("Lỗi khi dừng: " + toVietnamese(errorOf(cancel)));
                }
                showSearchPhase(s, "Đang chờ server dừng...");
            }

            ApiResponse<JsonElement> body = callApi("status",
                    () -> apiService.rapidCrawlStatus(RapidSearchCrawlReq.job(s.jobId)));
            JsonObject job = body != null && body.status == 200 && body.getData() != null && body.getData().isJsonObject()
                    ? body.getData().getAsJsonObject() : null;
            if (job == null) {
                if (body != null && errorOf(body).contains("job not found")) {
                    log("Lượt tìm này không còn trên server.");
                    status = STATUS_GONE;
                    break;
                }
                if (body != null) log("Lỗi khi lấy tiến độ: " + toVietnamese(errorOf(body)));
                if (++statusFails >= MAX_STATUS_FAILS) {
                    log("Không lấy được tiến độ sau " + MAX_STATUS_FAILS + " lần thử, dừng theo dõi.");
                    break;
                }
            } else {
                statusFails = 0;
                status = str(job, "status");
                // Job vẫn chạy trên server (tắt app khi đang chạy): mở khoá ngay để bấm Stop được
                if (STATUS_RUNNING.equals(status)) Platform.runLater(this::endRestoring);
                message = str(job, "message");
                pauseReason = str(job, "pauseReason");
                int itemCount = num(job, "itemCount");
                int requestsUsed = num(job, "requestsUsed");
                if (job.has("remainRequest") && !job.get("remainRequest").isJsonNull()) {
                    RemainRequestHub.getInstance().publish(num(job, "remainRequest"));
                }
                if (itemCount != lastItemCount || requestsUsed != lastRequestsUsed) {
                    lastItemCount = itemCount;
                    lastRequestsUsed = requestsUsed;
                    String progress = statusText(status) + " | Sản phẩm: " + itemCount
                            + " | Request đã dùng: " + requestsUsed
                            + " | Trang đã quét: " + num(job, "pagesFetched")
                            + " | Nhóm tìm kiếm đã xong: " + num(job, "slicesDone")
                            + (s.fourStarsUp || s.choiceOnly ? " | Bỏ qua do bộ lọc: " + num(job, "filteredOut") : "");
                    s.itemCount = itemCount;
                    updateSearchProgress(s);
                    log(progress); // chi tiết chỉ ghi log
                }

                // Có sản phẩm mới thì tải về ngay (đủ 60 id là ghi file)
                if (STATUS_RUNNING.equals(status) && !stopRequested && itemCount > itemsRead(s)) {
                    fetchNewItems(s);
                }
                if (!STATUS_RUNNING.equals(status)) break;
            }
            if (cancelSent && System.currentTimeMillis() - cancelSentAt >= STOP_WAIT_LIMIT_MS) {
                log("Server chưa dừng xong sau " + STOP_WAIT_LIMIT_MS / 1000 + " giây, thôi theo dõi."
                        + " Muốn lấy nốt: " + HOW_TO_CONTINUE + ".");
                break;
            }
            // Chưa gửi cancel: bấm Stop thì dậy ngay để gửi. Đã gửi: chờ đều 1 giây giữa các lần hỏi status.
            if (!sleepPoll(cancelSent ? STOP_POLL_INTERVAL_MS : POLL_INTERVAL_MS, !cancelSent)) {
                // bị interrupt: coi như Stop
                stopRequested = true;
            }
        }

        // Job đã dừng: tải nốt items (không tốn quota Rapid) để lấy hết, bỏ trùng theo itemId
        if (STATUS_DONE.equals(status) || STATUS_PAUSED.equals(status) || STATUS_CANCELLED.equals(status)) {
            if (cancelSent) {
                log("Server đã dừng sau " + Math.max(1, (System.currentTimeMillis() - cancelSentAt) / 1000)
                        + " giây. Đang tải nốt sản phẩm và ghi file...");
            }
            sweepAllItems(s);
        }
        flushRemainder(s);
        s.lastStatus = status;
        s.pauseReason = STATUS_PAUSED.equals(status) ? pauseReason : null;
        if (STATUS_DONE.equals(status) || STATUS_GONE.equals(status)) {
            sessionStore.delete(s.jobId);
        } else {
            persist(s);
        }

        String summary = "đã lưu " + s.totalSaved + " id, " + s.filePage + " file"
                + (s.adSaved > 0 ? "; " + s.adSaved + " sản phẩm quảng cáo, " + s.adFilePage + " file trong "
                    + SEARCH_RESULT_AD_DIR : "");
        if (STATUS_DONE.equals(status)) {
            log("Hoàn tất: " + summary + ". Đã lấy hết sản phẩm có thể tìm được cho từ khóa này.");
            nextKeyword(s);
        } else if (STATUS_PAUSED.equals(status)) {
            log("Tạm dừng: " + toVietnamese(message) + " (" + summary + ")");
            if (autoResumeEnabled && shouldAutoResume(s)) {
                s.waitingQuotaLogged = REASON_DAILY_LIMIT.equals(s.pauseReason);
                log("→ Tool sẽ tự chạy tiếp" + (s.waitingQuotaLogged ? " khi quota được làm mới" : "")
                        + " (kể cả khi tắt app rồi mở lại). Muốn chạy ngay: " + HOW_TO_CONTINUE + ".");
            } else {
                log("→ Muốn tìm thêm: " + HOW_TO_CONTINUE + ". Nếu hết quota request trong ngày thì đợi quota được làm mới.");
            }
        } else if (STATUS_CANCELLED.equals(status)) {
            log("Đã dừng: " + summary);
            log("→ Muốn tìm tiếp từ chỗ đã dừng: " + HOW_TO_CONTINUE + ".");
        } else {
            log("Kết thúc (" + statusText(status) + "): " + summary);
        }
    }

    /** Lấy 1 trang items, đưa id mới vào buffer (đủ 60 thì ghi file). Trả totalPages, hoặc -1 nếu lỗi. */
    private int fetchItemsPage(CrawlSession s, int page, int pageSize) {
        ApiResponse<JsonElement> body = callApi("items",
                () -> apiService.rapidCrawlItems(RapidSearchCrawlReq.items(s.jobId, page, pageSize)));
        if (body == null || body.status != 200 || body.getData() == null || !body.getData().isJsonObject()) {
            if (body != null) log("Lỗi khi tải danh sách sản phẩm (trang " + page + "): " + toVietnamese(errorOf(body)));
            return -1;
        }
        JsonObject data = body.getData().getAsJsonObject();
        JsonArray items = data.has("items") && data.get("items").isJsonArray() ? data.getAsJsonArray("items") : new JsonArray();
        for (JsonElement item : items) {
            if (!item.isJsonObject()) continue;
            JsonObject obj = item.getAsJsonObject();
            String rawId = str(obj, "itemId");
            if (rawId != null) {
                final String id = rawId.trim();
                if (id.isEmpty()) continue;
                acceptItem(s, id, obj);
            }
        }
        writeFullChunks(s);
        writeFullAdChunks(s);
        persist(s);
        if (data.has("totalItems") && !data.get("totalItems").isJsonNull()) s.serverTotalItems = num(data, "totalItems");
        return num(data, "totalPages");
    }

    /**
     * Đưa 1 item server trả về vào đúng chỗ: kết quả thường vào buffer (file SearchResults), quảng cáo vào
     * adBuffer (file SearchResultAd). Bỏ trùng theo id. Quảng cáo của sản phẩm đã có kết quả thường thì bỏ;
     * sản phẩm gặp ở dạng quảng cáo trước rồi mới có kết quả thường thì chuyển sang file thường.
     */
    static void acceptItem(CrawlSession s, String id, JsonObject obj) {
        if (s.preWritten.contains(id)) {
            // đã có trong file (dựng lại phiên từ file): chỉ đánh dấu đã đọc, không ghi lại
            if (isAd(obj)) {
                if (!s.seenIds.contains(id)) s.seenAdIds.add(id);
            } else {
                s.seenIds.add(id);
            }
            return;
        }
        String[] row = new String[]{id, nullToEmpty(str(obj, "title")), normalizeImageUrl(str(obj, "image")),
                deliveryOf(obj), qualityOf(obj)};
        if (isAd(obj)) {
            if (!s.seenIds.contains(id) && s.seenAdIds.add(id)) s.adBuffer.add(row);
        } else if (s.seenIds.add(id)) {
            s.buffer.add(row);
            if (s.seenAdIds.contains(id)) s.adBuffer.removeIf(r -> r[0].equals(id));
        }
    }

    /**
     * Đọc các item mới trong lúc job chạy: bắt đầu từ trang chứa vị trí (số id đã có − ITEMS_TAIL_MARGIN)
     * đến trang cuối. Đọc lại phần đuôi để không sót item bị chèn lệch thứ tự; trùng thì bỏ qua theo itemId.
     */
    private void fetchNewItems(CrawlSession s) {
        int page = Math.max(0, itemsRead(s) - ITEMS_TAIL_MARGIN) / ITEMS_PAGE_SIZE;
        while (!stopRequested) {
            int totalPages = fetchItemsPage(s, page, ITEMS_PAGE_SIZE);
            if (totalPages < 0) break;
            page++;
            if (page >= totalPages) break;
        }
    }

    /**
     * Số item server đã trả mà client đã đọc: mỗi item server là kết quả thường (seenIds) hoặc quảng cáo
     * lần đầu gặp (seenAdIds); server không lưu quảng cáo của sản phẩm đã có kết quả thường.
     */
    static int itemsRead(CrawlSession s) {
        return s.seenIds.size() + s.seenAdIds.size();
    }

    /** Item là sản phẩm quảng cáo (server đánh dấu "ad": true). */
    private static boolean isAd(JsonObject item) {
        JsonElement ad = item.get("ad");
        try {
            return ad != null && ad.isJsonPrimitive() && ad.getAsBoolean();
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Job đã dừng (server không thêm item nữa): tải nốt phần đuôi, từ trước vị trí đã đọc ITEMS_TAIL_MARGIN item.
     * Đã đọc đủ số item server có thì xong; còn thiếu (item bị chèn lệch thứ tự xa hơn) mới đọc lại toàn bộ.
     * Đọc lại toàn bộ tốn ~1,5 giây mỗi 200 sản phẩm (4.000 sản phẩm ≈ 30 giây) nên chỉ làm khi cần, có báo log.
     */
    private void sweepAllItems(CrawlSession s) {
        int before = itemsRead(s);
        s.serverTotalItems = -1;
        int firstPage = Math.max(0, before - ITEMS_TAIL_MARGIN) / SWEEP_PAGE_SIZE;
        showSearchPhase(s, "Đang tải nốt sản phẩm còn lại...");
        boolean ok = readItemPages(s, firstPage, null);
        int total = s.serverTotalItems;
        if (ok && firstPage > 0 && total > itemsRead(s)) {
            int pages = (total + SWEEP_PAGE_SIZE - 1) / SWEEP_PAGE_SIZE;
            log("Còn thiếu " + (total - itemsRead(s)) + " sản phẩm so với server: đang kiểm tra lại toàn bộ " + total
                    + " sản phẩm (" + pages + " lượt tải, khoảng " + Math.max(1, pages * 3 / 2) + " giây), vui lòng chờ...");
            readItemPages(s, 0, "Đang kiểm tra lại");
        }
        int added = itemsRead(s) - before;
        if (added > 0) {
            log("Đã tải nốt " + added + " id còn lại");
        }
        updateSearchProgress(s);
    }

    /** Đọc từ trang {@code firstPage} đến hết; {@code phase} khác null thì hiện "phase: trang x/y" cạnh nút Search. */
    private boolean readItemPages(CrawlSession s, int firstPage, String phase) {
        int page = firstPage;
        int totalPages;
        do {
            if (phase != null && s.serverTotalItems > 0) {
                int pages = (s.serverTotalItems + SWEEP_PAGE_SIZE - 1) / SWEEP_PAGE_SIZE;
                showSearchPhase(s, phase + ": " + (page + 1) + "/" + pages);
            }
            totalPages = fetchItemsPage(s, page, SWEEP_PAGE_SIZE);
            page++;
        } while (totalPages >= 0 && page < totalPages);
        return totalPages >= 0;
    }

    /** Dòng 2 cạnh nút Search khi đang chờ / đang tải nốt (dòng 1 vẫn là số tìm được). */
    private void showSearchPhase(CrawlSession s, String phase) {
        String text = "Tìm được: " + s.itemCount + "\n" + phase;
        Platform.runLater(() -> searchProgressLabel.setText(text));
    }

    private void writeFullChunks(CrawlSession s) {
        while (s.buffer.size() >= IDS_PER_FILE) {
            List<String[]> chunk = new ArrayList<>(s.buffer.subList(0, IDS_PER_FILE));
            s.buffer.subList(0, IDS_PER_FILE).clear();
            saveChunk(s, chunk, "");
        }
    }

    /** Đủ AD_IDS_PER_FILE quảng cáo thì ghi ngay 1 file SearchResultAd (không chờ job dừng). */
    private void writeFullAdChunks(CrawlSession s) {
        s.adBuffer.removeIf(r -> s.seenIds.contains(r[0]));
        if (s.adBuffer.size() >= AD_IDS_PER_FILE) writeAds(s, true);
    }

    /** Phần còn lại (< 60 id): vẫn ghi ra file cuối để không mất dữ liệu. */
    private void flushRemainder(CrawlSession s) {
        if (!s.buffer.isEmpty()) {
            List<String[]> chunk = new ArrayList<>(s.buffer);
            s.buffer.clear();
            saveChunk(s, chunk, " (file cuối)");
        }
        flushAds(s);
        persist(s);
    }

    /** Khi job dừng: ghi nốt các sản phẩm quảng cáo còn giữ (dưới 30 id thì vẫn ghi 1 file cuối). */
    private void flushAds(CrawlSession s) {
        s.adBuffer.removeIf(r -> s.seenIds.contains(r[0]));
        writeAds(s, false);
    }

    /**
     * Ghi sản phẩm quảng cáo đang giữ ra Output Folder\SearchResultAd, AD_IDS_PER_FILE id mỗi file (cùng định
     * dạng file SearchResults). {@code fullOnly}: chỉ ghi các file đủ 30 id, phần lẻ giữ lại chờ thêm.
     */
    private void writeAds(CrawlSession s, boolean fullOnly) {
        if (s.adBuffer.isEmpty()) return;
        if (!s.adFolder.isDirectory() && !s.adFolder.mkdirs()) {
            log("Không tạo được thư mục " + s.adFolder.getAbsolutePath() + ": chưa ghi " + s.adBuffer.size()
                    + " sản phẩm quảng cáo (sẽ thử lại sau)");
            return;
        }
        while (!s.adBuffer.isEmpty() && (!fullOnly || s.adBuffer.size() >= AD_IDS_PER_FILE)) {
            List<String[]> chunk = new ArrayList<>(s.adBuffer.subList(0, Math.min(AD_IDS_PER_FILE, s.adBuffer.size())));
            s.adFilePage++;
            String prefix = s.filePrefix + "_ad";
            try {
                s.adSaved += writeIdsFile(s.adFolder, prefix, s.adFilePage, chunk, s.region, s.locale,
                        s.choiceOnly, s.fourStarsUp);
                s.adBuffer.subList(0, chunk.size()).clear();
                log("Quảng cáo page " + s.adFilePage + ": đã lưu " + chunk.size() + " id → " + SEARCH_RESULT_AD_DIR
                        + "\\" + prefix + "_page" + s.adFilePage + ".xlsx (tổng " + s.adSaved + ")");
            } catch (IOException e) {
                s.adFilePage--;
                log("Lỗi ghi file quảng cáo: " + e.getMessage() + " (sẽ thử lại sau)");
                return;
            }
        }
        updateSearchProgress(s);
    }

    /** Dòng trạng thái của Search: chỉ số sản phẩm đã tìm được và số file đã ghi (chi tiết xem log). */
    private void updateSearchProgress(CrawlSession s) {
        // 2 dòng cạnh nút Search: "Tìm được: 48" / "Đã ghi: 1 file | Quảng cáo 5"
        String text = "Tìm được: " + s.itemCount
                + "\nĐã ghi: " + s.filesWritten + " file | Quảng cáo " + (s.adSaved + s.adBuffer.size());
        Platform.runLater(() -> searchProgressLabel.setText(text));
    }

    private void saveChunk(CrawlSession s, List<String[]> chunk, String note) {
        s.filePage++;
        try {
            s.totalSaved += writeIdsFile(s.folder, s.filePrefix, s.filePage, chunk, s.region, s.locale,
                    s.choiceOnly, s.fourStarsUp);
            s.filesWritten++;
            updateSearchProgress(s);
            log("Page " + s.filePage + ": đã lưu " + chunk.size() + " id" + note + " → " + SEARCH_RESULTS_DIR
                    + File.separator + s.folder.getName() + File.separator + s.filePrefix + "_page"
                    + s.filePage + ".xlsx (tổng " + s.totalSaved + ")");
        } catch (IOException e) {
            log("Lỗi ghi file page " + s.filePage + ": " + e.getMessage());
        }
    }

    /** Ngủ giữa các lần poll, thoát sớm khi bấm Stop. Trả false nếu bị interrupt. */
    /**
     * Chờ {@code millis} giữa 2 lần hỏi status. {@code wakeOnStop}: bấm Stop thì dậy ngay (để gửi cancel).
     * Bị interrupt: trả false và KHÔNG đặt lại cờ interrupt, vì vòng poll vẫn chạy tiếp tới khi job dừng:
     * giữ cờ thì mọi lần sleep sau ném lỗi ngay và vòng poll gọi status liên tục.
     */
    private boolean sleepPoll(long millis, boolean wakeOnStop) {
        long end = System.currentTimeMillis() + millis;
        while (System.currentTimeMillis() < end) {
            if (wakeOnStop && stopRequested) return true;
            try {
                Thread.sleep(Math.min(200, Math.max(1, end - System.currentTimeMillis())));
            } catch (InterruptedException e) {
                return false;
            }
        }
        return true;
    }

    /**
     * Kiểm tra response của start/resume: phải là job có id. Bị từ chối (serial / hết quota ngày: data là
     * BaseResModel) hoặc 400 (vd: "too many crawl jobs running") thì ghi log và trả null.
     */
    private JsonObject jobOf(ApiResponse<JsonElement> body, String what) {
        if (body == null) return null;
        JsonObject data = body.getData() != null && body.getData().isJsonObject() ? body.getData().getAsJsonObject() : null;
        if (body.status != 200 || data == null || str(data, "id") == null) {
            String msg = errorOf(body);
            if (data != null && data.has("resultCode")) {
                msg += " (resultCode " + data.get("resultCode").getAsString() + ")";
            }
            log(("start".equals(what) ? "Không bắt đầu được: " : "Không chạy tiếp được: ") + toVietnamese(msg));
            return null;
        }
        return data;
    }

    private static String filterText(CrawlSession s) {
        if (!s.choiceOnly && !s.fourStarsUp) return "";
        List<String> filters = new ArrayList<>();
        if (s.choiceOnly) filters.add("Choice");
        if (s.fourStarsUp) filters.add("★★★★ & up");
        return ", lọc: " + String.join(" + ", filters);
    }

    /** Đổi các message tiếng Anh của server (crawl) sang câu dễ hiểu cho người dùng. */
    private static String toVietnamese(String message) {
        if (StringUtils.isEmpty(message)) return "";
        if (message.contains("Request budget used up")) return "đã dùng hết số request tối đa đã đặt";
        if (message.contains("Daily request limit") || message.contains("Quá hạn request trong 1 ngày"))
            return "đã hết quota request trong ngày";
        if (message.contains("too many crawl jobs")) return "server đang bận (đã đủ số lượt tìm chạy cùng lúc), vui lòng thử lại sau ít phút";
        if (message.contains("Rapid key rejected"))
            return "Rapid key của tài khoản bị RapidAPI từ chối (key sai, hết hạn hoặc chưa đăng ký gói AliExpress DataHub). "
                    + "Vui lòng liên hệ admin kiểm tra key. Chi tiết: " + message;
        if (message.contains("empty/failed pages in a row")) return "bị lỗi hoặc không có kết quả nhiều lần liên tiếp (" + message + ")";
        if (message.contains("Server restarted")) return "server vừa khởi động lại";
        if (message.contains("No more results")) return "đã lấy hết kết quả có thể cho từ khóa này";
        if (message.contains("nothing left to crawl")) return "từ khóa này không còn gì để tìm thêm";
        if (message.contains("only PAUSED jobs can be resumed")) return "lượt tìm này không ở trạng thái tạm dừng nên không chạy tiếp được";
        if (message.contains("job not found")) return "không tìm thấy lượt tìm trên server";
        if (message.contains("Rapid key not found")) return "tài khoản chưa được cấu hình Rapid key";
        if (message.contains("Choice filter is only available")) return "bộ lọc Choice lúc Search chỉ dùng được cho thị trường US";
        return message;
    }

    private static String statusText(String status) {
        if (STATUS_RUNNING.equals(status)) return "Đang chạy";
        if (STATUS_PAUSED.equals(status)) return "Tạm dừng";
        if (STATUS_DONE.equals(status)) return "Hoàn tất";
        if (STATUS_CANCELLED.equals(status)) return "Đã dừng";
        return status == null ? "" : status;
    }

    private static String errorOf(ApiResponse<JsonElement> body) {
        return !StringUtils.isEmpty(body.getMessage()) ? body.getMessage()
                : (body.error != null ? body.error : "status " + body.status);
    }

    private static String str(JsonObject obj, String key) {
        JsonElement el = obj.get(key);
        return el == null || el.isJsonNull() ? null : el.getAsString();
    }

    private static int num(JsonObject obj, String key) {
        JsonElement el = obj.get(key);
        try {
            return el == null || el.isJsonNull() ? 0 : el.getAsInt();
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * Gọi API, retry khi lỗi mạng. Trả null nếu không lấy được response (đã ghi log).
     */
    private ApiResponse<JsonElement> callApi(String what, Supplier<Call<ApiResponse<JsonElement>>> call) {
        for (int attempt = 1; attempt <= MAX_RETRY; attempt++) {
            try {
                Response<ApiResponse<JsonElement>> response = call.get().execute();
                if (response.body() != null) {
                    return response.body(); // kể cả 503 (lỗi cập nhật quota) vẫn có body
                }
                String err = "";
                try {
                    if (response.errorBody() != null) err = response.errorBody().string();
                } catch (IOException ignore) { }
                log("Lỗi HTTP " + response.code() + " khi gọi " + what + (err.isEmpty() ? "" : ": " + err));
                return null;
            } catch (IOException e) {
                log("Lỗi mạng khi gọi " + what + " (lần " + attempt + "/" + MAX_RETRY + "): " + e.getMessage());
                if (attempt < MAX_RETRY) {
                    try {
                        Thread.sleep(3000);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        return null;
                    }
                }
            }
        }
        return null;
    }

    /**
     * Ghi file .xlsx: Sheet1, dòng 1 là tiêu đề ProductIds | Title | Image | Delivery | Quality, mỗi sản phẩm một dòng.
     * Mọi ô đều kiểu String + định dạng Text ("@") để Excel không đổi id 16 chữ số thành dạng 3.25681E+15.
     */
    private int writeIdsFile(File folder, String filePrefix, int filePage, List<String[]> rows,
                             String region, String locale, boolean choiceOnly,
                             boolean fourStarsUp) throws IOException {
        // Thư mục từ khóa bị xoá giữa chừng (vd: đã Run hết file và tool dọn thư mục trống): tạo lại
        if (!folder.isDirectory()) folder.mkdirs();
        File file = new File(folder, filePrefix + "_page" + filePage + ".xlsx");
        String[] headers = {"ProductIds", "Title", "Image", "Delivery", "Quality"};
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             FileOutputStream out = new FileOutputStream(file)) {
            Sheet sheet = workbook.createSheet("Sheet1");
            CellStyle textStyle = workbook.createCellStyle();
            textStyle.setDataFormat(workbook.createDataFormat().getFormat("@"));

            Row header = sheet.createRow(0);
            for (int c = 0; c < headers.length; c++) {
                sheet.setDefaultColumnStyle(c, textStyle);
                header.createCell(c).setCellValue(headers[c]);
            }
            int rowIndex = 1;
            for (String[] values : rows) {
                Row row = sheet.createRow(rowIndex++);
                for (int c = 0; c < headers.length; c++) {
                    Cell cell = row.createCell(c);
                    cell.setCellStyle(textStyle);
                    // Excel giới hạn 32.767 ký tự mỗi ô
                    String v = values[c] == null ? "" : values[c];
                    cell.setCellValue(v.length() > 32767 ? v.substring(0, 32767) : v); // CellType.STRING
                }
            }
            sheet.setColumnWidth(0, 22 * 256);
            sheet.setColumnWidth(1, 60 * 256);
            sheet.setColumnWidth(2, 60 * 256);
            sheet.setColumnWidth(3, 12 * 256);
            sheet.setColumnWidth(4, 10 * 256);

            // Sheet Config (Region | Language | Choice only | 4 stars & up) để Run Local Product / Fetching search data
            // dùng đúng thị trường và bộ lọc Choice. "4 stars & up" chỉ để biết (đã lọc lúc Search).
            Sheet config = workbook.createSheet("Config");
            Row configHeader = config.createRow(0);
            configHeader.createCell(0).setCellValue("Region");
            configHeader.createCell(1).setCellValue("Language");
            configHeader.createCell(2).setCellValue("Choice only");
            configHeader.createCell(3).setCellValue("4 stars & up");
            Row configValue = config.createRow(1);
            configValue.createCell(0).setCellValue(region == null ? "US" : region);
            configValue.createCell(1).setCellValue(locale == null ? "en_US" : locale);
            configValue.createCell(2).setCellValue(choiceOnly ? "Yes" : "No");
            configValue.createCell(3).setCellValue(fourStarsUp ? "Yes" : "No");
            workbook.write(out);
        }
        return rows.size();
    }

    /** Cột Delivery: "Choice" khi server biết là hàng Choice, còn lại để trống. */
    private static String deliveryOf(JsonObject item) {
        JsonElement choice = item.get("choice");
        return choice != null && choice.isJsonPrimitive() && choice.getAsBoolean() ? "Choice" : "";
    }

    /** Cột Quality: số sao đánh giá (vd 4.6), trống khi sản phẩm chưa có đánh giá. */
    private static String qualityOf(JsonObject item) {
        JsonElement rate = item.get("averageStarRate");
        if (rate == null || !rate.isJsonPrimitive()) return "";
        try {
            return new java.math.BigDecimal(rate.getAsString()).stripTrailingZeros().toPlainString();
        } catch (NumberFormatException e) {
            return "";
        }
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    /** Link ảnh từ AliExpress đôi khi thiếu scheme ("//ae01.alicdn.com/...") → thêm https: để mở được. */
    private static String normalizeImageUrl(String url) {
        String u = nullToEmpty(url);
        return u.startsWith("//") ? "https:" + u : u;
    }

    /** Bỏ ký tự không hợp lệ trong tên file Windows. */
    private static String sanitizeFileName(String name) {
        String cleaned = name.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        return cleaned.isEmpty() ? "search" : cleaned;
    }

    // ---------------------------------------------------------------------------------------------
    // Rewrite description: theo dõi Output Folder\RewriteDescription, viết lại description bằng Claude Code
    // của khách, xong thì chuyển file sang Output Folder\RewriteDescriptionDone.

    @FXML
    private void onToggleAutoRewrite() {
        boolean on = autoRewriteCheckBox.isSelected();
        prefs.putBoolean("rewriteAuto", on);
        if (on) {
            startRewriteWatcher();
        } else {
            stopRewriteWatcher();
            log("Rewrite description: tắt");
        }
    }

    private void startRewriteWatcher() {
        if (rewriteWatcher != null) return;
        rewriteStopRequested = false;
        rewriteSkipped.clear();
        setRewriteStatus("Đang kiểm tra Claude Code...");
        ScheduledExecutorService watcher = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "rewrite-description");
            t.setDaemon(true);
            return t;
        });
        rewriteWatcher = watcher;
        watcher.execute(() -> {
            String version;
            try {
                version = ClaudeCodeRewriter.installedVersion();
            } catch (InterruptedException e) {
                return;
            }
            if (version == null) {
                log("Rewrite description: không tìm thấy Claude Code trên máy (lệnh claude). "
                        + "Hãy cài Claude Code, đăng nhập tài khoản Claude, rồi bật lại.");
                disableAutoRewrite("Chưa cài Claude Code");
                return;
            }
            log("Rewrite description: bật (" + version + "), theo dõi thư mục " + REWRITE_INBOX_DIR);
            setRewriteStatus("Đang theo dõi " + REWRITE_INBOX_DIR + " (" + version + ")");
            try {
                watcher.scheduleWithFixedDelay(this::scanRewriteInbox, 0, REWRITE_SCAN_SECONDS, TimeUnit.SECONDS);
            } catch (java.util.concurrent.RejectedExecutionException ignored) {
                // đã tắt trong lúc kiểm tra
            }
        });
    }

    private void stopRewriteWatcher() {
        rewriteStopRequested = true;
        ScheduledExecutorService watcher = rewriteWatcher;
        rewriteWatcher = null;
        if (watcher != null) watcher.shutdownNow(); // ngắt cả lần gọi Claude đang chạy (file vẫn ở thư mục chờ)
        setRewriteStatus("");
    }

    /** Tắt hẳn (bỏ tick) khi Claude Code không dùng được, để không gọi lỗi liên tục. */
    private void disableAutoRewrite(String status) {
        Platform.runLater(() -> {
            autoRewriteCheckBox.setSelected(false);
            prefs.putBoolean("rewriteAuto", false);
            stopRewriteWatcher();
            setRewriteStatus(status);
        });
    }

    /** Chạy trên thread theo dõi: xử lý lần lượt các file .xlsx trong thư mục chờ. */
    private void scanRewriteInbox() {
        try {
            String output = rewriteOutputFolder;
            if (output.isEmpty() || rewriteStopRequested) return;
            File inbox = new File(output, REWRITE_INBOX_DIR);
            File done = new File(output, REWRITE_DONE_DIR);
            if (!inbox.isDirectory() && !inbox.mkdirs()) return;
            File[] files = inbox.listFiles(f -> f.isFile()
                    && f.getName().toLowerCase().endsWith(".xlsx")
                    && !f.getName().startsWith("~$"));
            if (files == null || files.length == 0) return;
            Arrays.sort(files, Comparator.comparingLong(File::lastModified).thenComparing(File::getName));

            DescriptionFileProcessor processor = null;
            for (File file : files) {
                if (rewriteStopRequested) return;
                // File vừa được chép vào (chưa chép xong) hoặc đã lỗi đọc / ghi mà chưa thay đổi: để lần sau
                if (System.currentTimeMillis() - file.lastModified() < REWRITE_FILE_SETTLE_MS) continue;
                Long skippedAt = rewriteSkipped.get(file.getAbsolutePath());
                if (skippedAt != null && skippedAt == file.lastModified()) continue;

                String model = prefs.get("rewriteModel", "");
                if (processor == null) {
                    processor = new DescriptionFileProcessor(
                            new ClaudeCodeRewriter(prefs.get("rewritePrompt", ""), model),
                            REWRITE_PARALLELISM);
                }
                setRewriteStatus("Đang viết lại: " + file.getName());
                log("Rewrite description: " + file.getName()
                        + " (model: " + (model.isEmpty() ? "mặc định của tài khoản" : model) + ")");
                long modified = file.lastModified();
                DescriptionFileProcessor.Outcome o = processor.process(file, done, this::log, () -> rewriteStopRequested);
                switch (o.status) {
                    case DONE:
                        log("  → xong: tạo description cho " + o.rewritten + " sản phẩm"
                                + (o.failed > 0 ? ", lỗi " + o.failed + " sản phẩm (giữ description cũ)" : "")
                                + " → " + REWRITE_DONE_DIR);
                        break;
                    case NOTHING_TO_DO:
                        log("  → " + o.message + ": chuyển nguyên file sang " + REWRITE_DONE_DIR);
                        break;
                    case FILE_ERROR:
                        rewriteSkipped.put(file.getAbsolutePath(), modified);
                        log("  → " + o.message + " (file đang mở trong Excel?). Tool thử lại khi file thay đổi.");
                        break;
                    case STOPPED:
                        log("  → đã dừng, file vẫn ở " + REWRITE_INBOX_DIR);
                        return;
                    case FATAL:
                        log("  → Claude Code lỗi: " + o.message);
                        log("  → Đã tắt Rewrite description, file vẫn ở " + REWRITE_INBOX_DIR
                                + ". Kiểm tra Claude Code (đã đăng nhập chưa, còn lượt dùng không) rồi bật lại.");
                        disableAutoRewrite("Đã tắt: Claude Code lỗi");
                        return;
                }
            }
            if (!rewriteStopRequested) setRewriteStatus("Đang theo dõi " + REWRITE_INBOX_DIR);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            // Không để lỗi bất ngờ làm dừng lịch quét
            log("Rewrite description lỗi: " + e);
        }
    }

    private void setRewriteStatus(String text) {
        Platform.runLater(() -> rewriteStatusLabel.setText(text));
    }

    /** Lưu model khi chọn / gõ xong (Enter hoặc rời ô). Áp dụng từ file tiếp theo. */
    private void onRewriteModelChanged(String oldValue, String newValue) {
        String text = newValue == null ? "" : newValue.trim();
        String model;
        if (text.isEmpty() || text.equalsIgnoreCase(REWRITE_MODEL_DEFAULT)) {
            model = "";
        } else {
            try {
                model = ClaudeCodeRewriter.normalizeModel(text);
            } catch (IllegalArgumentException e) {
                AlertUtil.showError("", e.getMessage() + ". Chọn trong danh sách hoặc gõ tên model, ví dụ claude-sonnet-5-5.");
                Platform.runLater(() -> rewriteModelCombo.setValue(oldValue));
                return;
            }
        }
        if (model.equals(prefs.get("rewriteModel", ""))) return;
        prefs.put("rewriteModel", model);
        if (model.isEmpty()) Platform.runLater(() -> rewriteModelCombo.setValue(REWRITE_MODEL_DEFAULT));
        log("Rewrite description: model = " + (model.isEmpty() ? "mặc định của tài khoản" : model)
                + " (áp dụng cho file tiếp theo)");
    }

    @FXML
    private void onEditRewritePrompt() {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Prompt viết lại description");
        dialog.setHeaderText("Yêu cầu gửi cho Claude khi viết lại description.\n"
                + "Tool tự thêm thông tin sản phẩm (tên, danh mục, các biến thể, kích thước gói hàng...) vào sau yêu cầu này.\n"
                + "Không gửi description cũ, ảnh, giá, SKU, thông tin ship.");
        TextArea area = new TextArea(ClaudeCodeRewriter.promptOrDefault(prefs.get("rewritePrompt", "")));
        area.setWrapText(true);
        area.setPrefSize(600, 320);
        ButtonType reset = new ButtonType("Mặc định", ButtonBar.ButtonData.LEFT);
        dialog.getDialogPane().getButtonTypes().addAll(reset, ButtonType.OK, ButtonType.CANCEL);
        dialog.getDialogPane().setContent(area);
        dialog.getDialogPane().lookupButton(reset).addEventFilter(ActionEvent.ACTION, ev -> {
            area.setText(ClaudeCodeRewriter.DEFAULT_PROMPT);
            ev.consume(); // không đóng hộp thoại
        });
        if (autoRewriteCheckBox.getScene() != null) dialog.initOwner(autoRewriteCheckBox.getScene().getWindow());

        Optional<ButtonType> result = dialog.showAndWait();
        if (!result.isPresent() || result.get() != ButtonType.OK) return;
        String text = area.getText() == null ? "" : area.getText().trim();
        if (text.isEmpty()) text = ClaudeCodeRewriter.DEFAULT_PROMPT;
        if (text.length() > Preferences.MAX_VALUE_LENGTH) {
            AlertUtil.showError("", "Prompt quá dài (tối đa " + Preferences.MAX_VALUE_LENGTH + " ký tự)!");
            return;
        }
        prefs.put("rewritePrompt", text);
        log("Rewrite description: đã lưu prompt (áp dụng cho file tiếp theo)");
    }

    @FXML
    private void onOpenRewriteFolder() {
        String output = outputFolderField.getText() == null ? "" : outputFolderField.getText().trim();
        if (output.isEmpty()) {
            AlertUtil.showError("", "Output folder not selected!");
            return;
        }
        File inbox = new File(output, REWRITE_INBOX_DIR);
        if (!inbox.isDirectory() && !inbox.mkdirs()) {
            AlertUtil.showError("", "Cannot create folder " + inbox.getAbsolutePath() + "!");
            return;
        }
        FileOpener.openFileOrFolder(inbox.getAbsolutePath());
    }

    private void log(String message) {
        String line = "[" + new SimpleDateFormat("HH:mm:ss").format(new Date()) + "] " + message + "\n";
        Platform.runLater(() -> logArea.appendText(line));
    }
}
