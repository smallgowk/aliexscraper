package com.phanduy.aliexscrap.search;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Cửa sổ "Hướng dẫn" của màn hình Search Products: giải thích cách dùng và ý nghĩa từng ô, nút, dòng chữ.
 * Nội dung nằm ở {@link #sections()}; sửa màn hình (thêm / bỏ nút...) thì sửa luôn nội dung ở đây.
 */
public final class SearchHelp {

    public static final String TITLE = "Hướng dẫn - Search Products";

    /** Một mục: tên (ô / nút / khái niệm) và lời giải thích. Dòng bắt đầu bằng "• " hoặc "1. " là gạch đầu dòng. */
    public static final class Item {
        public final String name;
        public final String text;

        Item(String name, String text) {
            this.name = name;
            this.text = text;
        }
    }

    public static final class Section {
        public final String title;
        public final String intro;
        public final List<Item> items;

        Section(String title, String intro, Item... items) {
            this.title = title;
            this.intro = intro;
            this.items = Collections.unmodifiableList(Arrays.asList(items));
        }
    }

    private static Stage openStage;

    private SearchHelp() {
    }

    private static Item item(String name, String text) {
        return new Item(name, text);
    }

    public static List<Section> sections() {
        List<Section> list = new ArrayList<>();

        list.add(new Section("1. Màn hình này dùng để làm gì?",
                "Màn hình Search Products giúp bạn tìm sản phẩm trên AliExpress theo từ khóa, rồi lấy đầy đủ dữ liệu "
                        + "của các sản phẩm đó để đăng bán. Việc này gồm 2 bước:",
                item("Bước 1 - Search",
                        "Tool tìm trên AliExpress theo từ khóa, thị trường và bộ lọc bạn chọn, rồi lưu danh sách sản phẩm "
                                + "tìm được (ID, tên, ảnh) vào các file Excel trong Root Output Folder\\SearchResults.\n"
                                + "Bước này chỉ lấy danh sách sản phẩm, chưa lấy giá, biến thể, mô tả."),
                item("Bước 2 - Fetch (khu vực Fetching Detail)",
                        "Tool đọc từng file trong SearchResults và lấy đầy đủ dữ liệu cho từng sản phẩm (giá, biến thể, "
                                + "tồn kho, mô tả, phí ship, thông tin shop...) giống như Run Local Product ở màn hình chính, "
                                + "rồi lưu file kết quả vào Root Output Folder\\SearchProducts."),
                item("Cách dùng nhanh",
                        "1. Nhập Từ khóa, chọn Thị trường và bộ lọc (nếu cần).\n"
                                + "2. Chọn Root Output Folder.\n"
                                + "3. Bấm Search, đợi tới khi Log báo \"Hoàn tất\" (hoặc bấm Stop khi thấy đã đủ sản phẩm).\n"
                                + "4. Kiểm tra Config file và Amazon template ở màn hình chính.\n"
                                + "5. Bấm Fetch (khu vực Fetching Detail), đợi chạy xong.\n"
                                + "6. Bấm Open, vào thư mục SearchProducts lấy file kết quả."),
                item("Bố cục màn hình",
                        "• Cột trái, từ trên xuống: Input (điều kiện tìm), Output (nơi lưu), Search, Fetching Detail.\n"
                                + "• Dưới cùng cột trái: số request còn lại trong ngày (chữ xanh), là thông báo chung.\n"
                                + "• Cột phải: Logs, ghi chi tiết mọi việc tool đang làm.")));

        list.add(new Section("2. Input - điều kiện tìm kiếm", null,
                item("Từ khóa",
                        "Từ khóa sản phẩm cần tìm, gõ giống như khi tìm trên web AliExpress (ví dụ: iphone case).\n"
                                + "AliExpress chỉ cho xem một số trang kết quả đầu tiên, nên tool tự chia từ khóa thành nhiều "
                                + "nhóm tìm kiếm nhỏ (theo khoảng giá) để lấy được nhiều sản phẩm nhất. Sản phẩm trùng nhau "
                                + "giữa các nhóm được bỏ, mỗi sản phẩm chỉ ghi một lần."),
                item("Thị trường",
                        "Thị trường dùng để tìm và lấy dữ liệu sản phẩm:\n"
                                + "• US: thị trường Mỹ, tiếng Anh.\n"
                                + "• SA: thị trường Ả Rập Saudi, tiếng Ả Rập.\n"
                                + "Thị trường được ghi vào từng file kết quả (sheet Config), nên bước Fetch "
                                + "tự dùng đúng thị trường của từng file."),
                item("Delivery & service: Choice",
                        "Chỉ lấy hàng Choice (hàng có nhãn Choice trên AliExpress).\n"
                                + "• Thị trường US: lọc ngay khi Search, không tốn thêm request.\n"
                                + "• Thị trường SA: lúc Search chưa lọc được (chỉ thị trường US mới biết được hàng nào là "
                                + "Choice lúc Search). Tool ghi \"Choice only = Yes\" vào file và kiểm tra Choice cho từng "
                                + "sản phẩm ở bước Fetch."),
                item("Quality & trust: ★★★★ & up",
                        "Bỏ các sản phẩm được đánh giá dưới 4 sao. Sản phẩm chưa có đánh giá nào vẫn được giữ, giống bộ "
                                + "lọc trên web AliExpress. Lọc ngay khi Search, không tốn thêm request.\n"
                                + "Số sản phẩm bị bỏ do bộ lọc được ghi trong Log (\"Bỏ qua do bộ lọc\")."),
                item("Khi nào các ô bị khóa (màu xám)?",
                        "Khi đang Search, đang Fetch, hoặc lúc mới mở màn hình mà tool đang tải lại lịch sử "
                                + "search gần nhất. Hết các việc đó thì các ô tự mở lại.")));

        list.add(new Section("3. Output - nơi lưu kết quả", null,
                item("Root Output Folder",
                        "Thư mục gốc chứa mọi kết quả. Tool tự tạo các thư mục con bên dưới nếu chưa có, và nhớ thư mục "
                                + "bạn chọn cho lần mở app sau."),
                item("Browse...", "Chọn Root Output Folder bằng cửa sổ chọn thư mục."),
                item("Open", "Mở Root Output Folder trong File Explorer."),
                item("Thư mục SearchResults",
                        "Các file danh sách sản phẩm do Search tạo ra, đang chờ Fetching.\n"
                                + "• Mỗi file chứa tối đa 60 sản phẩm.\n"
                                + "• Tên file dạng {từ khóa}_{ngày giờ}_page{số}.xlsx, ví dụ iphone_20261212122819_page1.xlsx.\n"
                                + "• Sheet1 gồm các cột ProductIds, Title, Image, Delivery, Quality.\n"
                                + "• Sheet Config ghi thị trường, ngôn ngữ và bộ lọc đã dùng."),
                item("Thư mục SearchResultAd",
                        "Sản phẩm quảng cáo (sản phẩm được trả tiền để hiện trong kết quả tìm kiếm, có thể không thật sự "
                                + "khớp từ khóa) được tách riêng vào đây để bạn tự xem. Fetch không chạy các "
                                + "file này."),
                item("Thư mục SearchProducts",
                        "File dữ liệu đầy đủ do Fetch tạo ra. Đây là file bạn dùng để đăng bán."),
                item("Thư mục SearchResultFetched",
                        "File trong SearchResults được tự chuyển sang đây khi Fetch đã chạy qua hết mọi sản phẩm trong "
                                + "file (và lấy được ít nhất 1 sản phẩm), để lần sau không chạy lại. Bấm Dừng Fetch hay hết "
                                + "quota giữa chừng thì file được giữ lại. Muốn chạy lại file nào thì chép file đó về "
                                + "SearchResults."),
                item("Dòng \"File trong SearchResults: N\"",
                        "Số file đang chờ Fetching trong Root Output Folder\\SearchResults. Tự cập nhật mỗi 2 giây.")));

        list.add(new Section("4. Khu vực Search và Fetching Detail",
                "Mỗi khu vực có ô tùy chọn, nút chạy và dòng chữ đậm báo tiến độ của riêng nó (ngay bên phải nút).",
                item("Search",
                        "Bắt đầu tìm với từ khóa, thị trường và bộ lọc đang chọn. Chỉ bấm được khi đã kết nối tới server "
                                + "(socket).\n"
                                + "Nếu từ khóa này (cùng thị trường và bộ lọc) còn lượt tìm chưa xong, tool hỏi bạn:\n"
                                + "• Chạy tiếp: tìm thêm từ chỗ đã dừng, không ghi lại sản phẩm đã có.\n"
                                + "• Tìm lại từ đầu: tạo lượt tìm mới, tốn lại request và có thể trùng sản phẩm đã có.\n"
                                + "• Huỷ: không làm gì.\n"
                                + "Đây là cách duy nhất để chạy tiếp một lượt tìm đang dừng (ngoài ô Tự chạy tiếp)."),
                item("Stop",
                        "Khi đang Search, nút Search đổi thành Stop. Bấm Stop để dừng tìm: sản phẩm đã tìm được vẫn được "
                                + "ghi vào file. Lượt tìm được giữ lại, muốn tìm tiếp thì bấm Search với cùng từ khóa và bộ "
                                + "lọc rồi chọn Chạy tiếp.\n"
                                + "Sau khi bấm Stop, tool cần vài giây để server dừng hẳn và ghi nốt kết quả."),
                item("Đang tải...",
                        "Lúc mới mở màn hình, nếu lượt tìm gần nhất còn sản phẩm chưa ghi vào file (hoặc app bị tắt khi "
                                + "đang Search), tool tải lại lịch sử search gần nhất và ghi nốt. Trong lúc này mọi nút và ô "
                                + "nhập bị khóa, nút Search hiện \"Đang tải...\". Việc này không tốn request và không tìm thêm."),
                item("Fetch (khu vực Fetching Detail)",
                        "Lấy đầy đủ dữ liệu cho mọi file đang có trong SearchResults, lần lượt từng file, dùng Config file "
                                + "và Amazon template đang chọn ở màn hình chính.\n"
                                + "• File đã chạy qua hết mọi sản phẩm (lấy được ít nhất 1 sản phẩm): tự chuyển sang "
                                + "SearchResultFetched.\n"
                                + "• Bấm Dừng Fetch, hết quota giữa chừng, hoặc chưa lấy được sản phẩm nào: file được giữ lại "
                                + "trong SearchResults, lần Fetch sau chạy lại cả file (sản phẩm đã lấy được thì dùng cache, không "
                                + "tốn request, trừ khi tick Ignore Cache).\n"
                                + "• Sản phẩm lỗi được ghi rõ lý do trong Log.\n"
                                + "Khi đang chạy, nút đổi thành \"Dừng Fetch\" để dừng. Tool tự dừng khi hết quota request "
                                + "trong ngày. Search và Fetch không chạy cùng lúc."),
                item("Ignore Cache",
                        "Sản phẩm đã lấy được trước đó được lưu cache trên máy, nên Fetching lại không tốn request.\n"
                                + "Tick Ignore Cache để luôn lấy dữ liệu mới từ server cho mọi sản phẩm (tốn request). Kết quả "
                                + "lấy được sẽ ghi đè cache; sản phẩm lấy lỗi thì giữ cache cũ.\n"
                                + "Ô này không được nhớ: mỗi lần mở app đều tắt."),
                item("Tự chạy tiếp lượt tìm đang dừng...",
                        "Khi tick, tool tự chạy tiếp lượt search gần nhất (không cần bấm Search rồi chọn Chạy tiếp) nếu "
                                + "lượt đó dừng vì:\n"
                                + "• Hết quota request trong ngày: chạy tiếp khi sang ngày mới có quota.\n"
                                + "• Dùng hết số request tối đa của lượt tìm.\n"
                                + "• Server khởi động lại.\n"
                                + "• Tắt app khi lượt tìm đang chạy: chạy tiếp khi mở app lại.\n"
                                + "Bấm Stop thì KHÔNG tự chạy tiếp.\n"
                                + "Tool kiểm tra mỗi 10 phút, khi có quota trở lại, khi kết nối lại server, khi mở màn hình và "
                                + "ngay lúc bạn tick ô này. Mỗi lần chạy tiếp tốn request như Search bình thường. Tool nhớ lựa "
                                + "chọn của ô này cho lần mở app sau.")));

        list.add(new Section("5. Thông tin hiển thị", null,
                item("Dòng chữ đậm cạnh nút Search",
                        "Tiến độ Search: \"Tìm được: X | Đã ghi: Y file\". X là số sản phẩm đã tìm được, Y là số file đã "
                                + "ghi vào SearchResults. Có sản phẩm quảng cáo thì thêm \"| Quảng cáo: Z\"."),
                item("Dòng chữ đậm cạnh nút Fetch",
                        "Tiến độ Fetch: \"File a/b | Thành công: c/d | Lỗi: e\". a/b là file đang chạy / tổng số file, "
                                + "c/d là số sản phẩm lấy được / tổng số sản phẩm, e là số sản phẩm lỗi (chỉ hiện khi có lỗi)."),
                item("Dòng chữ xanh \"Còn N request trong ngày\" (dưới cùng cột trái)",
                        "Số request còn lại hôm nay của tài khoản, tự cập nhật. Số này dùng chung cho Search, Fetch "
                                + "và việc lấy sản phẩm ở màn hình chính."),
                item("Dòng chữ cam \"Socket chưa kết nối...\"",
                        "Đang mất kết nối tới server. Search và Fetch bị khóa tới khi kết nối lại "
                                + "(tool tự kết nối lại, bạn chỉ cần đợi)."),
                item("Logs (cột phải)",
                        "Ghi chi tiết từng bước: trang đã quét, số sản phẩm, file đã ghi, sản phẩm lỗi và lý do, khi nào "
                                + "dừng và vì sao. Gặp vấn đề thì xem Log trước; có thể chọn và copy nội dung Log để gửi hỗ trợ.")));

        list.add(new Section("6. Request và quota", null,
                item("Quota trong ngày",
                        "Mỗi tài khoản có số request tối đa mỗi ngày, sang ngày mới thì có quota mới. Hết quota thì Search "
                                + "tạm dừng (có thể tự chạy tiếp khi sang ngày mới, xem ô Tự chạy tiếp) và Fetch "
                                + "dừng."),
                item("Search tốn bao nhiêu request?",
                        "Mỗi trang kết quả AliExpress (khoảng 60 sản phẩm, tính cả sản phẩm bị bộ lọc bỏ) tốn 1 request. "
                                + "Thỉnh thoảng 1 trang tốn thêm 1-2 request khi AliExpress trả lỗi và tool phải gọi lại."),
                item("Fetch tốn bao nhiêu request?",
                        "Mỗi sản phẩm chưa có trong cache thường tốn 2 request, 3 request nếu phải lấy phí ship bằng cách "
                                + "dự phòng. Sản phẩm lấy từ cache không tốn request (trừ khi tick Ignore Cache)."),
                item("Không tốn request",
                        "Tải lại lịch sử search, ghi nốt sản phẩm vào file, đếm file, mở thư mục.")));

        list.add(new Section("7. Câu hỏi thường gặp", null,
                item("Mở app thấy tool tự chạy, Log báo \"Đã tải lại lịch sử search gần nhất\"?",
                        "Tool đang mở lại lượt tìm gần nhất để ghi nốt sản phẩm chưa ghi vào file. Việc này không tìm thêm "
                                + "và không tốn request. Nếu lượt tìm đã dừng và đã ghi đủ, tool chỉ hiện lại thông tin, không "
                                + "chạy gì."),
                item("Muốn tìm thêm cho từ khóa đã Search?",
                        "Giữ nguyên từ khóa, thị trường và bộ lọc, bấm Search rồi chọn \"Chạy tiếp\"."),
                item("Nút Search bị mờ, không bấm được?",
                        "Do chưa kết nối server (xem dòng chữ cam), đang Fetch, hoặc đang tải lại lịch sử "
                                + "search lúc mới mở màn hình. Đợi các việc đó xong là bấm được."),
                item("Log báo \"Lỗi mạng khi gọi ...\"?",
                        "Tool tự thử lại tối đa 3 lần. Nếu vẫn lỗi, kiểm tra kết nối mạng rồi chạy lại; sản phẩm đã ghi "
                                + "không bị mất."),
                item("Sao số sản phẩm trong file ít hơn số tìm được trên web?",
                        "Vì bộ lọc (Choice, ★★★★ & up) bỏ bớt sản phẩm, sản phẩm quảng cáo được tách sang SearchResultAd, "
                                + "và sản phẩm trùng nhau chỉ ghi một lần.")));

        return list;
    }

    /** Mở cửa sổ hướng dẫn (không chặn màn hình chính). Đang mở thì đưa lên trước. */
    public static void show(Window owner) {
        if (openStage != null && openStage.isShowing()) {
            openStage.toFront();
            openStage.requestFocus();
            return;
        }
        VBox content = new VBox(14);
        content.setPadding(new Insets(16));
        for (Section section : sections()) {
            Label title = new Label(section.title);
            title.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: #1f4e8c;");
            title.setWrapText(true);
            VBox box = new VBox(8, title);
            if (section.intro != null) box.getChildren().add(wrapped(section.intro, ""));
            for (Item item : section.items) {
                Label name = new Label(item.name);
                name.setStyle("-fx-font-weight: bold;");
                name.setWrapText(true);
                Label text = wrapped(item.text, "-fx-text-fill: #333333;");
                VBox.setMargin(text, new Insets(0, 0, 0, 14));
                box.getChildren().add(new VBox(3, name, text));
            }
            content.getChildren().add(box);
        }

        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);

        Button close = new Button("Đóng");
        close.setPrefWidth(100);
        HBox bottom = new HBox(close);
        bottom.setAlignment(Pos.CENTER_RIGHT);
        bottom.setPadding(new Insets(8, 12, 10, 12));

        BorderPane root = new BorderPane(scroll);
        root.setBottom(bottom);

        Stage stage = new Stage();
        stage.setTitle(TITLE);
        if (owner != null) stage.initOwner(owner);
        stage.setScene(new Scene(root, 720, 680));
        close.setOnAction(e -> stage.close());
        stage.setOnHidden(e -> openStage = null);
        openStage = stage;
        stage.show();
    }

    private static Label wrapped(String text, String style) {
        Label label = new Label(text);
        label.setWrapText(true);
        if (!style.isEmpty()) label.setStyle(style);
        return label;
    }
}
