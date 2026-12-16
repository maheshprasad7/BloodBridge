package com.bloodbridge.presentation.javafx.view;

import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.RequestPriority;
import com.bloodbridge.domain.enums.RequestSource;
import com.bloodbridge.domain.enums.RequestStatus;
import com.bloodbridge.domain.enums.RequestVerificationStatus;
import com.bloodbridge.domain.model.BloodRequest;
import com.bloodbridge.domain.model.Hospital;
import com.bloodbridge.domain.model.RequestSearchCriteria;
import com.bloodbridge.presentation.javafx.AppContext;
import com.bloodbridge.presentation.javafx.UiComponents;
import com.bloodbridge.presentation.javafx.UiFormatters;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Blood request management screen supporting creation, search/filtering,
 * detail inspection, pending updates, and cancellation.
 */
public final class RequestsView {

    private final AppContext appContext;
    private final Runnable onStatusChanged;

    private final VBox bannerBox = new VBox();
    private final TextField queryField = new TextField();
    private final ComboBox<RequestStatus> statusFilter = new ComboBox<>();
    private final ComboBox<RequestPriority> priorityFilter = new ComboBox<>();
    private final TableView<BloodRequest> table = new TableView<>();

    private final Button detailsBtn = new Button("View Details");
    private final Button editBtn = new Button("Edit Pending");
    private final Button cancelBtn = new Button("Cancel Request");

    private final Map<Long, String> hospitalNames = new HashMap<>();

    public RequestsView(AppContext appContext, Runnable onStatusChanged) {
        this.appContext = appContext;
        this.onStatusChanged = onStatusChanged;
    }

    public Node build() {
        VBox root = new VBox(14);
        root.getStyleClass().add("page-container");

        Label title = new Label("Blood Requests");
        title.getStyleClass().add("page-title");

        Button createBtn = new Button("+ Create Request");
        createBtn.getStyleClass().add("primary-button");
        createBtn.setOnAction(e -> openCreateDialog());

        HBox header = new HBox(12, title, UiComponents.horizontalSpacer(), createBtn);
        header.setAlignment(Pos.CENTER_LEFT);

        queryField.setPromptText("Search by request code or hospital...");
        queryField.setPrefWidth(240);
        queryField.setOnAction(e -> loadRequests());

        statusFilter.getItems().add(null);
        statusFilter.getItems().addAll(RequestStatus.values());
        statusFilter.setConverter(nullableConverter("All Statuses", UiFormatters::formatRequestStatus));

        priorityFilter.getItems().add(null);
        priorityFilter.getItems().addAll(RequestPriority.values());
        priorityFilter.setConverter(nullableConverter("All Priorities", UiFormatters::formatPriority));

        Button applyBtn = new Button("Apply");
        applyBtn.getStyleClass().add("secondary-button");
        applyBtn.setOnAction(e -> loadRequests());

        Button resetBtn = new Button("Reset");
        resetBtn.getStyleClass().add("secondary-button");
        resetBtn.setOnAction(e -> {
            queryField.clear();
            statusFilter.setValue(null);
            priorityFilter.setValue(null);
            loadRequests();
        });

        HBox filterBar = new HBox(10, queryField, statusFilter, priorityFilter, applyBtn, resetBtn);
        filterBar.getStyleClass().add("panel");
        filterBar.setAlignment(Pos.CENTER_LEFT);

        detailsBtn.getStyleClass().add("secondary-button");
        editBtn.getStyleClass().add("secondary-button");
        cancelBtn.getStyleClass().add("danger-outline-button");
        updateActionButtonStates(null);

        detailsBtn.setOnAction(e -> {
            BloodRequest selected = table.getSelectionModel().getSelectedItem();
            if (selected != null) {
                showDetailsDialog(selected);
            }
        });
        editBtn.setOnAction(e -> {
            BloodRequest selected = table.getSelectionModel().getSelectedItem();
            if (selected != null) {
                openEditDialog(selected);
            }
        });
        cancelBtn.setOnAction(e -> cancelSelectedRequest());

        HBox actionBar = new HBox(10, new Label("Selected Request:"), detailsBtn, editBtn, cancelBtn);
        actionBar.setAlignment(Pos.CENTER_LEFT);

        configureTable();
        VBox.setVgrow(table, Priority.ALWAYS);

        root.getChildren().addAll(header, bannerBox, filterBar, actionBar, table);
        loadRequests();
        return root;
    }

    private void configureTable() {
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("No blood requests match the selected criteria."));

        TableColumn<BloodRequest, String> codeCol = new TableColumn<>("Request Code");
        codeCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getRequestCode()));

        TableColumn<BloodRequest, String> hospCol = new TableColumn<>("Hospital");
        hospCol.setCellValueFactory(c -> new SimpleStringProperty(
                hospitalNames.getOrDefault(c.getValue().getHospitalId(), "#" + c.getValue().getHospitalId())));

        TableColumn<BloodRequest, String> srcCol = new TableColumn<>("Source");
        srcCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getRequestSource() == RequestSource.PATIENT_FAMILY ? "Family" : "Hospital"));

        TableColumn<BloodRequest, String> locCol = new TableColumn<>("Location");
        locCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getLocationCity() != null ? c.getValue().getLocationCity() : "-"));

        TableColumn<BloodRequest, String> groupCol = new TableColumn<>("Group");
        groupCol.setCellValueFactory(c -> new SimpleStringProperty(
                UiFormatters.formatBloodGroup(c.getValue().getBloodGroup())));

        TableColumn<BloodRequest, String> compCol = new TableColumn<>("Component");
        compCol.setCellValueFactory(c -> new SimpleStringProperty(
                UiFormatters.formatComponent(c.getValue().getComponent())));

        TableColumn<BloodRequest, String> reqCol = new TableColumn<>("Req");
        reqCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getRequestedUnits())));

        TableColumn<BloodRequest, String> fulCol = new TableColumn<>("Ful");
        fulCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getFulfilledUnits())));

        TableColumn<BloodRequest, String> priCol = UiComponents.badgeColumn(
                "Priority", 100,
                r -> UiFormatters.formatPriority(r.getPriority()),
                r -> switch (r.getPriority()) {
                    case EMERGENCY -> "badge-danger";
                    case URGENT -> "badge-warning";
                    case NORMAL -> "badge-neutral";
                }
        );

        TableColumn<BloodRequest, String> statusCol = UiComponents.badgeColumn(
                "Status", 100,
                r -> UiFormatters.formatRequestStatus(r.getStatus()),
                r -> switch (r.getStatus()) {
                    case FULFILLED -> "badge-success";
                    case PARTIALLY_FULFILLED -> "badge-info";
                    case PENDING -> "badge-warning";
                    case CANCELLED -> "badge-danger";
                }
        );

        TableColumn<BloodRequest, String> verifyCol = UiComponents.badgeColumn(
                "Verification", 125,
                r -> r.getVerificationStatus().name(),
                r -> switch (r.getVerificationStatus()) {
                    case VERIFIED -> "badge-success";
                    case PENDING_VERIFICATION -> "badge-warning";
                    case REJECTED -> "badge-danger";
                }
        );

        TableColumn<BloodRequest, String> dueCol = new TableColumn<>("Required By");
        dueCol.setCellValueFactory(c -> new SimpleStringProperty(
                UiFormatters.formatDateTime(c.getValue().getRequiredBy())));

        table.getColumns().setAll(List.of(
                codeCol, hospCol, srcCol, locCol, groupCol, compCol,
                reqCol, fulCol, priCol, statusCol, verifyCol, dueCol));

        table.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, selected) ->
                updateActionButtonStates(selected));
    }

    private void updateActionButtonStates(BloodRequest selected) {
        if (selected == null) {
            detailsBtn.setDisable(true);
            editBtn.setDisable(true);
            cancelBtn.setDisable(true);
            return;
        }
        detailsBtn.setDisable(false);
        boolean isPending = selected.getStatus() == RequestStatus.PENDING;
        editBtn.setDisable(!isPending);
        cancelBtn.setDisable(!isPending);
    }

    private void loadRequests() {
        if (!appContext.isDatabaseAvailable()) {
            showBanner("banner-error", appContext.getConnectionErrorMessage(), true);
            table.getItems().clear();
            return;
        }
        RequestSearchCriteria criteria = new RequestSearchCriteria(
                null,
                null,
                null,
                priorityFilter.getValue(),
                statusFilter.getValue()
        );
        String needle = queryField.getText() != null ? queryField.getText().trim().toLowerCase() : "";

        appContext.getTaskRunner().run(
                () -> {
                    List<Hospital> hospitals = appContext.getHospitalService().getAllHospitals();
                    List<BloodRequest> requests = appContext.getRequestService().searchRequests(criteria);
                    return new RequestsLoadResult(hospitals, requests);
                },
                result -> {
                    hospitalNames.clear();
                    result.hospitals().forEach(h -> hospitalNames.put(h.getId(), h.getName()));

                    List<BloodRequest> filtered = needle.isEmpty()
                            ? result.requests()
                            : result.requests().stream()
                            .filter(r -> r.getRequestCode().toLowerCase().contains(needle)
                                    || hospitalNames.getOrDefault(r.getHospitalId(), "")
                                    .toLowerCase().contains(needle))
                            .toList();
                    table.setItems(FXCollections.observableArrayList(filtered));
                    if (bannerBox.getChildren().stream().anyMatch(n -> n.getStyleClass().contains("banner-error"))) {
                        bannerBox.getChildren().clear();
                    }
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        );
    }

    private void showDetailsDialog(BloodRequest req) {
        Alert info = new Alert(Alert.AlertType.INFORMATION);
        info.setTitle("Blood Request Details");
        info.setHeaderText(req.getRequestCode() + " (" + req.getStatus() + ")");
        String hospital = hospitalNames.getOrDefault(req.getHospitalId(), "#" + req.getHospitalId());
        info.setContentText(
                "Source: " + req.getRequestSource() + " (Verification: " + req.getVerificationStatus() + ")\n"
                        + "Hospital: " + hospital + "\n"
                        + "Location: " + (req.getLocationCity() != null ? req.getLocationCity() : "-") + "\n"
                        + "Blood Group: " + UiFormatters.formatBloodGroup(req.getBloodGroup()) + "\n"
                        + "Component: " + UiFormatters.formatComponent(req.getComponent()) + "\n"
                        + "Units: " + req.getFulfilledUnits() + " fulfilled of " + req.getRequestedUnits() + "\n"
                        + "Priority: " + req.getPriority() + "\n"
                        + "Required By: " + UiFormatters.formatDateTime(req.getRequiredBy()) + "\n"
                        + "Reason: " + (req.getReason() != null ? req.getReason() : "-") + "\n"
                        + "Created: " + UiFormatters.formatDateTime(req.getCreatedAt())
        );
        info.showAndWait();
    }

    private void openCreateDialog() {
        if (!appContext.isDatabaseAvailable()) {
            showBanner("banner-error", appContext.getConnectionErrorMessage(), true);
            return;
        }
        appContext.getTaskRunner().run(
                () -> appContext.getHospitalService().getAllHospitals().stream()
                        .filter(Hospital::isActive).toList(),
                this::showCreateDialog,
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        );
    }

    private void showCreateDialog(List<Hospital> activeHospitals) {
        if (activeHospitals.isEmpty()) {
            UiComponents.showErrorDialog("No Active Hospitals",
                    "Register and activate at least one hospital before creating requests.");
            return;
        }

        Dialog<BloodRequest> dialog = new Dialog<>();
        dialog.setTitle("Create Blood Request");
        dialog.setHeaderText("Submit new hospital blood request");
        ButtonType createType = new ButtonType("Create Request", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(createType, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(16));

        ComboBox<RequestSource> sourceBox = new ComboBox<>(
                FXCollections.observableArrayList(RequestSource.values()));
        sourceBox.setValue(RequestSource.HOSPITAL);
        sourceBox.setMaxWidth(Double.MAX_VALUE);

        ComboBox<Hospital> hospitalBox = new ComboBox<>(FXCollections.observableArrayList(activeHospitals));
        hospitalBox.setValue(activeHospitals.get(0));
        hospitalBox.setConverter(nullableConverter("Select hospital", Hospital::getName));
        hospitalBox.setMaxWidth(Double.MAX_VALUE);

        TextField cityField = new TextField(activeHospitals.get(0).getCity());
        TextField submitterNameField = new TextField();
        submitterNameField.setPromptText("Required for Patient Family requests");
        TextField submitterContactField = new TextField();
        submitterContactField.setPromptText("Phone or email (private, not shown to donors)");

        hospitalBox.valueProperty().addListener((obs, o, h) -> {
            if (h != null && (cityField.getText() == null || cityField.getText().isBlank())) {
                cityField.setText(h.getCity());
            }
        });

        Runnable toggleFamilyFields = () -> {
            boolean isFamily = sourceBox.getValue() == RequestSource.PATIENT_FAMILY;
            submitterNameField.setDisable(!isFamily);
            submitterContactField.setDisable(!isFamily);
            if (isFamily) {
                if (submitterNameField.getText() == null || submitterNameField.getText().isBlank()) {
                    submitterNameField.setText("Ramesh Rao [ACADEMIC DEMO Family]");
                }
                if (submitterContactField.getText() == null || submitterContactField.getText().isBlank()) {
                    submitterContactField.setText("+91-90000-00799");
                }
            }
        };
        sourceBox.valueProperty().addListener((obs, o, n) -> toggleFamilyFields.run());
        toggleFamilyFields.run();

        ComboBox<BloodGroup> groupBox = new ComboBox<>(FXCollections.observableArrayList(BloodGroup.values()));
        groupBox.setValue(BloodGroup.O_POSITIVE);
        groupBox.setConverter(nullableConverter("Select group", UiFormatters::formatBloodGroup));
        groupBox.setMaxWidth(Double.MAX_VALUE);

        ComboBox<BloodComponent> compBox = new ComboBox<>(FXCollections.observableArrayList(BloodComponent.values()));
        compBox.setValue(BloodComponent.PACKED_RED_CELLS);
        compBox.setConverter(nullableConverter("Select component", UiFormatters::formatComponent));
        compBox.setMaxWidth(Double.MAX_VALUE);

        Spinner<Integer> unitsSpinner = new Spinner<>(1, 50, 2);
        unitsSpinner.setEditable(true);

        ComboBox<RequestPriority> priorityBox = new ComboBox<>(
                FXCollections.observableArrayList(RequestPriority.values()));
        priorityBox.setValue(RequestPriority.NORMAL);
        priorityBox.setMaxWidth(Double.MAX_VALUE);

        DatePicker requiredByDate = new DatePicker(LocalDate.now().plusDays(1));
        TextArea reasonArea = new TextArea("[ACADEMIC DEMO] Synthetic demonstration blood request");
        reasonArea.setPromptText("Optional clinical/operational notes (no patient PII)");
        reasonArea.setPrefRowCount(2);

        Label errorLabel = new Label();
        errorLabel.setStyle("-fx-text-fill: #B91C1C; -fx-font-size: 12px;");
        errorLabel.setWrapText(true);

        grid.addRow(0, new Label("Request Source *"), sourceBox);
        grid.addRow(1, new Label("Hospital *"), hospitalBox);
        grid.addRow(2, new Label("Location City *"), cityField);
        grid.addRow(3, new Label("Family Contact Name"), submitterNameField);
        grid.addRow(4, new Label("Family Contact Info"), submitterContactField);
        grid.addRow(5, new Label("Blood Group *"), groupBox);
        grid.addRow(6, new Label("Component *"), compBox);
        grid.addRow(7, new Label("Requested Units *"), unitsSpinner);
        grid.addRow(8, new Label("Priority *"), priorityBox);
        grid.addRow(9, new Label("Required By Date"), requiredByDate);
        grid.addRow(10, new Label("Notes / Reason"), reasonArea);
        grid.add(errorLabel, 0, 11, 2, 1);

        dialog.getDialogPane().setContent(grid);

        Button okBtn = (Button) dialog.getDialogPane().lookupButton(createType);
        okBtn.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            try {
                LocalDateTime reqBy = requiredByDate.getValue() != null
                        ? LocalDateTime.of(requiredByDate.getValue(), LocalTime.now().withSecond(0).withNano(0))
                        : null;
                BloodRequest draft = buildRequestFromDialog(
                        sourceBox.getValue(), hospitalBox.getValue().getId(), cityField.getText(),
                        submitterNameField.getText(), submitterContactField.getText(),
                        groupBox.getValue(), compBox.getValue(), unitsSpinner.getValue(),
                        priorityBox.getValue(), reasonArea.getText(), reqBy
                );
                draft.validateForCreation();
            } catch (RuntimeException ex) {
                errorLabel.setText(ex.getMessage());
                event.consume();
            }
        });

        dialog.setResultConverter(btn -> {
            if (btn != createType) {
                return null;
            }
            LocalDateTime reqBy = requiredByDate.getValue() != null
                    ? LocalDateTime.of(requiredByDate.getValue(), LocalTime.now().withSecond(0).withNano(0))
                    : null;
            return buildRequestFromDialog(
                    sourceBox.getValue(), hospitalBox.getValue().getId(), cityField.getText(),
                    submitterNameField.getText(), submitterContactField.getText(),
                    groupBox.getValue(), compBox.getValue(), unitsSpinner.getValue(),
                    priorityBox.getValue(), reasonArea.getText(), reqBy
            );
        });

        dialog.showAndWait().ifPresent(req -> appContext.getTaskRunner().run(
                () -> req.getRequestSource() == RequestSource.PATIENT_FAMILY
                        ? appContext.getRequestService().createFamilyRequest(req)
                        : appContext.getRequestService().createRequest(req),
                saved -> {
                    String extra = saved.getVerificationStatus() == RequestVerificationStatus.PENDING_VERIFICATION
                            ? " (awaiting hospital verification)"
                            : "";
                    showBanner("banner-success",
                            "Created blood request " + saved.getRequestCode() + extra + ".", false);
                    loadRequests();
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        ));
    }

    private static BloodRequest buildRequestFromDialog(
            RequestSource source,
            Long hospitalId,
            String city,
            String submitterName,
            String submitterContact,
            BloodGroup group,
            BloodComponent component,
            int units,
            RequestPriority priority,
            String reason,
            LocalDateTime requiredBy
    ) {
        if (source == RequestSource.PATIENT_FAMILY) {
            return BloodRequest.familyRequest(
                    hospitalId, city, submitterName, submitterContact,
                    group, component, units, priority, reason, requiredBy
            );
        }
        BloodRequest req = new BloodRequest(hospitalId, group, component, units, priority, reason, requiredBy);
        req.assignLocationCityIfMissing(city);
        return req;
    }

    private void openEditDialog(BloodRequest existing) {
        Dialog<BloodRequest> dialog = new Dialog<>();
        dialog.setTitle("Edit Pending Request");
        dialog.setHeaderText("Update " + existing.getRequestCode());
        ButtonType saveType = new ButtonType("Save Changes", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(saveType, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(16));

        ComboBox<BloodGroup> groupBox = new ComboBox<>(FXCollections.observableArrayList(BloodGroup.values()));
        groupBox.setValue(existing.getBloodGroup());
        groupBox.setConverter(nullableConverter("Select group", UiFormatters::formatBloodGroup));
        groupBox.setMaxWidth(Double.MAX_VALUE);

        ComboBox<BloodComponent> compBox = new ComboBox<>(FXCollections.observableArrayList(BloodComponent.values()));
        compBox.setValue(existing.getComponent());
        compBox.setConverter(nullableConverter("Select component", UiFormatters::formatComponent));
        compBox.setMaxWidth(Double.MAX_VALUE);

        Spinner<Integer> unitsSpinner = new Spinner<>(1, 50, existing.getRequestedUnits());
        ComboBox<RequestPriority> priorityBox = new ComboBox<>(
                FXCollections.observableArrayList(RequestPriority.values()));
        priorityBox.setValue(existing.getPriority());
        priorityBox.setMaxWidth(Double.MAX_VALUE);

        DatePicker requiredByDate = new DatePicker(
                existing.getRequiredBy() != null ? existing.getRequiredBy().toLocalDate() : null);
        TextArea reasonArea = new TextArea(existing.getReason() != null ? existing.getReason() : "");
        reasonArea.setPrefRowCount(2);

        grid.addRow(0, new Label("Blood Group *"), groupBox);
        grid.addRow(1, new Label("Component *"), compBox);
        grid.addRow(2, new Label("Requested Units *"), unitsSpinner);
        grid.addRow(3, new Label("Priority *"), priorityBox);
        grid.addRow(4, new Label("Required By Date"), requiredByDate);
        grid.addRow(5, new Label("Notes / Reason"), reasonArea);

        dialog.getDialogPane().setContent(grid);
        dialog.setResultConverter(btn -> {
            if (btn != saveType) {
                return null;
            }
            LocalDateTime reqBy = requiredByDate.getValue() != null
                    ? LocalDateTime.of(requiredByDate.getValue(), LocalTime.now().withSecond(0).withNano(0))
                    : null;
            existing.updateDetails(
                    groupBox.getValue(),
                    compBox.getValue(),
                    unitsSpinner.getValue(),
                    priorityBox.getValue(),
                    reasonArea.getText(),
                    reqBy
            );
            return existing;
        });

        dialog.showAndWait().ifPresent(updated -> appContext.getTaskRunner().run(
                () -> appContext.getRequestService().updateRequest(updated),
                saved -> {
                    showBanner("banner-success", "Updated request " + saved.getRequestCode() + ".", false);
                    loadRequests();
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        ));
    }

    private void cancelSelectedRequest() {
        BloodRequest selected = table.getSelectionModel().getSelectedItem();
        if (selected == null || !appContext.isDatabaseAvailable()) {
            return;
        }
        if (!UiComponents.confirmAction("Cancel Blood Request",
                "Cancel request " + selected.getRequestCode() + "?",
                "Cancelled requests cannot be reopened or fulfilled.")) {
            return;
        }
        appContext.getTaskRunner().run(
                () -> appContext.getRequestService().cancelRequest(selected.getId()),
                cancelled -> {
                    showBanner("banner-success", "Cancelled request " + cancelled.getRequestCode() + ".", false);
                    loadRequests();
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        );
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
                    loadRequests();
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), true)
        ) : null;
        bannerBox.getChildren().setAll(UiComponents.createBanner(styleClass, message, retry));
    }

    private record RequestsLoadResult(List<Hospital> hospitals, List<BloodRequest> requests) {
    }
}
