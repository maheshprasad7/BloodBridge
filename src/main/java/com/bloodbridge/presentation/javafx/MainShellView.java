package com.bloodbridge.presentation.javafx;

import com.bloodbridge.presentation.javafx.view.DashboardView;
import com.bloodbridge.presentation.javafx.view.DonorCoordinationView;
import com.bloodbridge.presentation.javafx.view.DonorPortalView;
import com.bloodbridge.presentation.javafx.view.HospitalsView;
import com.bloodbridge.presentation.javafx.view.InventoryView;
import com.bloodbridge.presentation.javafx.view.MatchingAllocationView;
import com.bloodbridge.presentation.javafx.view.RequestsView;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Main desktop application shell with fixed dark navy sidebar navigation
 * and single-window content switching.
 */
public final class MainShellView {

    public enum Page {
        DASHBOARD("Dashboard"),
        HOSPITALS("Hospitals"),
        INVENTORY("Blood Inventory"),
        REQUESTS("Blood Requests"),
        DONOR_PORTAL("Donor Portal"),
        DONOR_COORDINATION("Donor Coordination"),
        MATCHING("Matching & Allocation");

        private final String label;

        Page(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    private final AppContext appContext;
    private final AppSession session;
    private final Runnable onLogout;

    private final BorderPane root = new BorderPane();
    private final Map<Page, Button> navButtons = new LinkedHashMap<>();
    private final Label dbStatusLabel = new Label();

    public MainShellView(AppContext appContext, AppSession session, Runnable onLogout) {
        this.appContext = appContext;
        this.session = session;
        this.onLogout = onLogout;
    }

    public Parent build() {
        root.setLeft(buildSidebar());
        navigateTo(Page.DASHBOARD);
        return root;
    }

    private VBox buildSidebar() {
        VBox sidebar = new VBox(4);
        sidebar.getStyleClass().add("sidebar");
        sidebar.setPrefWidth(224);
        sidebar.setMinWidth(224);

        VBox brand = new VBox(2);
        brand.getStyleClass().add("sidebar-brand-box");
        Label brandTitle = new Label("BloodBridge");
        brandTitle.getStyleClass().add("sidebar-brand-title");
        Label brandSub = new Label("Operations Console");
        brandSub.getStyleClass().add("sidebar-brand-subtitle");
        brand.getChildren().addAll(brandTitle, brandSub);
        sidebar.getChildren().add(brand);

        VBox navContainer = new VBox(2);
        navContainer.setPadding(new Insets(10, 0, 10, 0));
        for (Page page : Page.values()) {
            Button btn = new Button(page.label());
            btn.getStyleClass().add("nav-button");
            btn.setMaxWidth(Double.MAX_VALUE);
            btn.setOnAction(e -> navigateTo(page));
            navButtons.put(page, btn);
            navContainer.getChildren().add(btn);
        }

        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);

        VBox footer = new VBox(8);
        footer.getStyleClass().add("sidebar-footer");
        Label operatorName = new Label(session.getOperatorName());
        operatorName.getStyleClass().add("sidebar-operator-name");
        Label operatorRole = new Label(session.getRoleLabel() + " (Demo)");
        operatorRole.getStyleClass().add("sidebar-operator-role");
        Label liveClockLabel = UiComponents.createLiveClockLabel("-fx-text-fill: #CBD5E1; -fx-font-size: 11px;");
        refreshDbStatusLabel();

        Button logoutBtn = new Button("Sign Out");
        logoutBtn.getStyleClass().add("sidebar-secondary-btn");
        logoutBtn.setMaxWidth(Double.MAX_VALUE);
        logoutBtn.setOnAction(e -> onLogout.run());

        Button exitBtn = new Button("Exit");
        exitBtn.getStyleClass().add("sidebar-secondary-btn");
        exitBtn.setMaxWidth(Double.MAX_VALUE);
        exitBtn.setOnAction(e -> Platform.exit());

        HBox footerActions = new HBox(8, logoutBtn, exitBtn);
        HBox.setHgrow(logoutBtn, Priority.ALWAYS);
        HBox.setHgrow(exitBtn, Priority.ALWAYS);

        footer.getChildren().addAll(operatorName, operatorRole, liveClockLabel, dbStatusLabel, footerActions);

        sidebar.getChildren().addAll(navContainer, spacer, footer);
        return sidebar;
    }

    public void navigateTo(Page page) {
        navButtons.forEach((p, btn) -> {
            btn.getStyleClass().remove("nav-button-active");
            if (p == page) {
                btn.getStyleClass().add("nav-button-active");
            }
        });
        refreshDbStatusLabel();

        Node content = switch (page) {
            case DASHBOARD -> new DashboardView(appContext, this::refreshDbStatusLabel).build();
            case HOSPITALS -> new HospitalsView(appContext, this::refreshDbStatusLabel).build();
            case INVENTORY -> new InventoryView(appContext, this::refreshDbStatusLabel).build();
            case REQUESTS -> new RequestsView(appContext, this::refreshDbStatusLabel).build();
            case MATCHING -> new MatchingAllocationView(appContext, session, this::refreshDbStatusLabel).build();
            case DONOR_PORTAL -> new DonorPortalView(appContext, this::refreshDbStatusLabel).build();
            case DONOR_COORDINATION -> new DonorCoordinationView(appContext, session, this::refreshDbStatusLabel).build();
        };
        root.setCenter(content);
    }

    private void refreshDbStatusLabel() {
        if (appContext.isDatabaseAvailable()) {
            dbStatusLabel.setText("DB: Connected");
            dbStatusLabel.setStyle("-fx-text-fill: #86EFAC; -fx-font-size: 11px;");
        } else {
            dbStatusLabel.setText("DB: Unavailable");
            dbStatusLabel.setStyle("-fx-text-fill: #FCA5A5; -fx-font-size: 11px;");
        }
    }
}
