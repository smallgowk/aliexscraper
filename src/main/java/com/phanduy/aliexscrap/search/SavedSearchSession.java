package com.phanduy.aliexscrap.search;

import java.util.ArrayList;
import java.util.List;

/**
 * Bản lưu trên đĩa của một lượt Search Products (mỗi job 1 file JSON), để tắt app rồi mở lại vẫn chạy tiếp:
 * job nào trên server, ghi file tới page mấy, id nào đã ghi (không ghi trùng), quảng cáo chưa ghi.
 */
public class SavedSearchSession {
    public int version = 1;
    public String jobId;
    public String keyword;
    /** Lựa chọn trên màn hình (US / SA). */
    public String regionOption;
    public String region;
    public String locale;
    public boolean choiceOnly;
    public boolean fourStarsUp;
    /** Output Folder lúc tìm; file nằm trong SearchResults / SearchResultAd của thư mục này. */
    public String outputFolder;
    public String filePrefix;
    /** Trạng thái job lần cuối biết được (RUNNING / PAUSED / CANCELLED) và lý do tạm dừng (DAILY_LIMIT...). */
    public String lastStatus;
    public String pauseReason;
    public List<String> seenIds = new ArrayList<>();
    public List<String> seenAdIds = new ArrayList<>();
    /** Dòng chưa đủ 60 để ghi file: {id, title, image, delivery, quality}. */
    public List<String[]> buffer = new ArrayList<>();
    /** Quảng cáo chưa ghi (ghi khi job dừng). */
    public List<String[]> adBuffer = new ArrayList<>();
    public int filePage;
    public int totalSaved;
    public int adFilePage;
    public int adSaved;
    public int filesWritten;
    public int itemCount;
    public long updatedAt;
}
