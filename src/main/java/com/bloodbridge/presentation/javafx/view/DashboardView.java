package com.bloodbridge.presentation.javafx.view;

import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.RequestStatus;
import com.bloodbridge.domain.model.BloodRequest;
import com.bloodbridge.domain.model.Hospital;
import com.bloodbridge.domain.model.InventorySummary;
import com.bloodbridge.presentation.javafx.AppContext;
import com.bloodbridge.presentation.javafx.UiComponents;
import com.bloodbridge.presentation.javafx.UiFormatters;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Operational overview dashboard showing live counts, recent requests,
 * and blood-group inventory summary derived from backend services.
 */
public final class DashboardView {

    private final AppContext appContext;
    private final Runnable onStatusChanged;

    private final VBox bannerBox = new VBox();
    private final Label activeHospitalsValue = new Label("-");
    private final Label availableUnitsValue = new Label("-");
    private final Label pendingRequestsValue = new Label("-");
    private final Label partialRequestsValue = new Label("-");
    private final TableView<BloodRequest> recentRequestsTable = new TableView<>();
    private final TableView<BloodGroupCountRow> groupSummaryTable = new TableView<>();
    private final Map<Long, String> hospitalNames = new HashMap<>();

    public DashboardView(AppContext appContext, Runnable onStatusChanged) {
        this.appContext = appContext;
        this.onStatusChanged = onStatusChanged;
    }

    public Node build() {
        VBox root = new VBox(16);
        root.getStyleClass().add("page-container");

        Label title = new Label("Dashboard");
        title.getStyleClass().add("page-title");

        Button refreshBtn = new Button("Refresh");
        refreshBtn.getStyleClass().add("secondary-button");
        refreshBtn.setOnAction(e -> reloadWithReconnect());

        HBox header = new HBox(12, title, UiComponents.horizontalSpacer(), refreshBtn);
        header.setAlignment(Pos.CENTER_LEFT);

        HBox statsRow = new HBox(12,
                statCard("Active Hospitals", activeHospitalsValue, false),
                statCard("Available Units", availableUnitsValue, true),
                statCard("Pending Requests", pendingRequestsValue, false),
                statCard("Partially Fulfilled", partialRequestsValue, false)
        );

        configureRecentRequestsTable();
        configureGroupSummaryTable();

        VBox leftPanel = new VBox(10);
        leftPanel.getStyleClass().add("panel");
        Label recentLabel = new Label("Recent Blood Requests");
        recentLabel.getStyleClass().add("section-title");
        VBox.setVgrow(recentRequestsTable, Priority.ALWAYS);
        leftPanel.getChildren().addAll(recentLabel, recentRequestsTable);
        HBox.setHgrow(leftPanel, Priority.ALWAYS);

        VBox rightPanel = new VBox(10);
        rightPanel.getStyleClass().add("panel");
        rightPanel.setPrefWidth(290);
        rightPanel.setMinWidth(260);
        Label summaryLabel = new Label("Units by Blood Group");
        summaryLabel.getStyleClass().add("section-title");
        VBox.setVgrow(groupSummaryTable, Priority.ALWAYS);
        rightPanel.getChildren().addAll(summaryLabel, groupSummaryTable);

        HBox contentRow = new HBox(14, leftPanel, rightPanel);
        VBox.setVgrow(contentRow, Priority.ALWAYS);

        root.getChildren().addAll(header, bannerBox, statsRow, contentRow);
        loadData();
        return root;
    }

    private VBox statCard(String labelText, Label valueLabel, boolean accent) {
        VBox card = new VBox(4);
        card.getStyleClass().add("stat-card");
        HBox.setHgrow(card, Priority.ALWAYS);
        Label title = new Label(labelText);
        title.getStyleClass().add("stat-label");
        valueLabel.getStyleClass().add(accent ? "stat-value-accent" : "stat-value");
        card.getChildren().addAll(title, valueLabel);
        return card;
    }

    private void configureRecentRequestsTable() {
        recentRequestsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        recentRequestsTable.setPlaceholder(new Label("No blood requests found."));

        TableColumn<BloodRequest, String> codeCol = new TableColumn<>("Code");
        codeCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getRequestCode()));

        TableColumn<BloodRequest, String> hospitalCol = new TableColumn<>("Hospital");
        hospitalCol.setCellValueFactory(c -> new SimpleStringProperty(
                hospitalNames.getOrDefault(c.getValue().getHospitalId(), "#" + c.getValue().getHospitalId())));

        TableColumn<BloodRequest, String> groupCol = new TableColumn<>("Group");
        groupCol.setCellValueFactory(c -> new SimpleStringProperty(
                UiFormatters.formatBloodGroup(c.getValue().getBloodGroup())));

        TableColumn<BloodRequest, String> compCol = new TableColumn<>("Component");
        compCol.setCellValueFactory(c -> new SimpleStringProperty(
                UiFormatters.formatComponent(c.getValue().getComponent())));

        TableColumn<BloodRequest, String> qtyCol = new TableColumn<>("Fulfilled");
        qtyCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getFulfilledUnits() + " / " + c.getValue().getRequestedUnits()));

        TableColumn<BloodRequest, String> statusCol = UiComponents.badgeColumn(
                "Status", 110,
                r -> UiFormatters.formatRequestStatus(r.getStatus()),
                r -> switch (r.getStatus()) {
                    case FULFILLED -> "badge-success";
                    case PARTIALLY_FULFILLED -> "badge-info";
                    case PENDING -> "badge-warning";
                    case CANCELLED -> "badge-danger";
                }
        );

        recentRequestsTable.getColumns().setAll(List.of(codeCol, hospitalCol, groupCol, compCol, qtyCol, statusCol));
    }

    private void configureGroupSummaryTable() {
        groupSummaryTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        groupSummaryTable.setPlaceholder(new Label("No inventory records."));

        TableColumn<BloodGroupCountRow, String> groupCol = new TableColumn<>("Blood Group");
        groupCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().bloodGroup()));

        TableColumn<BloodGroupCountRow, String> countCol = new TableColumn<>("Total Units");
        countCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().count())));

        groupSummaryTable.getColumns().setAll(List.of(groupCol, countCol));
    }

    private void reloadWithReconnect() {
        bannerBox.getChildren().clear();
        appContext.getTaskRunner().run(
                () -> {
                    appContext.refreshConnection();
                    return loadSnapshot();
                },
                this::applySnapshot,
                this::showError
        );
    }

    private void loadData() {
        if (!appContext.isDatabaseAvailable()) {
            showOfflineState(appContext.getConnectionErrorMessage());
            return;
        }
        appContext.getTaskRunner().run(
                this::loadSnapshot,
                this::applySnapshot,
                this::showError
        );
    }

    private DashboardSnapshot loadSnapshot() {
        List<Hospital> hospitals = appContext.getHospitalService().getAllHospitals();
        InventorySummary summary = appContext.getInventoryService().getInventorySummary();
        List<BloodRequest> requests = appContext.getRequestService().getAllRequests();
        return new DashboardSnapshot(hospitals, summary, requests);
    }

    private void applySnapshot(DashboardSnapshot snapshot) {
        onStatusChanged.run();
        bannerBox.getChildren().clear();
        hospitalNames.clear();
        long activeHospitals = 0;
        for (Hospital h : snapshot.hospitals()) {
            hospitalNames.put(h.getId(), h.getName());
            if (h.isActive()) {
                activeHospitals++;
            }
        }

        long pending = snapshot.requests().stream()
                .filter(r -> r.getStatus() == RequestStatus.PENDING).count();
        long partial = snapshot.requests().stream()
                .filter(r -> r.getStatus() == RequestStatus.PARTIALLY_FULFILLED).count();

        activeHospitalsValue.setText(String.valueOf(activeHospitals));
        availableUnitsValue.setText(String.valueOf(snapshot.summary().availableUnits()));
        pendingRequestsValue.setText(String.valueOf(pending));
        partialRequestsValue.setText(String.valueOf(partial));

        List<BloodRequest> recent = snapshot.requests().stream().limit(12).toList();
        recentRequestsTable.setItems(FXCollections.observableArrayList(recent));

        List<BloodGroupCountRow> rows = java.util.Arrays.stream(BloodGroup.values())
                .map(bg -> new BloodGroupCountRow(
                        bg.displayLabel(),
                        snapshot.summary().unitsByBloodGroup().getOrDefault(bg, 0L)
                ))
                .toList();
        groupSummaryTable.setItems(FXCollections.observableArrayList(rows));
    }

    private void showError(Throwable error) {
        showOfflineState(UiFormatters.toUserFriendlyError(error));
    }

    private void showOfflineState(String message) {
        onStatusChanged.run();
        activeHospitalsValue.setText("-");
        availableUnitsValue.setText("-");
        pendingRequestsValue.setText("-");
        partialRequestsValue.setText("-");
        recentRequestsTable.getItems().clear();
        groupSummaryTable.getItems().clear();
        bannerBox.getChildren().setAll(
                UiComponents.createBanner("banner-error", message, this::reloadWithReconnect)
        );
    }

    private record DashboardSnapshot(
            List<Hospital> hospitals,
            InventorySummary summary,
            List<BloodRequest> requests
    ) {
    }

    private record BloodGroupCountRow(String bloodGroup, long count) {
    }
}
