package com.phanduy.aliexscrap;

import com.phanduy.aliexscrap.controller.DownloadManager;
import com.phanduy.aliexscrap.utils.ThreadManager;
import com.phanduy.aliexscrap.utils.VersionUtils;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;

import java.io.IOException;

public class AliexScrapperClientApp extends Application {

    @Override
    public void start(Stage primaryStage) throws IOException {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/phanduy/aliexscrap/OldHomePanel.fxml"));
        Parent root = loader.load();

//        JMetro jMetro = new JMetro(Style.LIGHT); // hoặc Style.DARK
//        jMetro.setScene(new Scene(root, 500, 350)); // tạo scene có style

        primaryStage.setTitle("Aliexpress Scraper - version " + VersionUtils.getAppVersionFromResource());
        primaryStage.getIcons().add(new Image(getClass().getResourceAsStream("/image/aliexscrap.png")));
        // Màn hình chính (trái) + Search và Logs (phải): mở vừa nội dung, kéo rộng / hẹp thì chỉ Logs co giãn
        primaryStage.setScene(new Scene(root));
        primaryStage.show();
        // Rộng tối thiểu: Logs co từ 570 còn 240 -> vừa laptop 1366
        double frameW = primaryStage.getWidth() - primaryStage.getScene().getWidth();
        double frameH = primaryStage.getHeight() - primaryStage.getScene().getHeight();
        primaryStage.setMinWidth(Math.min(primaryStage.getWidth(), root.minWidth(-1) + frameW));
        primaryStage.setMinHeight(Math.min(primaryStage.getHeight(), root.minHeight(-1) + frameH));
        // Màn hình nhỏ hơn cửa sổ: thu cửa sổ lại cho vừa (không nhỏ hơn mức tối thiểu)
        javafx.geometry.Rectangle2D screen = javafx.stage.Screen.getPrimary().getVisualBounds();
        if (primaryStage.getWidth() > screen.getWidth()) {
            primaryStage.setWidth(Math.max(primaryStage.getMinWidth(), screen.getWidth()));
            primaryStage.setX(screen.getMinX());
        }
        if (primaryStage.getHeight() > screen.getHeight()) {
            primaryStage.setHeight(Math.max(primaryStage.getMinHeight(), screen.getHeight()));
            primaryStage.setY(screen.getMinY());
        }

        primaryStage.setOnCloseRequest(event -> {
            // Đóng socket connection trước khi thoát
            OldHomePanelController controller = OldHomePanelController.getInstance();
            if (controller != null) {
                controller.shutdownSearchPanel();
                controller.closeSocketConnection();
            }
            
            ThreadManager.getInstance().shutdown();
            DownloadManager.getInstance().shutDown();
            Platform.exit();
            System.exit(0);
        });
    }

    public static void main(String[] args) {
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try (java.io.FileWriter fw = new java.io.FileWriter("error.log", true)) {
                fw.write("Uncaught exception in thread " + t.getName() + ": " + e + "\n");
                for (StackTraceElement ste : e.getStackTrace()) {
                    fw.write("    at " + ste.toString() + "\n");
                }
                Throwable cause = e.getCause();
                while (cause != null) {
                    fw.write("Caused by: " + cause + "\n");
                    for (StackTraceElement ste : cause.getStackTrace()) {
                        fw.write("    at " + ste.toString() + "\n");
                    }
                    cause = cause.getCause();
                }
            } catch (Exception ex) {}
        });
        launch(AliexScrapperClientApp.class, args);
    }

    @Override
    public void stop() throws Exception {
        Platform.exit();
        System.exit(0);
    }
}
