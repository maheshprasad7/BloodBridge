package com.bloodbridge.presentation.javafx;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.util.Duration;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.function.Function;

/**
 * Reusable JavaFX UI factory helpers for status badges, banners, and confirmation dialogs.
 */
public final class UiComponents {

    private UiComponents() {
    }

    public static HBox createBanner(String styleClass, String message, Runnable onRetry) {
        HBox box = new HBox(12);
        box.getStyleClass().add(styleClass);
        box.setAlignment(Pos.CENTER_LEFT);

        Label label = new Label(message);
        label.setWrapText(true);
        HBox.setHgrow(label, Priority.ALWAYS);
        box.getChildren().add(label);

        if (onRetry != null) {
            Button retryBtn = new Button("Retry");
            retryBtn.getStyleClass().add("secondary-button");
            retryBtn.setOnAction(e -> onRetry.run());
            box.getChildren().add(retryBtn);
        }
        return box;
    }

    public static Region horizontalSpacer() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        return spacer;
    }

    /**
     * Creates a label showing the system's local date and time, updated every second
     * while attached to a JavaFX Scene.
     */
    public static Label createLiveClockLabel(String inlineStyle) {
        Label label = new Label(UiFormatters.formatLiveClock(LocalDateTime.now()));
        if (inlineStyle != null && !inlineStyle.isBlank()) {
            label.setStyle(inlineStyle);
        }
        Timeline timeline = new Timeline(new KeyFrame(
                Duration.seconds(1),
                e -> label.setText(UiFormatters.formatLiveClock(LocalDateTime.now()))
        ));
        timeline.setCycleCount(Animation.INDEFINITE);
        label.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene != null) {
                label.setText(UiFormatters.formatLiveClock(LocalDateTime.now()));
                timeline.play();
            } else {
                timeline.stop();
            }
        });
        return label;
    }

    public static boolean confirmAction(String title, String header, String content) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle(title);
        alert.setHeaderText(header);
        alert.setContentText(content);
        Optional<ButtonType> result = alert.showAndWait();
        return result.isPresent() && result.get() == ButtonType.OK;
    }

    public static void showErrorDialog(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    public static <T> TableColumn<T, String> badgeColumn(
            String title,
            double width,
            Function<T, String> textExtractor,
            Function<T, String> badgeStyleExtractor
    ) {
        TableColumn<T, String> col = new TableColumn<>(title);
        col.setPrefWidth(width);
        col.setCellValueFactory(cell ->
                new javafx.beans.property.SimpleStringProperty(textExtractor.apply(cell.getValue())));
        col.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null || getTableRow() == null || getTableRow().getItem() == null) {
                    setGraphic(null);
                    setText(null);
                    return;
                }
                T rowItem = getTableRow().getItem();
                Label badge = new Label(item);
                badge.getStyleClass().addAll("status-badge", badgeStyleExtractor.apply(rowItem));
                setGraphic(badge);
                setText(null);
            }
        });
        return col;
    }
}
