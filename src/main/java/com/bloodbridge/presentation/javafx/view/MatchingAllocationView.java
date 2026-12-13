package com.bloodbridge.presentation.javafx.view;

import com.bloodbridge.domain.model.BloodAllocation;
import com.bloodbridge.domain.model.BloodMatchResult;
import com.bloodbridge.domain.model.BloodMatchResult.MatchedUnit;
import com.bloodbridge.domain.model.BloodRequest;
import com.bloodbridge.domain.model.Hospital;
import com.bloodbridge.presentation.javafx.AppContext;
import com.bloodbridge.presentation.javafx.AppSession;
import com.bloodbridge.presentation.javafx.UiComponents;
import com.bloodbridge.presentation.javafx.UiFormatters;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.CheckBoxTableCell;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Matching and allocation screen wired directly to {@link com.bloodbridge.application.service.BloodMatchingService}.
 * Enforces FEFO ordering and clinical eligibility configuration constraints without bypassing backend rules.
 */
public final class MatchingAllocationView {

    private final AppContext appContext;
    private final AppSession session;
    private final Runnable onStatusChanged;

    private final VBox bannerBox = new VBox();
    private final VBox eligibilityBannerBox = new VBox();
    private final ComboBox<BloodRequest> requestSelector = new ComboBox<>();
    private final Label requestSummaryLabel = new Label("Select a blood request and run matching.");
    private final TextField notesField = new TextField();
    private final Button runMatchBtn = new Button("Run Matching");
    private final Button allocateBtn = new Button("Allocate Selected Units");

    private final TableView<SelectableMatchedUnit> matchTable = new TableView<>();
    private final TableView<BloodAllocation> historyTable = new TableView<>();
    private final Map<Long, String> hospitalNames = new HashMap<>();

    public MatchingAllocationView(AppContext appContext, AppSession session, Runnable onStatusChanged) {
        this.appContext = appContext;
        this.session = session;
        this.onStatusChanged = onStatusChanged;
    }

    public Node build() {
        VBox root = new VBox(14);
        root.getStyleClass().add("page-container");

        Label title = new Label("Matching & Allocation");
        title.getStyleClass().add("page-title");

        Button refreshBtn = new Button("Refresh Requests");
        refreshBtn.getStyleClass().add("secondary-button");
        refreshBtn.setOnAction(e -> loadRequests());

        HBox header = new HBox(12, title, UiComponents.horizontalSpacer(), refreshBtn);
        header.setAlignment(Pos.CENTER_LEFT);

        requestSelector.setPrefWidth(440);
        requestSelector.setConverter(new StringConverter<>() {
            @Override
            public String toString(BloodRequest req) {
                if (req == null) {
                    return "Select a blood request...";
                }
                int remaining = Math.max(0, req.getRequestedUnits() - req.getFulfilledUnits());
                return req.getRequestCode() + " | "
                        + UiFormatters.formatBloodGroup(req.getBloodGroup()) + " / "
                        + UiFormatters.formatComponent(req.getComponent())
                        + " | Need " + remaining + " | " + req.getStatus();
            }

            @Override
            public BloodRequest fromString(String string) {
                return null;
            }
        });
        requestSelector.valueProperty().addListener((obs, oldVal, req) -> onRequestSelected(req));

        runMatchBtn.getStyleClass().add("primary-button");
        runMatchBtn.setDisable(true);
        runMatchBtn.setOnAction(e -> runMatching());

        HBox selectorBar = new HBox(10, new Label("Blood Request:"), requestSelector, runMatchBtn);
        selectorBar.getStyleClass().add("panel");
        selectorBar.setAlignment(Pos.CENTER_LEFT);

        requestSummaryLabel.getStyleClass().add("muted-label");
        requestSummaryLabel.setWrapText(true);

        configureMatchTable();
        configureHistoryTable();

        notesField.setPromptText("Optional allocation notes");
        notesField.setPrefWidth(280);

        allocateBtn.getStyleClass().add("primary-button");
        allocateBtn.setDisable(true);
        allocateBtn.setOnAction(e -> allocateSelected());

        HBox allocateBar = new HBox(10,
                new Label("Notes:"),
                notesField,
                UiComponents.horizontalSpacer(),
                allocateBtn
        );
        allocateBar.setAlignment(Pos.CENTER_LEFT);

        VBox matchPanel = new VBox(8);
        matchPanel.getStyleClass().add("panel");
        Label matchTitle = new Label("Eligible Blood Units (FEFO: Earliest Expiry First)");
        matchTitle.getStyleClass().add("section-title");
        VBox.setVgrow(matchTable, Priority.ALWAYS);
        matchPanel.getChildren().addAll(matchTitle, requestSummaryLabel, eligibilityBannerBox, matchTable, allocateBar);
        VBox.setVgrow(matchPanel, Priority.ALWAYS);

        VBox historyPanel = new VBox(8);
        historyPanel.getStyleClass().add("panel");
        historyPanel.setPrefHeight(175);
        Label historyTitle = new Label("Allocation History for Selected Request");
        historyTitle.getStyleClass().add("section-title");
        VBox.setVgrow(historyTable, Priority.ALWAYS);
        historyPanel.getChildren().addAll(historyTitle, historyTable);

        root.getChildren().addAll(header, bannerBox, selectorBar, matchPanel, historyPanel);
        loadRequests();
        return root;
    }

    private void configureMatchTable() {
        matchTable.setEditable(true);
        matchTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        matchTable.setPlaceholder(new Label("Run matching to inspect eligible blood units."));

        TableColumn<SelectableMatchedUnit, Boolean> selectCol = new TableColumn<>("Select");
        selectCol.setMaxWidth(65);
        selectCol.setMinWidth(65);
        selectCol.setEditable(true);
        selectCol.setCellValueFactory(c -> c.getValue().selectedProperty());
        selectCol.setCellFactory(CheckBoxTableCell.forTableColumn(selectCol));

        TableColumn<SelectableMatchedUnit, String> unitCol = new TableColumn<>("Unit ID");
        unitCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().unit().unitId()));

        TableColumn<SelectableMatchedUnit, String> groupCol = new TableColumn<>("Blood Group");
        groupCol.setCellValueFactory(c -> new SimpleStringProperty(
                UiFormatters.formatBloodGroup(c.getValue().bloodGroup())));

        TableColumn<SelectableMatchedUnit, String> compCol = new TableColumn<>("Component");
        compCol.setCellValueFactory(c -> new SimpleStringProperty(
                UiFormatters.formatComponent(c.getValue().component())));

        TableColumn<SelectableMatchedUnit, String> hospCol = new TableColumn<>("Storing Hospital");
        hospCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().unit().hospitalName()));

        TableColumn<SelectableMatchedUnit, String> collCol = new TableColumn<>("Collected");
        collCol.setCellValueFactory(c -> new SimpleStringProperty(
                UiFormatters.formatDate(c.getValue().unit().collectionDate())));

        TableColumn<SelectableMatchedUnit, String> expCol = new TableColumn<>("Expiry Date");
        expCol.setCellValueFactory(c -> new SimpleStringProperty(
                UiFormatters.formatDate(c.getValue().unit().expiryDate())));

        matchTable.getColumns().setAll(List.of(selectCol, unitCol, groupCol, compCol, hospCol, collCol, expCol));
    }

    private void configureHistoryTable() {
        historyTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        historyTable.setPlaceholder(new Label("No allocations recorded for this request yet."));

        TableColumn<BloodAllocation, String> codeCol = new TableColumn<>("Allocation Code");
        codeCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getAllocationCode()));

        TableColumn<BloodAllocation, String> unitCol = new TableColumn<>("Unit ID");
        unitCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getBloodUnitCode() != null
                        ? c.getValue().getBloodUnitCode()
                        : "#" + c.getValue().getBloodUnitId()));

        TableColumn<BloodAllocation, String> byCol = new TableColumn<>("Allocated By");
        byCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getAllocatedBy() != null ? c.getValue().getAllocatedBy() : "-"));

        TableColumn<BloodAllocation, String> atCol = new TableColumn<>("Allocated At");
        atCol.setCellValueFactory(c -> new SimpleStringProperty(
                UiFormatters.formatDateTime(c.getValue().getAllocatedAt())));

        TableColumn<BloodAllocation, String> notesCol = new TableColumn<>("Notes");
        notesCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getNotes() != null ? c.getValue().getNotes() : "-"));

        historyTable.getColumns().setAll(List.of(codeCol, unitCol, byCol, atCol, notesCol));
    }

    private void loadRequests() {
        if (!appContext.isDatabaseAvailable()) {
            showBanner("banner-error", appContext.getConnectionErrorMessage(), true);
            requestSelector.getItems().clear();
            return;
        }
        Long previousId = requestSelector.getValue() != null ? requestSelector.getValue().getId() : null;
        appContext.getTaskRunner().run(
                () -> new RequestLoad(
                        appContext.getHospitalService().getAllHospitals(),
                        appContext.getRequestService().getAllRequests()
                ),
                result -> {
                    hospitalNames.clear();
                    result.hospitals().forEach(h -> hospitalNames.put(h.getId(), h.getName()));
                    requestSelector.setItems(FXCollections.observableArrayList(result.requests()));

                    if (previousId != null) {
                        result.requests().stream()
                                .filter(r -> r.getId().equals(previousId))
                                .findFirst()
                                .ifPresent(requestSelector::setValue);
                    } else if (!result.requests().isEmpty()) {
                        requestSelector.setValue(result.requests().get(0));
                    }
                    if (bannerBox.getChildren().stream().anyMatch(n -> n.getStyleClass().contains("banner-error"))) {
                        bannerBox.getChildren().clear();
                    }
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        );
    }

    private void onRequestSelected(BloodRequest req) {
        matchTable.getItems().clear();
        eligibilityBannerBox.getChildren().clear();
        allocateBtn.setDisable(true);
        if (req == null) {
            runMatchBtn.setDisable(true);
            requestSummaryLabel.setText("Select a blood request and run matching.");
            historyTable.getItems().clear();
            return;
        }
        runMatchBtn.setDisable(false);
        int remaining = Math.max(0, req.getRequestedUnits() - req.getFulfilledUnits());
        String hospital = hospitalNames.getOrDefault(req.getHospitalId(), "#" + req.getHospitalId());
        requestSummaryLabel.setText(
                "Request " + req.getRequestCode() + " — " + hospital
                        + " | Group/Component: " + UiFormatters.formatBloodGroup(req.getBloodGroup())
                        + " / " + UiFormatters.formatComponent(req.getComponent())
                        + " | Remaining Needed: " + remaining + " of " + req.getRequestedUnits()
                        + " | Status: " + req.getStatus()
        );
        loadAllocationHistory(req.getId());
    }

    private void runMatching() {
        BloodRequest req = requestSelector.getValue();
        if (req == null || !appContext.isDatabaseAvailable()) {
            return;
        }
        appContext.getTaskRunner().run(
                () -> appContext.getMatchingService().findMatchingUnits(req.getId()),
                result -> applyMatchResult(req, result),
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        );
    }

    private void applyMatchResult(BloodRequest req, BloodMatchResult result) {
        String bannerStyle = result.isEligibilityConfigured() ? "banner-warning" : "banner-error";
        eligibilityBannerBox.getChildren().setAll(
                UiComponents.createBanner(bannerStyle, result.getEligibilityMessage(), null)
        );

        List<SelectableMatchedUnit> rows = result.getEligibleUnits().stream()
                .map(unit -> {
                    SelectableMatchedUnit row = new SelectableMatchedUnit(
                            unit, result.getRequestedBloodGroup(), result.getRequestedComponent());
                    row.selectedProperty().addListener((obs, oldV, newV) -> updateAllocateButtonState(result));
                    return row;
                })
                .toList();
        matchTable.setItems(FXCollections.observableArrayList(rows));
        updateAllocateButtonState(result);
    }

    private void updateAllocateButtonState(BloodMatchResult result) {
        long selectedCount = matchTable.getItems().stream()
                .filter(SelectableMatchedUnit::isSelected)
                .count();
        allocateBtn.setDisable(!result.isEligibilityConfigured() || selectedCount == 0);
    }

    private void allocateSelected() {
        BloodRequest req = requestSelector.getValue();
        if (req == null || !appContext.isDatabaseAvailable()) {
            return;
        }
        List<String> selectedUnitIds = matchTable.getItems().stream()
                .filter(SelectableMatchedUnit::isSelected)
                .map(row -> row.unit().unitId())
                .toList();

        if (selectedUnitIds.isEmpty()) {
            return;
        }

        if (!UiComponents.confirmAction(
                "Confirm Blood Allocation",
                "Allocate " + selectedUnitIds.size() + " unit(s) to " + req.getRequestCode() + "?",
                "Selected units will be marked ALLOCATED. Final transfusion suitability requires qualified clinical verification."
        )) {
            return;
        }

        appContext.getTaskRunner().run(
                () -> appContext.getMatchingService().allocateUnits(
                        req.getId(),
                        selectedUnitIds,
                        session.getOperatorName(),
                        notesField.getText()
                ),
                allocations -> {
                    notesField.clear();
                    showBanner("banner-success",
                            "Allocated " + allocations.size() + " unit(s) to " + req.getRequestCode() + ".",
                            false);
                    loadRequests();
                    loadAllocationHistory(req.getId());
                    runMatching();
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        );
    }

    private void loadAllocationHistory(long requestId) {
        if (!appContext.isDatabaseAvailable()) {
            return;
        }
        appContext.getTaskRunner().run(
                () -> appContext.getMatchingService().getAllocationsForRequest(requestId),
                history -> historyTable.setItems(FXCollections.observableArrayList(history)),
                err -> historyTable.getItems().clear()
        );
    }

    private void showBanner(String styleClass, String message, boolean withRetry) {
        Runnable retry = withRetry ? () -> appContext.getTaskRunner().run(
                () -> {
                    appContext.refreshConnection();
                    return appContext.isDatabaseAvailable();
                },
                ok -> {
                    onStatusChanged.run();
                    loadRequests();
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), true)
        ) : null;
        bannerBox.getChildren().setAll(UiComponents.createBanner(styleClass, message, retry));
    }

    private record RequestLoad(List<Hospital> hospitals, List<BloodRequest> requests) {
    }

    private static final class SelectableMatchedUnit {
        private final MatchedUnit unit;
        private final com.bloodbridge.domain.enums.BloodGroup bloodGroup;
        private final com.bloodbridge.domain.enums.BloodComponent component;
        private final BooleanProperty selected = new SimpleBooleanProperty(false);

        private SelectableMatchedUnit(
                MatchedUnit unit,
                com.bloodbridge.domain.enums.BloodGroup bloodGroup,
                com.bloodbridge.domain.enums.BloodComponent component
        ) {
            this.unit = unit;
            this.bloodGroup = bloodGroup;
            this.component = component;
        }

        private MatchedUnit unit() {
            return unit;
        }

        private com.bloodbridge.domain.enums.BloodGroup bloodGroup() {
            return bloodGroup;
        }

        private com.bloodbridge.domain.enums.BloodComponent component() {
            return component;
        }

        private BooleanProperty selectedProperty() {
            return selected;
        }

        private boolean isSelected() {
            return selected.get();
        }
    }
}
