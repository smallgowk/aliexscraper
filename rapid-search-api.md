# Hướng dẫn tích hợp API Search AliExpress (Rapid)

Tài liệu cho client (aliexscraper) tích hợp các API tìm sản phẩm AliExpress theo từ khóa, khu vực (region) và ngôn ngữ (locale).

Có 2 nhóm API:

| Nhóm | Dùng khi | Endpoint |
|---|---|---|
| **Search** (đồng bộ) | Lấy 1 trang hoặc vài trang kết quả ngay trong 1 lần gọi | `/pltool/rapid/search`, `/pltool/rapid/search/pages` |
| **Crawl** (chạy nền) | Muốn lấy **nhiều nhất có thể** sản phẩm của 1 từ khóa (vài nghìn đến hàng chục nghìn sản phẩm) | `/pltool/rapid/search/crawl/*` |

- Base path: `{host}/api/v1/`
- Tất cả đều là `POST`, body JSON (`Content-Type: application/json`).
- HTTP status luôn là **200**, trừ một trường hợp: cập nhật quota thất bại thì trả **503** (xem mục 1.3). Kết quả thật nằm ở field `status` trong body.

---

## 1. Quy tắc chung

### 1.1 Response wrapper

Mọi API đều trả cùng một cấu trúc, giống `ApiResponse` hiện có ở client:

```json
{
  "status": 200,
  "message": null,
  "error": null,
  "requestCount": 1234,
  "remainRequest": 8766,
  "data": { ... }
}
```

| Field | Ý nghĩa |
|---|---|
| `status` | `200` là thành công. `400` là lỗi đầu vào hoặc không có kết quả; xem `message`. `503` là lỗi cập nhật quota. |
| `message` | Thông báo lỗi dễ đọc, nếu có. |
| `requestCount` | **Tổng số request Rapid của owner trong ngày**, sau khi đã cộng lần gọi này. |
| `remainRequest` | Số request còn lại trong ngày: `maxProduct - requestCount`. |
| `data` | Nội dung riêng của từng API (mô tả ở dưới). |

### 1.2 Đếm request (giống `rapid/getProduct/v2`)

- Mọi request phải gửi `diskSerialNumber` và `module`. Server gọi `checkSerial` giống các API V2.
- Quota tính theo ngày (`yyyyMMdd`) trên Firebase, chung với các API V2. Search và getProduct cùng trừ vào một quota.
- Mỗi lần gọi Rapid tính là 1 request, kể cả khi server tự retry hoặc chuyển sang endpoint dự phòng. Vì vậy 1 trang có thể tốn hơn 1 request.
- Sau mỗi lần trừ quota, server broadcast websocket `{action: "UPDATE_REQUEST", owner, remainRequest}`, giống V2. Client có thể tiếp tục dùng `crawlProcessListener.updateRemainRequest(...)` như hiện tại.

### 1.3 Các trường hợp bị từ chối

| Trường hợp | Response |
|---|---|
| Serial không hợp lệ hoặc hết hạn | `status: 200`, `data` là `BaseResModel` với `resultCode` khác thành công, `message` lấy từ `checkSerial`. Xử lý giống API V2. |
| Hết quota trong ngày | `status: 200`, `message: "Quá hạn request trong 1 ngày!"`, `data.resultCode = -12` (`PRODUCT_LIMIT_IN_DAY`). Server broadcast websocket `{action: "LIMITED", owner}`. |
| Cập nhật quota Firebase thất bại | HTTP **503**, `status: 503`, `message` chứa lỗi. |
| Thiếu `query`, `page > 60`, không có Rapid key | `status: 400` và `message`. |

> Khi `data` là `BaseResModel` (bị từ chối), nó **không** có dạng kết quả search. Client cần kiểm tra `message` hoặc `data.resultCode` trước khi parse `data`.

---

## 2. Search đồng bộ

### 2.1 Request chung (`RapidSearchReq`)

```json
{
  "diskSerialNumber": "XXXX",
  "module": "aliexscraper",
  "query": "phone case",
  "region": "US",
  "locale": "en_US",
  "currency": "USD",
  "sort": "default",
  "page": 1,
  "maxPages": 5
}
```

| Field | Bắt buộc | Mặc định | Ghi chú |
|---|---|---|---|
| `diskSerialNumber` | ✔ | | |
| `module` | ✔ | | Giống giá trị đang gửi cho các API V2. |
| `query` | ✔ | | Từ khóa. |
| `region` | | `US` | Mã quốc gia: `US`, `ES`, `FR`, `DE`, … |
| `locale` | | `en_US` | Ví dụ `es_ES`, `fr_FR`. |
| `currency` | | `USD` | Ví dụ `EUR`. |
| `sort` | | `default` | `default` \| `salesDesc` \| `priceAsc` \| `priceDesc` |
| `page` | | `1` | Bắt đầu từ 1, tối đa **60**. |
| `maxPages` | | `5` | Chỉ dùng cho `/search/pages`, tối đa 20. |

### 2.2 `POST /api/v1/pltool/rapid/search`: lấy 1 trang

Trả về 1 trang, tối đa 20 sản phẩm. Thường tốn 1 request.

### 2.3 `POST /api/v1/pltool/rapid/search/pages`: lấy nhiều trang liên tiếp

Lấy từ `page` đến `page + maxPages - 1` và dừng sớm khi hết trang. Sản phẩm đã được loại trùng theo `itemId`. Mỗi trang tốn khoảng 1 request và mất khoảng 2 giây, nên gọi 20 trang có thể mất khoảng 40 giây. Client cần đặt timeout đủ dài.

### 2.4 `data` của search (`RapidSearchPageResponse`)

```json
{
  "query": "phone case",
  "region": "US",
  "locale": "en_US",
  "currency": "USD",
  "sort": "default",
  "page": 1,
  "lastPage": 3,
  "nextPage": 4,
  "pageSize": 20,
  "totalResults": 163000,
  "totalPages": 60,
  "hasNext": true,
  "endpoint": "item_search_2",
  "error": null,
  "requestsUsed": 3,
  "items": [
    {
      "itemId": "1005006123456789",
      "title": "Shockproof Phone Case ...",
      "image": "https://ae01.alicdn.com/kf/....jpg",
      "itemUrl": "https://www.aliexpress.com/item/1005006123456789.html",
      "price": null,
      "promotionPrice": 2.35,
      "sales": "5000+",
      "averageStarRate": 4.7
    }
  ]
}
```

| Field | Ghi chú |
|---|---|
| `page` / `lastPage` | Trang đầu tiên và trang cuối cùng đã lấy được trong lần gọi này. |
| `nextPage` | Trang cần gọi tiếp. `0` nghĩa là đã hết. |
| `hasNext` | Còn trang tiếp hay không. |
| `totalResults` | **Chỉ mang tính tham khảo.** Rapid trả số này không ổn định giữa các lần gọi. |
| `totalPages` | Tối đa 60, vì API chỉ cho xem tối đa khoảng 60 trang. |
| `requestsUsed` | Số request Rapid đã tốn cho lần gọi này. |
| `items[].price` | Thường là `null`. **Giá thật nằm ở `promotionPrice`.** |
| `items[].itemId` | Có thể có dạng `3256…` hoặc `1005…`. |

**Lưu ý khi phân trang:**
- Mỗi trang có thể trả từ 1 đến 20 sản phẩm, kể cả khi các trang sau vẫn còn dữ liệu. Không dùng "ít hơn 20 sản phẩm" làm điều kiện dừng. Hãy dừng theo `hasNext` hoặc `nextPage == 0`.
- Một truy vấn chỉ xem được tối đa khoảng **60 trang (khoảng 1.200 sản phẩm)**. Nếu cần nhiều hơn, dùng Crawl.

**Ví dụ lặp trang ở client:**

```java
int page = 1;
while (page > 0) {
    req.page = page;
    req.maxPages = 10;
    ApiResponse res = api.searchPages(req);
    if (res.status != 200) break;            // lỗi, hết quota (kiểm tra message)
    listener.updateRemainRequest(res.remainRequest);
    handle(res.data.items);
    page = res.data.nextPage;                // 0 = hết
}
```

---

## 3. Crawl chạy nền (lấy tối đa sản phẩm theo từ khóa)

Server tự chia từ khóa thành nhiều "lát" (slice): 4 kiểu sort, sau đó chia theo khoảng giá và tiếp tục chia nhỏ khoảng giá còn nhiều kết quả. Server lấy từng trang của mỗi slice và loại trùng theo `itemId`, rồi lưu kết quả vào MongoDB. Client chỉ cần **start, poll status, rồi lấy items theo trang**.

Thực tế: khoảng 1 request cho mỗi 15–20 sản phẩm mới ở giai đoạn đầu, càng về sau càng ít sản phẩm mới hơn. Tốc độ khoảng 1 request/giây với 3 luồng.

### 3.1 Request chung (`RapidSearchCrawlReq`)

| Field | Dùng cho | Mặc định | Ghi chú |
|---|---|---|---|
| `diskSerialNumber` | start, resume | | Bắt buộc. |
| `module` | start, resume | | Bắt buộc, giống V2. |
| `query` | start | | Bắt buộc. |
| `region` / `locale` / `currency` | start | `US` / `en_US` / `USD` | |
| `maxRequests` | start, resume | `500` | Ngân sách request của job. Khi resume, đây là số request **cộng thêm**. Tối đa 20000 cho mỗi lần. |
| `parallelism` | start, resume | `3` | Số trang lấy song song, tối đa 5. |
| `jobId` | status, resume, cancel, items | | |
| `page`, `pageSize` | items | `0`, `100` | `page` bắt đầu từ **0**. `pageSize` tối đa 1000. |

### 3.2 `POST /api/v1/pltool/rapid/search/crawl/start`

```json
{ "diskSerialNumber": "XXXX", "module": "aliexscraper", "query": "phone case",
  "region": "US", "locale": "en_US", "currency": "USD", "maxRequests": 1000 }
```

API trả về ngay `data` là job (xem 3.7). Lưu lại `data.id` để dùng làm `jobId`.
Ở response này, `requestCount` và `remainRequest` là quota **tại thời điểm start**. Sau đó job tự trừ quota cho từng trang và broadcast `UPDATE_REQUEST`.
Server chạy tối đa 3 job cùng lúc. Nếu đã đủ 3 job, API trả `status: 400` với message `too many crawl jobs running`.

### 3.3 `POST /api/v1/pltool/rapid/search/crawl/status`

```json
{ "jobId": "..." }
```

Trả về job với tiến độ hiện tại. Nên poll mỗi 3–5 giây. Có thể poll và gọi `items` trong lúc job đang chạy.

### 3.4 `POST /api/v1/pltool/rapid/search/crawl/items`

```json
{ "jobId": "...", "page": 0, "pageSize": 500 }
```

`data`:

```json
{
  "jobId": "...",
  "page": 0,
  "pageSize": 500,
  "totalItems": 983,
  "totalPages": 2,
  "items": [
    { "id": "<jobId>_1005006123456789", "jobId": "...", "itemId": "1005006123456789",
      "title": "...", "image": "...", "itemUrl": "...", "price": null, "promotionPrice": 2.35,
      "sales": "5000+", "averageStarRate": 4.7, "foundBy": "default [2.0 - 3.0]",
      "createDate": "2026-12-07T08:00:00.000+0000" }
  ]
}
```

Items được sắp theo thời điểm tìm thấy. Có thể lấy dần trong lúc job đang chạy, nhưng vì các luồng ghi song song nên thứ tự ở cuối danh sách có thể thay đổi nhẹ. Vì vậy client nên **loại trùng theo `itemId`**, và sau khi job kết thúc (`DONE`, `PAUSED` hoặc `CANCELLED`) nên lấy lại một lượt các trang cuối để không bỏ sót item nào.

### 3.5 `POST /api/v1/pltool/rapid/search/crawl/resume`

```json
{ "jobId": "...", "diskSerialNumber": "XXXX", "module": "aliexscraper", "maxRequests": 1000 }
```

Chỉ resume được job đang ở trạng thái `PAUSED`. API kiểm tra serial và quota giống lúc start, sau đó cộng thêm `maxRequests` vào ngân sách. Các sản phẩm đã lấy trước đó không bị lấy lại.

### 3.6 `POST /api/v1/pltool/rapid/search/crawl/cancel`

```json
{ "jobId": "..." }
```

Dừng job và giữ lại các sản phẩm đã lấy. Job chuyển sang `CANCELLED` và không resume được nữa.

### 3.7 `data` của job (`RapidSearchCrawlJob`)

```json
{
  "id": "675400...",
  "diskSerialNumber": "XXXX",
  "owner": "abc",
  "query": "phone case", "region": "US", "locale": "en_US", "currency": "USD",
  "status": "RUNNING",
  "message": null,
  "maxRequests": 1000,
  "requestsUsed": 312,
  "parallelism": 3,
  "itemCount": 4870,
  "pagesFetched": 310,
  "slicesDone": 9,
  "slicesSplit": 2,
  "todayRequestCount": 5321,
  "remainRequest": 4679,
  "slices": [ { "sort": "default", "minPrice": 3.0, "maxPrice": 4.0, "nextPage": 12, ... } ],
  "createDate": "...", "updateDate": "...", "finishDate": null
}
```

| `status` | Ý nghĩa | Client nên làm gì |
|---|---|---|
| `RUNNING` | Đang chạy | Tiếp tục poll. |
| `PAUSED` | Dừng tạm. Lý do nằm trong `message`: hết ngân sách `maxRequests`, **hết quota ngày** ("Quá hạn request trong 1 ngày! …"), lỗi cập nhật quota, server restart, hoặc lỗi liên tiếp | Gọi `resume` khi muốn chạy tiếp. Nếu dừng vì hết quota ngày thì đợi sang ngày mới. |
| `DONE` | Đã lấy hết những gì Rapid cho phép | Lấy `items`. |
| `CANCELLED` | Đã hủy | |

- `itemCount` là số sản phẩm **không trùng** đã thu được.
- `requestsUsed` có thể vượt `maxRequests` một chút, do các luồng chạy song song và do retry.
- `todayRequestCount` và `remainRequest` là quota ngày của owner sau trang gần nhất.

### 3.8 Luồng gợi ý ở client

```
start ──► poll status (3–5s) ──► (tuỳ chọn) gọi items để lấy dần
            │
            ├─ RUNNING   → tiếp tục poll
            ├─ PAUSED    → hiển thị message; cho người dùng bấm "Tiếp tục" (resume)
            ├─ DONE      → lấy hết items
            └─ CANCELLED → kết thúc
```

---

## 4. Ghi chú khác

- Endpoint Rapid phía sau: server dùng `item_search_2` (ổn định nhất, hỗ trợ region/locale/currency), và tự chuyển sang `item_search_3` khi lỗi. Endpoint cũ `pltool/rapid/getProduct/v2/search` dùng `item_search_5`, hiện đang lỗi, nên chuyển sang các API mới ở đây.
- Từ request thứ 15000 trong ngày, server tự dùng Rapid key dự phòng, giống V2. Client không cần làm gì.
- Khi Rapid trả lỗi 429 (rate limit), server tự retry tối đa 3 lần. Các lần retry vẫn được tính vào quota.
