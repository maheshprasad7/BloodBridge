package com.bloodbridge.presentation.javafx;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.net.URL;

/**
 * JavaFX desktop entry point for BloodBridge.
 */
public class BloodBridgeApp extends Application {

    private final AppContext appContext = new AppContext();
    private Stage primaryStage;

    @Override
    public void start(Stage stage) {
        this.primaryStage = stage;
        appContext.refreshConnection();

        primaryStage.setTitle("BloodBridge — Blood Availability Coordination");
        primaryStage.setMinWidth(1040);
        primaryStage.setMinHeight(680);

        showLogin();
        primaryStage.show();
    }

    private void showLogin() {
        LoginView loginView = new LoginView(appContext, this::showMainShell);
        Scene scene = new Scene(loginView.build(), 1160, 740);
        applyStylesheet(scene);
        primaryStage.setScene(scene);
    }

    private void showMainShell(AppSession session) {
        MainShellView shell = new MainShellView(appContext, session, this::showLogin);
        Scene scene = new Scene(shell.build(), 1200, 760);
        applyStylesheet(scene);
        primaryStage.setScene(scene);
    }

    private void applyStylesheet(Scene scene) {
        URL cssUrl = BloodBridgeApp.class.getResource("/styles/bloodbridge.css");
        if (cssUrl != null) {
            scene.getStylesheets().add(cssUrl.toExternalForm());
        }
    }

    @Override
    public void stop() {
        appContext.shutdown();
    }
}
