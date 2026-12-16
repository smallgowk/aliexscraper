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
 * Cửa sổ "Hướng dẫn" của màn hình chính: giải thích cách dùng và ý nghĩa từng ô, nút, dòng chữ.
 * Nội dung nằm ở {@link #sections()}; sửa màn hình (thêm / bỏ nút...) thì sửa luôn nội dung ở đây.
 */
public final class SearchHelp {

    public static final String TITLE = "Hướng dẫn sử dụng";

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

        list.add(new Section("1. Màn hình gồm những gì?",
                "Mọi cấu hình và nút chạy nằm trên một màn hình, chia làm 3 cột từ trái sang phải. Kéo rộng / hẹp cửa sổ "
                        + "thì chỉ cột Logs co giãn.",
                item("Configs (cột trái)",
                        "Nơi chọn cấu hình. Trên cùng là chữ Configs (có bản app mới thì bên phải có nút Update kèm số bản mới, vd: Update 1.2.8) và "
                                + "Disk SN, ô Tự chạy tiếp, rồi 4 block, từ trên xuống:\n"
                                + "• Tìm kiếm sản phẩm: Thị trường, bộ lọc, Root Search Folder.\n"
                                + "• Lấy thông tin sản phẩm từ file chứa ids: Local Products.\n"
                                + "• Output Folders: Output Folder, nơi lưu kết quả của chrome extension và Run Local "
                                + "Product.\n"
                                + "• Lấy thông tin chi tiết sản phẩm: Config File, Amz Templates, ô Ignore Cache và nút Clear Cache, dùng cho "
                                + "mọi cách lấy sản phẩm (tìm kiếm, file chứa ids, chrome extension).\n"
                                + "Block ở Configs và block cùng tên ở Bảng điều khiển đi với nhau (cùng thứ tự từ trên "
                                + "xuống): chọn cấu hình bên trái, bấm chạy ở giữa."),
                item("Bảng điều khiển (cột giữa)",
                        "Nơi bấm chạy, 4 block:\n"
                                + "• Tìm kiếm sản phẩm: Từ khóa và nút Search.\n"
                                + "• Lấy thông tin các sản phẩm vừa tìm kiếm: nút Run.\n"
                                + "• Lấy thông tin sản phẩm từ file chứa ids: nút Run Local Product.\n"
                                + "• Cào sản phẩm từ store và từ khóa với chrome extension: Start, Run Extension Cache.\n"
                                + "Dòng chữ xám dưới tên mỗi block cho biết file kết quả được lưu ở đâu.\n"
                                + "Mỗi lúc chỉ chạy một block: khi một block đang chạy, các block còn lại bị khoá và mờ đi; "
                                + "bấm Stop ở block đang chạy (hoặc đợi chạy xong) để mở lại. Run Local Product khi đang "
                                + "chạy thành nút Stop. Ô Tự chạy tiếp cũng đợi tới khi không còn block nào chạy.\n"
                                + "Hết quota request trong ngày thì cả 4 block bị khoá (chỉ còn Hide / Show Configs bấm được) "
                                + "tới khi có quota trở lại.\n"
                                + "Dưới cùng là thông báo chung: số request còn lại trong ngày và trạng thái kết nối server."),
                item("Hide Configs / Show Configs",
                        "Nút ở đầu Bảng điều khiển, ngang hàng chữ Bảng điều khiển. Bấm Hide Configs để ẩn cột "
                                + "Configs (cột Logs giãn rộng ra), nút đổi thành Show Configs; bấm Show Configs để hiện "
                                + "lại. Ẩn Configs không đổi cấu hình nào. Mỗi lần mở app Configs luôn hiện.\n"
                                + "Mỗi lần bấm Show Configs, tool hỏi server bản app mới nhất: có bản mới thì hiện nút "
                                + "Update <bản mới> (vd: Update 1.2.8) ở đầu cột Configs."),
                item("Cột Logs (phải)",
                        "Chia đôi:\n"
                                + "• Logs (nửa trên): ghi chi tiết việc tìm kiếm và lấy thông tin các sản phẩm vừa tìm kiếm. "
                                + "Nút \"? Hướng dẫn\" ở đầu cột mở cửa sổ này.\n"
                                + "• Trạng thái lấy thông tin chi tiết (nửa dưới): bảng Signature / Page / Status và nút "
                                + "Clear, dùng chung cho Run, Run Local Product và chrome extension. Phần này không bị khoá "
                                + "khi một block đang chạy, riêng Clear bị khoá khi nút Run đang chạy."),
                item("Tìm kiếm rồi lấy thông tin sản phẩm - cách dùng nhanh",
                        "1. Kiểm tra Config File và Amz Templates (Configs, block Lấy thông tin chi tiết sản phẩm).\n"
                                + "2. Chọn Thị trường, bộ lọc và Root Search Folder (Configs, block Tìm kiếm sản phẩm).\n"
                                + "3. Nhập Từ khóa rồi bấm Search (Bảng điều khiển, block Tìm kiếm sản phẩm), đợi tới khi Logs báo \"Hoàn tất\" (hoặc bấm Stop "
                                + "khi thấy đã đủ sản phẩm). Search chỉ lưu danh sách sản phẩm (ID, tên, ảnh) vào "
                                + "thư mục mang tên từ khóa trong Root Search Folder\\SearchResults "
                                + "(vd: SearchResults\\iphone case).\n"
                                + "4. Bấm Run (Bảng điều khiển, block Lấy thông tin các sản phẩm vừa tìm kiếm): tool lấy đầy đủ dữ liệu (giá, "
                                + "biến thể, tồn kho, mô tả, phí ship, thông tin shop...) cho từng sản phẩm, lưu vào "
                                + "Root Search Folder\\SearchProducts.\n"
                                + "5. Bấm Open cạnh Root Search Folder, vào thư mục SearchProducts lấy file kết quả.")));

        list.add(new Section("2. Configs - Disk SN, Tự chạy tiếp, file chứa ids, Output Folders, thông tin chi tiết", null,
                item("Disk SN",
                        "Mã ổ đĩa của máy, dùng để xác thực máy với server. Chỉ để xem, không sửa được. Khi cần hỗ trợ "
                                + "về tài khoản thì gửi mã này."),
                item("Tự chạy tiếp khi có quota trở lại...",
                        "Nằm ngay dưới Disk SN bên Configs, là setting chung cho Search, Run, Run Local Product và "
                                + "chrome extension.\n"
                                + "Search: khi tick, tool tự chạy tiếp lượt search gần nhất (không cần bấm Search rồi chọn Chạy "
                                + "tiếp) nếu lượt đó dừng vì:\n"
                                + "• Hết quota request trong ngày: chạy tiếp khi quota được làm mới.\n"
                                + "• Dùng hết số request tối đa của lượt tìm.\n"
                                + "• Server khởi động lại.\n"
                                + "• Tắt app khi lượt tìm đang chạy: chạy tiếp khi mở app lại.\n"
                                + "Bấm Stop thì KHÔNG tự chạy tiếp.\n"
                                + "Tool kiểm tra mỗi 10 phút, khi có quota trở lại, khi kết nối lại server, khi mở app và "
                                + "ngay lúc bạn tick ô này. Mỗi lần chạy tiếp tốn request như Search bình thường. Tool nhớ lựa "
                                + "chọn của ô này cho lần mở app sau.\n"
                                + "Lấy thông tin sản phẩm (Run, Run Local Product, chrome extension) dừng vì hết quota request "
                                + "trong ngày: tool chờ, cứ mỗi 10 phút hỏi server còn quota không (không tốn request), có quota "
                                + "thì tự chạy tiếp, kể cả khi tắt app rồi mở lại:\n"
                                + "• Run: chạy tiếp các file còn trong SearchResults.\n"
                                + "• Run Local Product: chạy tiếp các trang chưa xong của file (bấm lại Run Local Product với "
                                + "cùng file cũng hỏi Chạy tiếp / Chạy lại từ đầu).\n"
                                + "• Chrome extension: bật lại Start nếu cần rồi chạy các trang còn trong extension cache; trang "
                                + "extension gửi thêm lúc đang chờ được lưu lại, hiện \"Chờ quota\" ở bảng trạng thái.\n"
                                + "Sản phẩm đã lấy được trước khi hết quota dùng lại cache, không tốn request lại. Bấm Stop thì "
                                + "không tự chạy tiếp. Mỗi lúc chỉ một block chạy: lượt nào đang chờ thì đợi block đang chạy xong.\n"
                                + "Khi gói của tài khoản được cập nhật (vd: tăng quota), tool kiểm tra lại ngay, không phải đợi "
                                + "10 phút."),
                item("Update <bản mới>",
                        "Nút xanh ở đầu cột Configs, ngang hàng chữ Configs, ghi kèm số bản mới (vd: Update 1.2.8). "
                                + "Chỉ hiện khi có bản app mới hơn bản đang dùng. Tool kiểm tra lúc mở app, mỗi lần bấm Show "
                                + "Configs và ngay khi có bản mới được phát hành. Bấm nút, xác nhận, tool tải bản cài đặt về thư mục Downloads rồi tự đóng để "
                                + "cài; lượt Search đang chạy được nhớ lại để mở app thì chạy tiếp. Phiên bản đang dùng "
                                + "ghi trên thanh tiêu đề cửa sổ."),
                item("Config File",
                        "File cấu hình dùng khi tạo file sản phẩm để đăng bán. Bắt buộc với mọi cách lấy sản phẩm: "
                                + "Run, Run Local Product, Start / Run Extension Cache."),
                item("Amz Templates",
                        "File template Amazon (Excel) mà tool điền dữ liệu sản phẩm vào. Bắt buộc như Config File."),
                item("Output Folder",
                        "Block Output Folders: nơi lưu kết quả của việc cào sản phẩm với chrome extension (Start, Run "
                                + "Extension Cache) và của Run Local Product. Không dùng cho tìm kiếm: tìm kiếm lưu vào "
                                + "Root Search Folder (block Tìm kiếm sản phẩm)."),
                item("Local Products",
                        "File Excel chứa danh sách id sản phẩm có sẵn, dùng cho Run Local Product."),
                item("Browse... / Open",
                        "Browse... chọn file / thư mục. Open mở file / thư mục đó (Excel hoặc File Explorer).")));

        list.add(new Section("3. Tìm kiếm sản phẩm - Từ khóa, thị trường, bộ lọc, nơi lưu", null,
                item("Từ khóa",
                        "Nằm ở block Tìm kiếm sản phẩm của Bảng điều khiển, ngay trên nút Search. Từ khóa sản phẩm cần tìm, gõ giống như khi tìm trên web AliExpress (ví dụ: iphone case).\n"
                                + "AliExpress chỉ cho xem một số trang kết quả đầu tiên, nên tool tự chia từ khóa thành nhiều "
                                + "nhóm tìm kiếm nhỏ (theo khoảng giá) để lấy được nhiều sản phẩm nhất. Sản phẩm trùng nhau "
                                + "giữa các nhóm được bỏ, mỗi sản phẩm chỉ ghi một lần."),
                item("Thị trường",
                        "Thị trường dùng để tìm và lấy dữ liệu sản phẩm:\n"
                                + "• US: thị trường Mỹ, tiếng Anh.\n"
                                + "• SA: thị trường Ả Rập Saudi, tiếng Ả Rập.\n"
                                + "Thị trường được ghi vào từng file kết quả (sheet Config), nên nút Run "
                                + "tự dùng đúng thị trường của từng file."),
                item("Delivery & service: Choice",
                        "Chỉ lấy hàng Choice (hàng có nhãn Choice trên AliExpress).\n"
                                + "• Thị trường US: lọc ngay khi Search, không tốn thêm request.\n"
                                + "• Thị trường SA: lúc Search chưa lọc được (chỉ thị trường US mới biết được hàng nào là "
                                + "Choice lúc Search). Tool ghi \"Choice only = Yes\" vào file và kiểm tra Choice cho từng "
                                + "sản phẩm khi bấm Run."),
                item("Quality & trust: ★★★★ & up",
                        "Bỏ các sản phẩm được đánh giá dưới 4 sao. Sản phẩm chưa có đánh giá nào vẫn được giữ, giống bộ "
                                + "lọc trên web AliExpress. Lọc ngay khi Search, không tốn thêm request.\n"
                                + "Số sản phẩm bị bỏ do bộ lọc được ghi trong Logs (\"Bỏ qua do bộ lọc\")."),
                item("Root Search Folder",
                        "Thư mục gốc chứa mọi kết quả của tìm kiếm. Tool tự tạo các thư mục con bên dưới nếu chưa có, và "
                                + "nhớ thư mục bạn chọn cho lần mở app sau. Browse... để chọn, Open để mở trong File Explorer."),
                item("Dòng \"File trong SearchResults: N\"",
                        "Số file đang chờ bấm Run trong Root Search Folder\\SearchResults, tính cả file trong các thư "
                                + "mục từ khóa. Tự cập nhật mỗi 2 giây."),
                item("Khi nào các ô bị khóa (màu xám)?",
                        "Khi đang Search, đang Run, hoặc lúc mới mở app mà tool đang tải lại lịch sử "
                                + "search gần nhất. Hết các việc đó thì các ô tự mở lại.")));

        list.add(new Section("4. Các thư mục trong Root Search Folder", null,
                item("Thư mục SearchResults",
                        "Các file danh sách sản phẩm do Search tạo ra, đang chờ bấm Run.\n"
                                + "• Mỗi từ khóa có một thư mục riêng mang tên từ khóa, vd: SearchResults\\iphone case. "
                                + "Tìm nhiều từ khóa thì mỗi từ khóa vào thư mục của nó.\n"
                                + "• File nằm thẳng trong SearchResults (vd: file bạn tự chép vào, hoặc file của bản tool "
                                + "cũ) vẫn được Run như thường, và được chạy trước các thư mục từ khóa.\n"
                                + "• Mỗi file chứa tối đa 60 sản phẩm.\n"
                                + "• Tên file dạng {từ khóa}_{ngày giờ}_page{số}.xlsx, ví dụ iphone_20261212122819_page1.xlsx.\n"
                                + "• Sheet1 gồm các cột ProductIds, Title, Image, Delivery, Quality.\n"
                                + "• Sheet Config ghi thị trường, ngôn ngữ và bộ lọc đã dùng."),
                item("Thư mục SearchResultAd",
                        "Sản phẩm quảng cáo (sản phẩm được trả tiền để hiện trong kết quả tìm kiếm, có thể không thật sự "
                                + "khớp từ khóa) được tách riêng vào đây để bạn tự xem. Nút Run không chạy các file này."),
                item("Thư mục SearchProducts",
                        "File dữ liệu đầy đủ do nút Run tạo ra. Đây là file bạn dùng để đăng bán."),
                item("Thư mục SearchResultFetched",
                        "File trong SearchResults được tự chuyển sang đây khi Run đã chạy qua hết mọi sản phẩm trong "
                                + "file (và lấy được ít nhất 1 sản phẩm), để lần sau không chạy lại. Bấm Stop hay hết "
                                + "quota giữa chừng thì file được giữ lại. Muốn chạy lại file nào thì chép file đó về "
                                + "SearchResults.\n"
                                + "File trong thư mục từ khóa được chuyển vào thư mục cùng tên bên này, vd: "
                                + "SearchResults\\iphone case\\x.xlsx → SearchResultFetched\\iphone case\\x.xlsx (tool tự tạo "
                                + "thư mục nếu chưa có). Thư mục từ khóa bên SearchResults hết file thì tool tự xoá cho gọn.")));

        list.add(new Section("5. Bảng điều khiển",
                "Mỗi block có nút chạy và dòng chữ đậm báo tiến độ ngay bên phải nút.",
                item("Tìm kiếm sản phẩm: Search",
                        "Bắt đầu tìm với từ khóa, thị trường và bộ lọc đang chọn. Chỉ bấm được khi đã kết nối tới server "
                                + "(socket).\n"
                                + "Nếu từ khóa này (cùng thị trường và bộ lọc) còn lượt tìm chưa xong, tool hỏi bạn:\n"
                                + "• Chạy tiếp: tìm thêm từ chỗ đã dừng, không ghi lại sản phẩm đã có.\n"
                                + "• Tìm lại từ đầu: tạo lượt tìm mới, tốn lại request và có thể trùng sản phẩm đã có.\n"
                                + "• Huỷ: không làm gì.\n"
                                + "Đây là cách duy nhất để chạy tiếp một lượt tìm đang dừng (ngoài ô Tự chạy tiếp)."),
                item("Stop",
                        "Khi đang chạy, nút Search (hoặc Run, Start) đổi thành Stop. Bấm Stop để dừng.\n"
                                + "Với Search: sản phẩm đã tìm được vẫn được ghi vào file, lượt tìm được giữ lại; muốn tìm "
                                + "tiếp thì bấm Search với cùng từ khóa và bộ lọc rồi chọn Chạy tiếp. Tool cần vài giây để "
                                + "server dừng hẳn và ghi nốt kết quả."),
                item("Đang tải...",
                        "Lúc mới mở app, nếu lượt tìm gần nhất còn sản phẩm chưa ghi vào file (hoặc app bị tắt khi "
                                + "đang Search), tool tải lại lịch sử search gần nhất và ghi nốt. Trong lúc này các nút và ô "
                                + "nhập của tìm kiếm bị khóa, nút Search hiện \"Đang tải...\". Việc này không tốn request và "
                                + "không tìm thêm."),
                item("Lấy thông tin các sản phẩm vừa tìm kiếm: Run",
                        "Lấy đầy đủ dữ liệu cho mọi file đang có trong SearchResults, lần lượt từng file, dùng Config File "
                                + "và Amz Templates ở Configs.\n"
                                + "• Thứ tự: file nằm thẳng trong SearchResults chạy trước, sau đó mới tới từng thư mục từ "
                                + "khóa (theo tên thư mục).\n"
                                + "• File đã chạy qua hết mọi sản phẩm (lấy được ít nhất 1 sản phẩm): tự chuyển sang "
                                + "SearchResultFetched.\n"
                                + "• Bấm Stop, hết quota giữa chừng, hoặc chưa lấy được sản phẩm nào: file được giữ lại "
                                + "trong SearchResults, lần Run sau chạy lại cả file (sản phẩm đã lấy được thì dùng cache, không "
                                + "tốn request, trừ khi tick Ignore Cache).\n"
                                + "• Sản phẩm lỗi được ghi rõ lý do trong Logs.\n"
                                + "Hết quota request trong ngày thì Run dừng và tự chạy tiếp khi có quota (xem ô Tự chạy tiếp). "
                                + "Search và Run không chạy cùng lúc."),
                item("Ignore Cache",
                        "Nằm ở cuối block Lấy thông tin chi tiết sản phẩm bên Configs, cạnh nút Clear Cache. Áp dụng cho mọi cách lấy "
                                + "sản phẩm: nút Run, Run Local Product và chrome extension (Start, Run Extension Cache).\n"
                                + "Sản phẩm đã lấy được trước đó được lưu cache trên máy, nên chạy lại không tốn request.\n"
                                + "Tick Ignore Cache để luôn lấy dữ liệu mới từ server cho mọi sản phẩm (tốn request). Kết quả "
                                + "lấy được sẽ ghi đè cache; sản phẩm lấy lỗi thì giữ cache cũ.\n"
                                + "Ô này không được nhớ: mỗi lần mở app đều tắt."),
                item("Clear Cache",
                        "Nút cùng hàng với ô Ignore Cache. Xoá toàn bộ cache sản phẩm trên máy: sau đó mọi sản phẩm "
                                + "đều phải lấy lại từ server (tốn request). Khác Ignore Cache ở chỗ xoá hẳn cache cũ, "
                                + "kể cả khi lượt lấy sau bị lỗi."),
                item("Lấy thông tin sản phẩm từ file chứa ids: Run Local Product",
                        "Lấy đầy đủ dữ liệu cho các id trong file Local Products, dùng Config File và Amz Templates, lưu "
                                + "vào Output Folder (block Output Folders). Dòng chữ đậm bên cạnh báo số sản phẩm thành "
                                + "công / tổng. Khi đang chạy, nút đổi thành Stop: bấm để dừng.\n"
                                + "Hết quota request trong ngày thì dừng và tự chạy tiếp các trang chưa xong khi có quota (xem ô "
                                + "Tự chạy tiếp); dòng chữ dưới Bảng điều khiển báo đang chờ."),
                item("Cào sản phẩm từ store và từ khóa với chrome extension",
                        "• Start: bắt đầu nhận các trang sản phẩm chrome extension gửi về (qua server) và lấy dữ liệu, lưu "
                                + "vào Output Folder. Bấm lần nữa (Stop) để dừng nhận.\n"
                                + "• Run Extension Cache: chạy các trang extension đã lưu trên máy. Bấm được sau khi Start.\n"
                                + "• Hết quota request trong ngày: các trang chưa xong hiện \"Chờ quota\", tự chạy tiếp khi có "
                                + "quota (xem ô Tự chạy tiếp).\n"
                                + "• Tiến độ từng trang xem ở bảng Trạng thái lấy thông tin chi tiết (cột Logs, nửa dưới). "
                                + "Clear ở đó xoá bảng tiến độ (và dừng việc đang chạy).")));

        list.add(new Section("6. Thông tin hiển thị", null,
                item("Dòng chữ đậm cạnh nút Search",
                        "Tiến độ Search: \"Tìm được: X | Đã ghi: Y file\". X là số sản phẩm đã tìm được, Y là số file đã "
                                + "ghi vào SearchResults. Có sản phẩm quảng cáo thì thêm \"| Quảng cáo: Z\"."),
                item("Dòng chữ đậm cạnh nút Run",
                        "Tiến độ: \"File a/b | Thành công: c/d | Lỗi: e\". a/b là file đang chạy / tổng số file, "
                                + "c/d là số sản phẩm lấy được / tổng số sản phẩm, e là số sản phẩm lỗi (chỉ hiện khi có lỗi)."),
                item("Dòng chữ xanh \"Remain requests: N\" (dưới cùng Bảng điều khiển)",
                        "Số request còn lại hôm nay của tài khoản, tự cập nhật. Số này dùng chung cho mọi nút chạy."),
                item("Dòng chữ cam \"Socket chưa kết nối...\"",
                        "Đang mất kết nối tới server. Search và Run bị khóa tới khi kết nối lại "
                                + "(tool tự kết nối lại, bạn chỉ cần đợi)."),
                item("Logs (cột phải)",
                        "Ghi chi tiết từng bước của tìm kiếm và nút Run: trang đã quét, số sản phẩm, file đã ghi, sản "
                                + "phẩm lỗi và lý do, khi nào dừng và vì sao. Gặp vấn đề thì xem Logs trước; có thể chọn và "
                                + "copy nội dung Logs để gửi hỗ trợ.")));

        list.add(new Section("7. Request và quota", null,
                item("Quota trong ngày",
                        "Mỗi tài khoản có số request tối đa mỗi ngày. Quota được làm mới mỗi ngày đúng giờ gói RapidAPI của "
                                + "tài khoản được làm mới (theo giờ đăng ký gói RapidAPI, không phải 0h). "
                                + "Hết quota thì Search, Run, Run Local Product và chrome extension tạm dừng, cả 4 block ở Bảng "
                                + "điều khiển bị khoá. Tool hỏi lại server mỗi 10 phút (không tốn request); có quota thì mở "
                                + "khoá và tự chạy tiếp (xem ô Tự chạy tiếp)."),
                item("Search tốn bao nhiêu request?",
                        "Mỗi trang kết quả AliExpress (khoảng 60 sản phẩm, tính cả sản phẩm bị bộ lọc bỏ) tốn dao động từ 1 - 4 request (đa số là 1,2). "
                                + "Thỉnh thoảng 1 trang tốn thêm 1-2 request khi AliExpress trả lỗi và tool phải gọi lại."),
                item("Run, Run Local Product, Start tốn bao nhiêu request?",
                        "Mỗi sản phẩm chưa có trong cache thường tốn 1 - 6 (đa số là 1,2,3, nếu không lấy được thông tin bằng api của dropship aliex "
                                + " thì mới tốn nhiều request do phải dùng api cũ). Sản phẩm lấy từ cache không tốn request (trừ khi tick Ignore Cache)."),
                item("Không tốn request",
                        "Tải lại lịch sử search, ghi nốt sản phẩm vào file, đếm file, mở thư mục.")));

        list.add(new Section("8. Câu hỏi thường gặp", null,
                item("Mở app thấy tool tự chạy, Log báo \"Đã tải lại lịch sử search gần nhất\"?",
                        "Tool đang mở lại lượt tìm gần nhất để ghi nốt sản phẩm chưa ghi vào file. Việc này không tìm thêm "
                                + "và không tốn request. Nếu lượt tìm đã dừng và đã ghi đủ, tool chỉ hiện lại thông tin, không "
                                + "chạy gì."),
                item("Muốn tìm thêm cho từ khóa đã Search?",
                        "Giữ nguyên từ khóa, thị trường và bộ lọc, bấm Search rồi chọn \"Chạy tiếp\"."),
                item("Nút Search bị mờ, không bấm được?",
                        "Do chưa kết nối server (xem dòng chữ cam), đang Run, hoặc đang tải lại lịch sử "
                                + "search lúc mới mở app. Đợi các việc đó xong là bấm được."),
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
