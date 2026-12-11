package com.phanduy.aliexscrap.rewrite;

/** Tạo description cho 1 sản phẩm từ thông tin sản phẩm (tên, danh mục, các biến thể...). */
public interface DescriptionRewriter {

    /** Kết quả 1 lần tạo: text != null là thành công. */
    final class Result {
        public final String text;
        public final String error;
        /** Lỗi làm mọi sản phẩm sau cũng hỏng (chưa cài / chưa đăng nhập Claude Code, hết lượt dùng, sai model): dừng hẳn. */
        public final boolean fatal;

        private Result(String text, String error, boolean fatal) {
            this.text = text;
            this.error = error;
            this.fatal = fatal;
        }

        public static Result ok(String text) {
            return new Result(text, null, false);
        }

        public static Result failed(String error) {
            return new Result(null, error, false);
        }

        public static Result fatal(String error) {
            return new Result(null, error, true);
        }

        public boolean isOk() {
            return text != null;
        }
    }

    /** @param productInfo thông tin sản phẩm, mỗi dòng "Tên cột: giá trị" (biến thể gộp các giá trị khác nhau) */
    Result rewrite(String productInfo) throws InterruptedException;
}
