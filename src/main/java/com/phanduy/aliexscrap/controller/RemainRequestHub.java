package com.phanduy.aliexscrap.controller;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.IntConsumer;

/**
 * Số request còn lại trong ngày, dùng chung cho màn hình chính và Search Products.
 * Nguồn cập nhật: checkInfo (giá trị gốc), socket UPDATE_REQUEST, response của các API
 * (getProduct v2/v3, search crawl). Listener được gọi trên thread của nơi publish — UI tự Platform.runLater.
 */
public final class RemainRequestHub {

    private static final RemainRequestHub INSTANCE = new RemainRequestHub();

    private final List<IntConsumer> listeners = new CopyOnWriteArrayList<>();
    private volatile int current = -1;

    private RemainRequestHub() { }

    public static RemainRequestHub getInstance() {
        return INSTANCE;
    }

    public int get() {
        return current;
    }

    /** Giá trị gốc (vd checkInfo lúc mở app / sang ngày mới): ghi đè, kể cả khi lớn hơn giá trị cũ. */
    public void reset(int value) {
        current = Math.max(0, value);
        notifyListeners(current);
    }

    /**
     * Giá trị từ API / socket: chỉ nhận khi nhỏ hơn giá trị đang có (các response về không theo thứ tự,
     * giống cách màn hình chính xử lý UPDATE_REQUEST).
     */
    public synchronized void publish(int value) {
        if (value < 0) value = 0;
        if (current >= 0 && value >= current) return;
        current = value;
        notifyListeners(value);
    }

    public void addListener(IntConsumer listener) {
        listeners.add(listener);
        if (current >= 0) listener.accept(current);
    }

    public void removeListener(IntConsumer listener) {
        listeners.remove(listener);
    }

    private void notifyListeners(int value) {
        for (IntConsumer l : listeners) {
            try {
                l.accept(value);
            } catch (Exception ignore) { }
        }
    }
}
