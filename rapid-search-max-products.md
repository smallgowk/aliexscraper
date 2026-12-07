# Hướng dẫn: lấy được nhiều sản phẩm nhất theo một từ khóa

Tài liệu này dành cho client (aliexscraper). Chi tiết từng API (field, response, mã lỗi) xem trong [rapid-search-api.md](rapid-search-api.md).

---

## 1. Vì sao search thường không lấy hết được

| Giới hạn của Rapid (đã thử thực tế ngày 07/12/2026) | Hệ quả |
|---|---|
| Mỗi truy vấn chỉ xem được tối đa **60 trang × 20 sản phẩm ≈ 1.200 sản phẩm** | Một từ khóa có 100K kết quả thì cũng chỉ lấy được khoảng 1.200 sản phẩm nếu chỉ phân trang thường. |
| `totalResults` thay đổi giữa các lần gọi (cùng một truy vấn có lúc báo 163K, có lúc báo 754) | Không dùng được để biết "còn bao nhiêu" hay "đã lấy đủ chưa". |
| Mỗi trang trả từ 1 đến 20 sản phẩm, kể cả khi các trang sau vẫn còn dữ liệu | Không được dừng chỉ vì một trang có ít hơn 20 sản phẩm. |
| Đổi kiểu sort hoặc khoảng giá thì ra **một tập 1.200 sản phẩm khác** | Đây là cách để vượt qua giới hạn 1.200. |

**Kết luận:** muốn có nhiều sản phẩm thì phải chia truy vấn thành nhiều truy vấn nhỏ (theo sort và khoảng giá), mỗi truy vấn nhỏ lấy tối đa 60 trang, rồi gộp lại và loại trùng. API **Crawl** đã làm sẵn toàn bộ việc này ở server.

---

## 2. Cách khuyến nghị: dùng Crawl

### 2.1 Server làm gì

1. Chạy từ khóa không lọc với 4 kiểu sort: `default`, `salesDesc`, `priceAsc`, `priceDesc`.
2. Chạy từ khóa theo từng khoảng giá: 0–1, 1–2, 2–3, 3–4, 4–5, 5–7, 7–10, 10–15, 15–20, 20–30, 30–50, 50–80, 80–120, 120–200, 200+.
3. Khoảng giá nào đã lấy đủ 60 trang mà vẫn còn sản phẩm mới thì **chia đôi tiếp**. Khoảng giá mở (200+) thì nhân đôi: 200–400, 400+.
   Khi khoảng giá đã hẹp tới 0,02 thì không chia nữa, mà chạy lại khoảng đó với 3 kiểu sort còn lại.
4. Một truy vấn nhỏ được coi là hết khi gặp 2 trang rỗng liên tiếp, hoặc 5 trang liên tiếp không có sản phẩm mới.
5. Mọi sản phẩm được loại trùng theo `itemId` và lưu vào MongoDB.

Client **không cần** tự chia khoảng giá hay sort. Hơn nữa API search đồng bộ không có tham số lọc giá, nên chỉ Crawl làm được việc chia này.

### 2.2 Các bước tích hợp

```
1. crawl/start   { query, region, locale, currency, maxRequests, parallelism }
2. Poll crawl/status mỗi 3–5 giây → hiển thị itemCount, requestsUsed, remainRequest
3. Lấy sản phẩm dần qua crawl/items (pageSize 500–1000) → loại trùng theo itemId ở client
4. Job dừng:
   - DONE      → lấy hết items, xong
   - PAUSED    → đọc message:
       • "Request budget used up…" → muốn lấy thêm thì gọi crawl/resume với maxRequests mới
       • "Quá hạn request trong 1 ngày!…" → đợi sang ngày mới rồi resume
       • lỗi liên tiếp hoặc server restart → resume
   - CANCELLED → dừng hẳn
5. Sau khi job dừng, lấy lại các trang items cuối một lần nữa để không sót sản phẩm
```

### 2.3 Chọn `maxRequests` (ngân sách)

Kết quả đo thực tế với một từ khóa phổ biến: **983 sản phẩm không trùng với 62 request**, tức khoảng 16 sản phẩm mỗi request ở giai đoạn đầu. Càng về sau, số sản phẩm mới trên mỗi request càng giảm vì trùng lặp nhiều hơn.

| Mục tiêu | `maxRequests` gợi ý |
|---|---|
| Xem nhanh, khoảng 1.000 sản phẩm | 60–100 |
| Vài nghìn sản phẩm | 300–500 (mặc định là 500) |
| Lấy tối đa | Bắt đầu với 500–1000, xem số sản phẩm mới trên mỗi request rồi `resume` dần |

**Mẹo tiết kiệm:** theo dõi `itemCount` theo `requestsUsed`. Khi một lần resume 200 request chỉ ra thêm vài chục sản phẩm, nghĩa là từ khóa đã gần cạn. Lúc đó nên dừng (cancel) thay vì resume tiếp.

Ngân sách này cũng bị giới hạn bởi quota ngày của owner (`remainRequest`). Nên đặt `maxRequests` không vượt quá `remainRequest`, để không phải tự dừng giữa chừng.

### 2.4 Chọn `parallelism`

- Mặc định là **3**, đo được khoảng 1 request mỗi giây.
- Tối đa là 5. Tăng lên có thể bị Rapid trả 429 (rate limit). Server sẽ tự retry, nhưng **lần retry vẫn bị tính vào quota**.
- Nếu `status` báo lỗi nhiều (job PAUSED vì "empty/failed pages in a row"), hãy resume với `parallelism` = 1–2.

### 2.5 Giới hạn cần biết

- Server chạy tối đa **3 job cùng lúc**. Nếu đã đủ, `start` trả 400 với message `too many crawl jobs running`. Client nên xếp hàng các từ khóa rồi chạy lần lượt.
- `requestsUsed` có thể vượt `maxRequests` vài request, và quota ngày cũng có thể vượt vài request, vì các luồng chạy song song.
- Không thể đảm bảo lấy được 100% sản phẩm của AliExpress: chỉ lấy được những gì Rapid search trả về. Với từ khóa rất rộng (hàng trăm nghìn kết quả), Crawl lấy được nhiều hơn rất nhiều so với 1.200, nhưng vẫn không lấy được hết.

---

## 3. Mở rộng thêm ở phía client

Crawl đã vắt kiệt **một** bộ (từ khóa, region, locale). Muốn thêm nữa thì client có thể chạy thêm các job khác rồi gộp lại, loại trùng theo `itemId`:

1. **Biến thể từ khóa** (cách hiệu quả nhất): từ đồng nghĩa, số ít/số nhiều, thêm thuộc tính.
   Ví dụ: `phone case` → `phone cover`, `iphone 15 case`, `silicone phone case`, `magnetic phone case`…
   Các từ khóa dài (long-tail) thường trả ra những sản phẩm mà từ khóa gốc không với tới.
2. **Region/locale khác** (`US`, `ES/es_ES/EUR`, `FR/fr_FR/EUR`, …): kết quả xếp hạng theo từng thị trường nên có thể khác nhau.
   ⚠ Chưa đo xem mức trùng lặp giữa các region là bao nhiêu, nên hãy thử với một ngân sách nhỏ trước.
   Lưu ý: giá trả về theo `currency` của job, nên khi gộp nhiều region thì phải giữ lại currency của từng sản phẩm.
3. **Loại trùng khi gộp:** cùng một `itemId` có thể xuất hiện ở nhiều job. Hai dạng ID (`3256…` và `1005…`) có thể là cùng một sản phẩm, nên nếu cần chính xác thì so thêm `itemUrl` hoặc `title`.

Gợi ý luồng ở client:

```
danh sách từ khóa (gốc + biến thể) × danh sách region
   → xếp hàng, chạy tối đa 3 job một lúc
   → mỗi job: start → poll → lấy items
   → gộp vào bảng chung theo itemId (bỏ trùng)
   → dừng khi hết danh sách hoặc remainRequest gần hết
```

---

## 4. Khi nào dùng search thường thay vì Crawl

| Nhu cầu | Dùng |
|---|---|
| Xem nhanh top sản phẩm của một từ khóa, hoặc theo một kiểu sort cụ thể | `/pltool/rapid/search` (1 trang) |
| Lấy vài trăm đến 1.200 sản phẩm đầu, có kết quả ngay trong 1 lần gọi | `/pltool/rapid/search/pages` (tối đa 20 trang mỗi lần gọi; muốn lấy tiếp thì gọi lại với `page = nextPage`) |
| Lấy nhiều nhất có thể | **Crawl** |

Một mẹo khi dùng search thường: nếu gọi `/search/pages` với cả 4 kiểu `sort` (mỗi kiểu tối đa 60 trang) rồi gộp và loại trùng, thì sẽ được nhiều hơn 1.200 sản phẩm. Nhưng cách này vẫn kém Crawl nhiều, vì không chia theo khoảng giá được.

---

## 5. Chi phí và quota (tóm tắt)

- Mỗi trang thường tốn 1 request. Server tính dư khi phải fallback sang endpoint khác hoặc retry 429, để tránh vượt limit.
- Quota ngày tính chung với các API `rapid/getProduct/v2`. Sản phẩm lấy bằng Crawl cũng trừ vào quota đó, nên cần cân đối với việc lấy chi tiết sản phẩm sau này.
- Theo dõi `remainRequest` trong response, trong `status` của job, hoặc qua websocket `UPDATE_REQUEST`.
