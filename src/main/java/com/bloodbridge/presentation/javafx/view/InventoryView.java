package com.bloodbridge.presentation.javafx.view;

import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.InventoryStatus;
import com.bloodbridge.domain.model.BloodUnit;
import com.bloodbridge.domain.model.Hospital;
import com.bloodbridge.domain.model.InventorySearchCriteria;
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
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Individual blood-unit inventory management screen supporting registration,
 * multi-criteria filtering, permitted updates, quarantine, and status transitions.
 */
public final class InventoryView {

    private final AppContext appContext;
    private final Runnable onStatusChanged;

    private final VBox bannerBox = new VBox();
    private final ComboBox<BloodGroup> groupFilter = new ComboBox<>();
    private final ComboBox<BloodComponent> componentFilter = new ComboBox<>();
    private final ComboBox<InventoryStatus> statusFilter = new ComboBox<>();
    private final ComboBox<Hospital> hospitalFilter = new ComboBox<>();
    private final Label summaryStrip = new Label("Total: -   Available: -   Expired: -");

    private final TableView<BloodUnit> table = new TableView<>();
    private final Button editBtn = new Button("Edit Details");
    private final Button quarantineBtn = new Button("Quarantine");
    private final Button statusBtn = new Button("Update Status");

    private final Map<Long, String> hospitalNames = new HashMap<>();

    public InventoryView(AppContext appContext, Runnable onStatusChanged) {
        this.appContext = appContext;
        this.onStatusChanged = onStatusChanged;
    }

    public Node build() {
        VBox root = new VBox(14);
        root.getStyleClass().add("page-container");

        Label title = new Label("Blood Inventory");
        title.getStyleClass().add("page-title");

        Button addBtn = new Button("+ Add Blood Unit");
        addBtn.getStyleClass().add("primary-button");
        addBtn.setOnAction(e -> openAddUnitDialog());

        summaryStrip.getStyleClass().add("muted-label");
        HBox header = new HBox(14, title, summaryStrip, UiComponents.horizontalSpacer(), addBtn);
        header.setAlignment(Pos.CENTER_LEFT);

        configureFilters();

        Button applyBtn = new Button("Apply");
        applyBtn.getStyleClass().add("secondary-button");
        applyBtn.setOnAction(e -> loadInventory());

        Button resetBtn = new Button("Reset");
        resetBtn.getStyleClass().add("secondary-button");
        resetBtn.setOnAction(e -> {
            groupFilter.setValue(null);
            componentFilter.setValue(null);
            statusFilter.setValue(null);
            hospitalFilter.setValue(null);
            loadInventory();
        });

        HBox filterBar = new HBox(10, groupFilter, componentFilter, statusFilter, hospitalFilter,
                applyBtn, resetBtn);
        filterBar.getStyleClass().add("panel");
        filterBar.setAlignment(Pos.CENTER_LEFT);

        editBtn.getStyleClass().add("secondary-button");
        quarantineBtn.getStyleClass().add("danger-outline-button");
        statusBtn.getStyleClass().add("secondary-button");
        setSelectionButtonsDisabled(true);

        editBtn.setOnAction(e -> {
            BloodUnit selected = table.getSelectionModel().getSelectedItem();
            if (selected != null) {
                openEditUnitDialog(selected);
            }
        });
        quarantineBtn.setOnAction(e -> {
            BloodUnit selected = table.getSelectionModel().getSelectedItem();
            if (selected != null) {
                openQuarantineDialog(selected);
            }
        });
        statusBtn.setOnAction(e -> {
            BloodUnit selected = table.getSelectionModel().getSelectedItem();
            if (selected != null) {
                openStatusDialog(selected);
            }
        });

        HBox actionBar = new HBox(10,
                new Label("Selected Unit:"),
                editBtn,
                quarantineBtn,
                statusBtn
        );
        actionBar.setAlignment(Pos.CENTER_LEFT);

        configureTable();
        VBox.setVgrow(table, Priority.ALWAYS);

        root.getChildren().addAll(header, bannerBox, filterBar, actionBar, table);
        loadInitialData();
        return root;
    }

    private void configureFilters() {
        groupFilter.getItems().add(null);
        groupFilter.getItems().addAll(BloodGroup.values());
        groupFilter.setConverter(nullableConverter("All Groups", UiFormatters::formatBloodGroup));

        componentFilter.getItems().add(null);
        componentFilter.getItems().addAll(BloodComponent.values());
        componentFilter.setConverter(nullableConverter("All Components", UiFormatters::formatComponent));

        statusFilter.getItems().add(null);
        statusFilter.getItems().addAll(InventoryStatus.values());
        statusFilter.setConverter(nullableConverter("All Statuses", UiFormatters::formatInventoryStatus));

        hospitalFilter.getItems().add(null);
        hospitalFilter.setConverter(nullableConverter("All Hospitals", Hospital::getName));
    }

    private void configureTable() {
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("No blood units match the selected filters."));

        TableColumn<BloodUnit, String> unitIdCol = new TableColumn<>("Unit ID");
        unitIdCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getUnitId()));

        TableColumn<BloodUnit, String> groupCol = new TableColumn<>("Group");
        groupCol.setCellValueFactory(c -> new SimpleStringProperty(
                UiFormatters.formatBloodGroup(c.getValue().getBloodGroup())));

        TableColumn<BloodUnit, String> compCol = new TableColumn<>("Component");
        compCol.setCellValueFactory(c -> new SimpleStringProperty(
                UiFormatters.formatComponent(c.getValue().getComponent())));

        TableColumn<BloodUnit, String> hospitalCol = new TableColumn<>("Hospital");
        hospitalCol.setCellValueFactory(c -> new SimpleStringProperty(
                hospitalNames.getOrDefault(c.getValue().getHospitalId(), "#" + c.getValue().getHospitalId())));

        TableColumn<BloodUnit, String> collCol = new TableColumn<>("Collected");
        collCol.setCellValueFactory(c -> new SimpleStringProperty(
                UiFormatters.formatDate(c.getValue().getCollectionDate())));

        TableColumn<BloodUnit, String> expCol = new TableColumn<>("Expires");
        expCol.setCellValueFactory(c -> new SimpleStringProperty(
                UiFormatters.formatDate(c.getValue().getExpiryDate())));

        TableColumn<BloodUnit, String> statusCol = UiComponents.badgeColumn(
                "Status", 115,
                u -> UiFormatters.formatInventoryStatus(u.getStatus()),
                u -> switch (u.getStatus()) {
                    case AVAILABLE -> "badge-success";
                    case RESERVED -> "badge-warning";
                    case QUARANTINED -> "badge-info";
                    case EXPIRED, UNAVAILABLE -> "badge-danger";
                    case ALLOCATED -> "badge-neutral";
                }
        );

        TableColumn<BloodUnit, String> reasonCol = new TableColumn<>("Quarantine Reason");
        reasonCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getQuarantineReason() != null ? c.getValue().getQuarantineReason() : "-"));

        table.getColumns().setAll(List.of(
                unitIdCol, groupCol, compCol, hospitalCol, collCol, expCol, statusCol, reasonCol));

        table.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, selected) ->
                setSelectionButtonsDisabled(selected == null));
    }

    private void setSelectionButtonsDisabled(boolean disabled) {
        editBtn.setDisable(disabled);
        quarantineBtn.setDisable(disabled);
        statusBtn.setDisable(disabled);
    }

    private void loadInitialData() {
        if (!appContext.isDatabaseAvailable()) {
            showBanner("banner-error", appContext.getConnectionErrorMessage(), true);
            table.getItems().clear();
            return;
        }
        appContext.getTaskRunner().run(
                () -> {
                    List<Hospital> hospitals = appContext.getHospitalService().getAllHospitals();
                    InventorySearchCriteria criteria = currentCriteria();
                    List<BloodUnit> units = appContext.getInventoryService().searchInventory(criteria);
                    InventorySummary summary = appContext.getInventoryService().getInventorySummary();
                    return new InventoryLoadResult(hospitals, units, summary);
                },
                result -> {
                    hospitalNames.clear();
                    hospitalFilter.getItems().setAll((Hospital) null);
                    for (Hospital h : result.hospitals()) {
                        hospitalNames.put(h.getId(), h.getName());
                        hospitalFilter.getItems().add(h);
                    }
                    applyUnitsAndSummary(result.units(), result.summary());
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        );
    }

    private void loadInventory() {
        if (!appContext.isDatabaseAvailable()) {
            showBanner("banner-error", appContext.getConnectionErrorMessage(), true);
            table.getItems().clear();
            return;
        }
        InventorySearchCriteria criteria = currentCriteria();
        appContext.getTaskRunner().run(
                () -> new InventoryLoadResult(
                        appContext.getHospitalService().getAllHospitals(),
                        appContext.getInventoryService().searchInventory(criteria),
                        appContext.getInventoryService().getInventorySummary()
                ),
                result -> {
                    hospitalNames.clear();
                    result.hospitals().forEach(h -> hospitalNames.put(h.getId(), h.getName()));
                    applyUnitsAndSummary(result.units(), result.summary());
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        );
    }

    private void applyUnitsAndSummary(List<BloodUnit> units, InventorySummary summary) {
        table.setItems(FXCollections.observableArrayList(units));
        summaryStrip.setText("Total: " + summary.totalUnits()
                + "   Available: " + summary.availableUnits()
                + "   Expired: " + summary.expiredUnits());
        if (bannerBox.getChildren().stream().anyMatch(n -> n.getStyleClass().contains("banner-error"))) {
            bannerBox.getChildren().clear();
        }
    }

    private InventorySearchCriteria currentCriteria() {
        Hospital h = hospitalFilter.getValue();
        return new InventorySearchCriteria(
                groupFilter.getValue(),
                componentFilter.getValue(),
                h != null ? h.getId() : null,
                statusFilter.getValue()
        );
    }

    private void openAddUnitDialog() {
        if (!appContext.isDatabaseAvailable()) {
            showBanner("banner-error", appContext.getConnectionErrorMessage(), true);
            return;
        }
        appContext.getTaskRunner().run(
                () -> appContext.getHospitalService().getAllHospitals().stream()
                        .filter(Hospital::isActive).toList(),
                activeHospitals -> showAddDialog(activeHospitals),
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        );
    }

    private void showAddDialog(List<Hospital> activeHospitals) {
        if (activeHospitals.isEmpty()) {
            UiComponents.showErrorDialog("No Active Hospitals",
                    "Register and activate at least one hospital before adding blood units.");
            return;
        }

        Dialog<BloodUnit> dialog = new Dialog<>();
        dialog.setTitle("Add Blood Unit");
        dialog.setHeaderText("Register individual blood unit");
        ButtonType addBtnType = new ButtonType("Add Unit", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(addBtnType, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(16));

        String unitTag = String.format("%04d", Math.abs(System.currentTimeMillis() % 10000));
        TextField unitIdField = new TextField("BB-UNIT-2026-" + unitTag);
        unitIdField.setPromptText("e.g. BB-UNIT-2026-0101");

        ComboBox<Hospital> hospitalBox = new ComboBox<>(FXCollections.observableArrayList(activeHospitals));
        hospitalBox.setConverter(nullableConverter("Select hospital", Hospital::getName));
        hospitalBox.setValue(activeHospitals.get(0));
        hospitalBox.setMaxWidth(Double.MAX_VALUE);

        ComboBox<BloodGroup> groupBox = new ComboBox<>(FXCollections.observableArrayList(BloodGroup.values()));
        groupBox.setValue(BloodGroup.O_POSITIVE);
        groupBox.setConverter(nullableConverter("Select group", UiFormatters::formatBloodGroup));
        groupBox.setMaxWidth(Double.MAX_VALUE);

        ComboBox<BloodComponent> compBox = new ComboBox<>(FXCollections.observableArrayList(BloodComponent.values()));
        compBox.setValue(BloodComponent.PACKED_RED_CELLS);
        compBox.setConverter(nullableConverter("Select component", UiFormatters::formatComponent));
        compBox.setMaxWidth(Double.MAX_VALUE);

        DatePicker collPicker = new DatePicker(LocalDate.now());
        DatePicker expPicker = new DatePicker(LocalDate.now().plusDays(35));

        Label errorLabel = new Label();
        errorLabel.setStyle("-fx-text-fill: #B91C1C; -fx-font-size: 12px;");
        errorLabel.setWrapText(true);

        grid.addRow(0, new Label("Blood Unit ID *"), unitIdField);
        grid.addRow(1, new Label("Storing Hospital *"), hospitalBox);
        grid.addRow(2, new Label("Blood Group *"), groupBox);
        grid.addRow(3, new Label("Component *"), compBox);
        grid.addRow(4, new Label("Collection Date *"), collPicker);
        grid.addRow(5, new Label("Expiry Date *"), expPicker);
        grid.add(errorLabel, 0, 6, 2, 1);

        dialog.getDialogPane().setContent(grid);

        Button okBtn = (Button) dialog.getDialogPane().lookupButton(addBtnType);
        okBtn.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            try {
                BloodUnit draft = new BloodUnit(
                        unitIdField.getText(),
                        groupBox.getValue(),
                        compBox.getValue(),
                        collPicker.getValue(),
                        expPicker.getValue(),
                        hospitalBox.getValue() != null ? hospitalBox.getValue().getId() : null
                );
                draft.validateForPersistence(LocalDate.now());
            } catch (RuntimeException ex) {
                errorLabel.setText(ex.getMessage());
                event.consume();
            }
        });

        dialog.setResultConverter(btn -> btn == addBtnType ? new BloodUnit(
                unitIdField.getText(),
                groupBox.getValue(),
                compBox.getValue(),
                collPicker.getValue(),
                expPicker.getValue(),
                hospitalBox.getValue().getId()
        ) : null);

        dialog.showAndWait().ifPresent(unit -> appContext.getTaskRunner().run(
                () -> appContext.getInventoryService().addBloodUnit(unit),
                saved -> {
                    showBanner("banner-success", "Added blood unit " + saved.getUnitId() + ".", false);
                    loadInventory();
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        ));
    }

    private void openEditUnitDialog(BloodUnit unit) {
        Dialog<BloodUnit> dialog = new Dialog<>();
        dialog.setTitle("Edit Blood Unit");
        dialog.setHeaderText("Update unit " + unit.getUnitId());
        ButtonType saveBtnType = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(saveBtnType, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(16));

        ComboBox<BloodGroup> groupBox = new ComboBox<>(FXCollections.observableArrayList(BloodGroup.values()));
        groupBox.setValue(unit.getBloodGroup());
        groupBox.setConverter(nullableConverter("Select group", UiFormatters::formatBloodGroup));
        groupBox.setMaxWidth(Double.MAX_VALUE);

        ComboBox<BloodComponent> compBox = new ComboBox<>(FXCollections.observableArrayList(BloodComponent.values()));
        compBox.setValue(unit.getComponent());
        compBox.setConverter(nullableConverter("Select component", UiFormatters::formatComponent));
        compBox.setMaxWidth(Double.MAX_VALUE);

        DatePicker collPicker = new DatePicker(unit.getCollectionDate());
        DatePicker expPicker = new DatePicker(unit.getExpiryDate());

        grid.addRow(0, new Label("Blood Group *"), groupBox);
        grid.addRow(1, new Label("Component *"), compBox);
        grid.addRow(2, new Label("Collection Date *"), collPicker);
        grid.addRow(3, new Label("Expiry Date *"), expPicker);

        dialog.getDialogPane().setContent(grid);
        dialog.setResultConverter(btn -> btn == saveBtnType ? unit : null);

        dialog.showAndWait().ifPresent(ignored -> appContext.getTaskRunner().run(
                () -> appContext.getInventoryService().updateBloodUnitDetails(
                        unit.getUnitId(),
                        groupBox.getValue(),
                        compBox.getValue(),
                        collPicker.getValue(),
                        expPicker.getValue()
                ),
                updated -> {
                    showBanner("banner-success", "Updated unit " + updated.getUnitId() + ".", false);
                    loadInventory();
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        ));
    }

    private void openQuarantineDialog(BloodUnit unit) {
        Dialog<String> dialog = new Dialog<>();
        dialog.setTitle("Quarantine Blood Unit");
        dialog.setHeaderText("Quarantine unit " + unit.getUnitId());
        ButtonType confirmType = new ButtonType("Quarantine", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(confirmType, ButtonType.CANCEL);

        VBox content = new VBox(10);
        content.setPadding(new Insets(16));
        TextField reasonField = new TextField();
        reasonField.setPromptText("Enter mandatory quarantine reason");
        Label errorLabel = new Label();
        errorLabel.setStyle("-fx-text-fill: #B91C1C; -fx-font-size: 12px;");
        content.getChildren().addAll(new Label("Reason *"), reasonField, errorLabel);

        dialog.getDialogPane().setContent(content);
        Button okBtn = (Button) dialog.getDialogPane().lookupButton(confirmType);
        okBtn.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            if (reasonField.getText() == null || reasonField.getText().isBlank()) {
                errorLabel.setText("A quarantine reason is required.");
                event.consume();
            }
        });
        dialog.setResultConverter(btn -> btn == confirmType ? reasonField.getText().trim() : null);

        dialog.showAndWait().ifPresent(reason -> {
            if (!UiComponents.confirmAction("Confirm Quarantine",
                    "Quarantine " + unit.getUnitId() + "?",
                    "Quarantined units are excluded from available inventory.")) {
                return;
            }
            appContext.getTaskRunner().run(
                    () -> appContext.getInventoryService().quarantineUnit(unit.getUnitId(), reason),
                    updated -> {
                        showBanner("banner-success", "Quarantined unit " + updated.getUnitId() + ".", false);
                        loadInventory();
                    },
                    err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
            );
        });
    }

    private void openStatusDialog(BloodUnit unit) {
        List<InventoryStatus> allowedTargets = Arrays.stream(InventoryStatus.values())
                .filter(target -> unit.getStatus().canTransitionTo(target))
                .toList();

        if (allowedTargets.isEmpty()) {
            UiComponents.showErrorDialog("No Transitions Available",
                    "Unit " + unit.getUnitId() + " is in terminal status " + unit.getStatus() + ".");
            return;
        }

        Dialog<StatusChangeInput> dialog = new Dialog<>();
        dialog.setTitle("Update Inventory Status");
        dialog.setHeaderText("Unit " + unit.getUnitId() + " (Current: " + unit.getStatus() + ")");
        ButtonType updateType = new ButtonType("Update Status", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(updateType, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(16));

        ComboBox<InventoryStatus> targetBox = new ComboBox<>(FXCollections.observableArrayList(allowedTargets));
        targetBox.setValue(allowedTargets.get(0));
        targetBox.setMaxWidth(Double.MAX_VALUE);

        TextField reasonField = new TextField();
        reasonField.setPromptText("Required if selecting QUARANTINED");

        grid.addRow(0, new Label("New Status *"), targetBox);
        grid.addRow(1, new Label("Reason"), reasonField);
        dialog.getDialogPane().setContent(grid);

        dialog.setResultConverter(btn -> btn == updateType
                ? new StatusChangeInput(targetBox.getValue(), reasonField.getText())
                : null);

        dialog.showAndWait().ifPresent(input -> appContext.getTaskRunner().run(
                () -> appContext.getInventoryService().changeInventoryStatus(
                        unit.getUnitId(), input.status(), input.reason()),
                updated -> {
                    showBanner("banner-success",
                            "Updated " + updated.getUnitId() + " status to " + updated.getStatus() + ".",
                            false);
                    loadInventory();
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        ));
    }

    private static <T> StringConverter<T> nullableConverter(String nullLabel, java.util.function.Function<T, String> fn) {
        return new StringConverter<>() {
            @Override
            public String toString(T object) {
                return object == null ? nullLabel : fn.apply(object);
            }

            @Override
            public T fromString(String string) {
                return null;
            }
        };
    }

    private void showBanner(String styleClass, String message, boolean withRetry) {
        Runnable retry = withRetry ? () -> appContext.getTaskRunner().run(
                () -> {
                    appContext.refreshConnection();
                    return appContext.isDatabaseAvailable();
                },
                ok -> {
                    onStatusChanged.run();
                    loadInitialData();
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), true)
        ) : null;
        bannerBox.getChildren().setAll(UiComponents.createBanner(styleClass, message, retry));
    }

    private record InventoryLoadResult(
            List<Hospital> hospitals,
            List<BloodUnit> units,
            InventorySummary summary
    ) {
    }

    private record StatusChangeInput(InventoryStatus status, String reason) {
    }
}
