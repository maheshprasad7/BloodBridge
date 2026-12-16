package com.bloodbridge.presentation.javafx;

import com.bloodbridge.common.exception.ValidationException;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.function.Consumer;

/**
 * Demonstration operator sign-in screen.
 * Clearly labeled as a non-production demonstration entry screen because
 * authentication is out of scope for Stage 5.
 */
public final class LoginView {

    private final AppContext appContext;
    private final Consumer<AppSession> onSignIn;

    public LoginView(AppContext appContext, Consumer<AppSession> onSignIn) {
        this.appContext = appContext;
        this.onSignIn = onSignIn;
    }

    public Parent build() {
        StackPane root = new StackPane();
        root.setStyle("-fx-background-color: #F6F8FA;");
        root.setPadding(new Insets(24));

        VBox card = new VBox(0);
        card.getStyleClass().add("login-card");
        card.setMaxWidth(430);
        card.setMaxHeight(VBox.USE_PREF_SIZE);

        VBox header = new VBox(4);
        header.getStyleClass().add("login-header");
        Label title = new Label("BloodBridge");
        title.setStyle("-fx-text-fill: #FFFFFF; -fx-font-size: 20px; -fx-font-weight: bold;");
        Label subtitle = new Label("Blood Availability Coordination System");
        subtitle.setStyle("-fx-text-fill: #94A3B8; -fx-font-size: 12px;");
        Label liveClockLabel = UiComponents.createLiveClockLabel("-fx-text-fill: #CBD5E1; -fx-font-size: 11px;");
        header.getChildren().addAll(title, subtitle, liveClockLabel);

        VBox body = new VBox(12);
        body.setPadding(new Insets(20, 22, 22, 22));

        Label modeTitle = new Label("Demonstration Sign-In");
        modeTitle.getStyleClass().add("section-title");

        Label disclaimer = new Label(
                "Demo access only (no password authentication). "
                        + "Operator name is recorded on allocation actions."
        );
        disclaimer.getStyleClass().add("muted-label");
        disclaimer.setWrapText(true);

        Label operatorLabel = new Label("Operator Name *");
        TextField operatorField = new TextField("demo.coordinator");
        operatorField.setPromptText("Enter operator name");

        Label roleLabel = new Label("Demonstration Role");
        ComboBox<String> roleBox = new ComboBox<>();
        roleBox.getItems().addAll("Coordinator", "Hospital Staff", "Blood Bank Operator", "Donor");
        roleBox.setValue("Coordinator");
        roleBox.setMaxWidth(Double.MAX_VALUE);

        VBox statusContainer = new VBox(8);
        updateConnectionBanner(statusContainer);

        Label validationLabel = new Label();
        validationLabel.setStyle("-fx-text-fill: #B91C1C; -fx-font-size: 12px;");
        validationLabel.setWrapText(true);
        validationLabel.setVisible(false);
        validationLabel.setManaged(false);

        Button signInBtn = new Button("Open Workspace");
        signInBtn.getStyleClass().add("primary-button");
        signInBtn.setDefaultButton(true);

        Button testDbBtn = new Button("Retry DB Check");
        testDbBtn.getStyleClass().add("secondary-button");
        testDbBtn.setOnAction(e -> {
            testDbBtn.setDisable(true);
            appContext.getTaskRunner().run(
                    () -> {
                        appContext.refreshConnection();
                        return appContext.isDatabaseAvailable();
                    },
                    ok -> {
                        testDbBtn.setDisable(false);
                        updateConnectionBanner(statusContainer);
                    },
                    err -> {
                        testDbBtn.setDisable(false);
                        updateConnectionBanner(statusContainer);
                    }
            );
        });

        signInBtn.setOnAction(e -> {
            try {
                AppSession session = new AppSession(operatorField.getText(), roleBox.getValue());
                onSignIn.accept(session);
            } catch (ValidationException ex) {
                validationLabel.setText(ex.getMessage());
                validationLabel.setVisible(true);
                validationLabel.setManaged(true);
            }
        });

        HBox actions = new HBox(10, signInBtn, testDbBtn);
        actions.setAlignment(Pos.CENTER_LEFT);

        body.getChildren().addAll(
                modeTitle,
                disclaimer,
                operatorLabel,
                operatorField,
                roleLabel,
                roleBox,
                validationLabel,
                statusContainer,
                actions
        );

        card.getChildren().addAll(header, body);
        root.getChildren().add(card);
        return root;
    }

    private void updateConnectionBanner(VBox container) {
        container.getChildren().clear();
        if (appContext.isDatabaseAvailable()) {
            container.getChildren().add(
                    UiComponents.createBanner("banner-success", "MySQL connection verified.", null)
            );
        } else {
            String msg = appContext.getConnectionErrorMessage() != null
                    ? appContext.getConnectionErrorMessage()
                    : "Database connection unavailable.";
            container.getChildren().add(
                    UiComponents.createBanner("banner-warning", msg, null)
            );
        }
    }
}
