package com.bloodbridge.presentation.javafx.view;

import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.DonorAvailabilityStatus;
import com.bloodbridge.domain.enums.DonorResponseStatus;
import com.bloodbridge.domain.enums.RequestPriority;
import com.bloodbridge.domain.model.BloodRequest;
import com.bloodbridge.domain.model.DonationHistoryRecord;
import com.bloodbridge.domain.model.Donor;
import com.bloodbridge.domain.model.DonorPublicRequestView;
import com.bloodbridge.domain.model.DonorResponse;
import com.bloodbridge.domain.model.Hospital;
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
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Donor Portal providing donor registration/profile management, verified public blood-request
 * browsing, volunteering ("I'm Willing to Donate"), withdrawal, and confirmed donation history.
 */
public final class DonorPortalView {

    private final AppContext appContext;
    private final Runnable onStatusChanged;

    private final VBox bannerBox = new VBox();
    private final ComboBox<Donor> donorSelector = new ComboBox<>();
    private final Button editProfileBtn = new Button("Edit Profile");
    private final Label profileSummaryLabel = new Label("Register or select a donor profile.");

    private final ComboBox<BloodGroup> groupFilter = new ComboBox<>();
    private final ComboBox<BloodComponent> componentFilter = new ComboBox<>();
    private final TextField cityFilter = new TextField();
    private final ComboBox<RequestPriority> priorityFilter = new ComboBox<>();

    private final TableView<DonorPublicRequestView> requestsTable = new TableView<>();
    private final Button volunteerBtn = new Button("I'm Willing to Donate");

    private final TableView<DonorResponse> responsesTable = new TableView<>();
    private final Button withdrawBtn = new Button("Withdraw Response");

    private final TableView<DonationHistoryRecord> historyTable = new TableView<>();

    private final Map<Long, String> requestCodesById = new HashMap<>();
    private final Map<Long, String> hospitalNamesById = new HashMap<>();

    public DonorPortalView(AppContext appContext, Runnable onStatusChanged) {
        this.appContext = appContext;
        this.onStatusChanged = onStatusChanged;
    }

    public Node build() {
        VBox root = new VBox(14);
        root.getStyleClass().add("page-container");

        Label title = new Label("Donor Portal");
        title.getStyleClass().add("page-title");

        Button loadDemoBtn = new Button("Load Demo Data");
        loadDemoBtn.getStyleClass().add("secondary-button");
        loadDemoBtn.setOnAction(e -> loadDemoData());

        Button registerBtn = new Button("+ Register Donor");
        registerBtn.getStyleClass().add("primary-button");
        registerBtn.setOnAction(e -> openDonorDialog(null));

        editProfileBtn.getStyleClass().add("secondary-button");
        editProfileBtn.setDisable(true);
        editProfileBtn.setOnAction(e -> {
            Donor selected = donorSelector.getValue();
            if (selected != null) {
                openDonorDialog(selected);
            }
        });

        HBox header = new HBox(12, title, UiComponents.horizontalSpacer(), loadDemoBtn, editProfileBtn, registerBtn);
        header.setAlignment(Pos.CENTER_LEFT);

        donorSelector.setPrefWidth(340);
        donorSelector.setConverter(new StringConverter<>() {
            @Override
            public String toString(Donor d) {
                if (d == null) {
                    return "Select donor profile...";
                }
                return d.getDonorCode() + " — " + d.getFullName()
                        + " (" + UiFormatters.formatBloodGroup(d.getBloodGroup())
                        + ", " + d.getCity() + ")";
            }

            @Override
            public Donor fromString(String s) {
                return null;
            }
        });
        donorSelector.valueProperty().addListener((obs, o, selected) -> onDonorSelected(selected));

        profileSummaryLabel.getStyleClass().add("muted-label");
        HBox profileBar = new HBox(12, new Label("Active Donor:"), donorSelector, profileSummaryLabel);
        profileBar.getStyleClass().add("panel");
        profileBar.setAlignment(Pos.CENTER_LEFT);

        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getTabs().addAll(
                new Tab("Verified Requests", buildDashboardTab()),
                new Tab("My Volunteer Responses", buildResponsesTab()),
                new Tab("My Donation History", buildHistoryTab())
        );
        VBox.setVgrow(tabs, Priority.ALWAYS);

        root.getChildren().addAll(header, bannerBox, profileBar, tabs);
        loadInitialData();
        return root;
    }

    private Node buildDashboardTab() {
        VBox box = new VBox(12);
        box.setPadding(new Insets(12, 0, 0, 0));

        groupFilter.getItems().add(null);
        groupFilter.getItems().addAll(BloodGroup.values());
        groupFilter.setConverter(nullableConverter("All Blood Groups", UiFormatters::formatBloodGroup));

        componentFilter.getItems().add(null);
        componentFilter.getItems().addAll(BloodComponent.values());
        componentFilter.setConverter(nullableConverter("All Components", UiFormatters::formatComponent));

        cityFilter.setPromptText("Filter by city...");
        cityFilter.setPrefWidth(150);

        priorityFilter.getItems().add(null);
        priorityFilter.getItems().addAll(RequestPriority.values());
        priorityFilter.setConverter(nullableConverter("All Priorities", UiFormatters::formatPriority));

        Button matchProfileBtn = new Button("Match My Profile");
        matchProfileBtn.getStyleClass().add("secondary-button");
        matchProfileBtn.setOnAction(e -> {
            Donor d = donorSelector.getValue();
            if (d != null) {
                groupFilter.setValue(d.getBloodGroup());
                cityFilter.setText(d.getCity());
                loadPublicRequests();
            }
        });

        Button applyBtn = new Button("Apply");
        applyBtn.getStyleClass().add("secondary-button");
        applyBtn.setOnAction(e -> loadPublicRequests());

        Button resetBtn = new Button("Reset");
        resetBtn.getStyleClass().add("secondary-button");
        resetBtn.setOnAction(e -> {
            groupFilter.setValue(null);
            componentFilter.setValue(null);
            cityFilter.clear();
            priorityFilter.setValue(null);
            loadPublicRequests();
        });

        HBox filterBar = new HBox(8, groupFilter, componentFilter, cityFilter, priorityFilter,
                applyBtn, matchProfileBtn, resetBtn);
        filterBar.getStyleClass().add("panel");
        filterBar.setAlignment(Pos.CENTER_LEFT);

        configurePublicRequestsTable();
        VBox.setVgrow(requestsTable, Priority.ALWAYS);

        volunteerBtn.getStyleClass().add("primary-button");
        volunteerBtn.setDisable(true);
        volunteerBtn.setOnAction(e -> openVolunteerDialog());

        Label privacyNote = new Label(
                "Only verified active requests are shown. Volunteering records interest only and requires clinical screening."
        );
        privacyNote.getStyleClass().add("muted-label");

        HBox actionRow = new HBox(12, privacyNote, UiComponents.horizontalSpacer(), volunteerBtn);
        actionRow.setAlignment(Pos.CENTER_LEFT);

        box.getChildren().addAll(filterBar, requestsTable, actionRow);
        return box;
    }

    private Node buildResponsesTab() {
        VBox box = new VBox(12);
        box.setPadding(new Insets(12, 0, 0, 0));

        configureResponsesTable();
        VBox.setVgrow(responsesTable, Priority.ALWAYS);

        withdrawBtn.getStyleClass().add("danger-outline-button");
        withdrawBtn.setDisable(true);
        withdrawBtn.setOnAction(e -> withdrawSelectedResponse());

        HBox actionRow = new HBox(10, UiComponents.horizontalSpacer(), withdrawBtn);
        box.getChildren().addAll(responsesTable, actionRow);
        return box;
    }

    private Node buildHistoryTab() {
        VBox box = new VBox(12);
        box.setPadding(new Insets(12, 0, 0, 0));

        configureHistoryTable();
        VBox.setVgrow(historyTable, Priority.ALWAYS);

        Label note = new Label("Donation history includes only completed donations confirmed by hospital staff.");
        note.getStyleClass().add("muted-label");

        box.getChildren().addAll(note, historyTable);
        return box;
    }

    private void configurePublicRequestsTable() {
        requestsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        requestsTable.setPlaceholder(new Label("No verified active blood requests match the selected filters."));

        TableColumn<DonorPublicRequestView, String> codeCol = new TableColumn<>("Request");
        codeCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().requestCode()));

        TableColumn<DonorPublicRequestView, String> hospCol = new TableColumn<>("Hospital");
        hospCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().hospitalName()));

        TableColumn<DonorPublicRequestView, String> cityCol = new TableColumn<>("Location");
        cityCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().locationCity()));

        TableColumn<DonorPublicRequestView, String> groupCol = new TableColumn<>("Group");
        groupCol.setCellValueFactory(c -> new SimpleStringProperty(
                UiFormatters.formatBloodGroup(c.getValue().bloodGroup())));

        TableColumn<DonorPublicRequestView, String> compCol = new TableColumn<>("Component");
        compCol.setCellValueFactory(c -> new SimpleStringProperty(
                UiFormatters.formatComponent(c.getValue().component())));

        TableColumn<DonorPublicRequestView, String> remCol = new TableColumn<>("Needed");
        remCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().remainingUnits() + " of " + c.getValue().requestedUnits()));

        TableColumn<DonorPublicRequestView, String> priCol = UiComponents.badgeColumn(
                "Priority", 100,
                r -> UiFormatters.formatPriority(r.priority()),
                r -> switch (r.priority()) {
                    case EMERGENCY -> "badge-danger";
                    case URGENT -> "badge-warning";
                    case NORMAL -> "badge-neutral";
                }
        );

        TableColumn<DonorPublicRequestView, String> dueCol = new TableColumn<>("Required By");
        dueCol.setCellValueFactory(c -> new SimpleStringProperty(
                UiFormatters.formatDateTime(c.getValue().requiredBy())));

        requestsTable.getColumns().setAll(List.of(
                codeCol, hospCol, cityCol, groupCol, compCol, remCol, priCol, dueCol));

        requestsTable.getSelectionModel().selectedItemProperty().addListener((obs, o, selected) ->
                volunteerBtn.setDisable(selected == null || donorSelector.getValue() == null));
    }

    private void configureResponsesTable() {
        responsesTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        responsesTable.setPlaceholder(new Label("No volunteer responses recorded for this donor."));

        TableColumn<DonorResponse, String> codeCol = new TableColumn<>("Response");
        codeCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getResponseCode()));

        TableColumn<DonorResponse, String> reqCol = new TableColumn<>("Request");
        reqCol.setCellValueFactory(c -> new SimpleStringProperty(
                requestCodesById.getOrDefault(c.getValue().getRequestId(), "#" + c.getValue().getRequestId())));

        TableColumn<DonorResponse, String> statusCol = UiComponents.badgeColumn(
                "Status", 110,
                r -> r.getStatus().name(),
                r -> switch (r.getStatus()) {
                    case COMPLETED, ACCEPTED -> "badge-success";
                    case CONTACTED -> "badge-info";
                    case PENDING -> "badge-warning";
                    case DECLINED, WITHDRAWN -> "badge-danger";
                }
        );

        TableColumn<DonorResponse, String> consentCol = new TableColumn<>("Contact Shared");
        consentCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().isShareContactConsent() ? "Yes" : "No"));

        TableColumn<DonorResponse, String> msgCol = new TableColumn<>("My Note");
        msgCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getDonorMessage() != null ? c.getValue().getDonorMessage() : "-"));

        TableColumn<DonorResponse, String> hospNoteCol = new TableColumn<>("Hospital Notes");
        hospNoteCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getHospitalNotes() != null ? c.getValue().getHospitalNotes() : "-"));

        TableColumn<DonorResponse, String> dateCol = new TableColumn<>("Responded");
        dateCol.setCellValueFactory(c -> new SimpleStringProperty(
                UiFormatters.formatDateTime(c.getValue().getRespondedAt())));

        responsesTable.getColumns().setAll(List.of(
                codeCol, reqCol, statusCol, consentCol, msgCol, hospNoteCol, dateCol));

        responsesTable.getSelectionModel().selectedItemProperty().addListener((obs, o, selected) ->
                withdrawBtn.setDisable(selected == null
                        || !selected.getStatus().canTransitionTo(DonorResponseStatus.WITHDRAWN)));
    }

    private void configureHistoryTable() {
        historyTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        historyTable.setPlaceholder(new Label("No hospital-confirmed donations recorded yet."));

        TableColumn<DonationHistoryRecord, String> codeCol = new TableColumn<>("Donation Code");
        codeCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getDonationCode()));

        TableColumn<DonationHistoryRecord, String> hospCol = new TableColumn<>("Hospital");
        hospCol.setCellValueFactory(c -> new SimpleStringProperty(
                hospitalNamesById.getOrDefault(c.getValue().getHospitalId(), "#" + c.getValue().getHospitalId())));

        TableColumn<DonationHistoryRecord, String> groupCol = new TableColumn<>("Group");
        groupCol.setCellValueFactory(c -> new SimpleStringProperty(
                UiFormatters.formatBloodGroup(c.getValue().getBloodGroup())));

        TableColumn<DonationHistoryRecord, String> compCol = new TableColumn<>("Component");
        compCol.setCellValueFactory(c -> new SimpleStringProperty(
                UiFormatters.formatComponent(c.getValue().getComponent())));

        TableColumn<DonationHistoryRecord, String> dateCol = new TableColumn<>("Date");
        dateCol.setCellValueFactory(c -> new SimpleStringProperty(
                UiFormatters.formatDate(c.getValue().getDonationDate())));

        TableColumn<DonationHistoryRecord, String> unitsCol = new TableColumn<>("Units");
        unitsCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getUnitsDonated())));

        TableColumn<DonationHistoryRecord, String> byCol = new TableColumn<>("Confirmed By");
        byCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getConfirmedBy()));

        TableColumn<DonationHistoryRecord, String> notesCol = new TableColumn<>("Outcome");
        notesCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getOutcomeNotes() != null ? c.getValue().getOutcomeNotes() : "-"));

        historyTable.getColumns().setAll(List.of(
                codeCol, hospCol, groupCol, compCol, dateCol, unitsCol, byCol, notesCol));
    }

    private void loadInitialData() {
        if (!appContext.isDatabaseAvailable()) {
            showBanner("banner-error", appContext.getConnectionErrorMessage(), true);
            return;
        }
        Long previousDonorId = donorSelector.getValue() != null ? donorSelector.getValue().getId() : null;
        appContext.getTaskRunner().run(
                () -> {
                    List<Donor> donors = appContext.getDonorService().getAllDonors();
                    List<Hospital> hospitals = appContext.getHospitalService().getAllHospitals();
                    List<BloodRequest> allRequests = appContext.getRequestService().getAllRequests();
                    List<DonorPublicRequestView> publicReqs =
                            appContext.getRequestService().getPublicVerifiedActiveRequests(
                                    groupFilter.getValue(),
                                    componentFilter.getValue(),
                                    cityFilter.getText(),
                                    priorityFilter.getValue()
                            );
                    return new PortalSnapshot(donors, hospitals, allRequests, publicReqs);
                },
                snapshot -> {
                    hospitalNamesById.clear();
                    snapshot.hospitals().forEach(h -> hospitalNamesById.put(h.getId(), h.getName()));
                    requestCodesById.clear();
                    snapshot.allRequests().forEach(r -> requestCodesById.put(r.getId(), r.getRequestCode()));

                    donorSelector.setItems(FXCollections.observableArrayList(snapshot.donors()));
                    if (previousDonorId != null) {
                        snapshot.donors().stream()
                                .filter(d -> d.getId().equals(previousDonorId))
                                .findFirst()
                                .ifPresent(donorSelector::setValue);
                    }
                    if (donorSelector.getValue() == null && !snapshot.donors().isEmpty()) {
                        Donor preferred = snapshot.donors().stream()
                                .filter(d -> "DON-DEMO-0001".equals(d.getDonorCode()))
                                .findFirst()
                                .orElseGet(() -> snapshot.donors().stream()
                                        .filter(d -> d.getAvailabilityStatus() == DonorAvailabilityStatus.AVAILABLE)
                                        .findFirst()
                                        .orElse(snapshot.donors().get(0)));
                        donorSelector.setValue(preferred);
                    }
                    requestsTable.setItems(FXCollections.observableArrayList(snapshot.publicRequests()));
                    if (!snapshot.publicRequests().isEmpty()
                            && requestsTable.getSelectionModel().getSelectedItem() == null) {
                        requestsTable.getSelectionModel().selectFirst();
                    }
                    volunteerBtn.setDisable(donorSelector.getValue() == null
                            || requestsTable.getSelectionModel().getSelectedItem() == null);
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        );
    }

    private void loadDemoData() {
        if (!appContext.isDatabaseAvailable()) {
            showBanner("banner-error", appContext.getConnectionErrorMessage(), true);
            return;
        }
        appContext.getTaskRunner().run(
                () -> appContext.getDemoDataService().loadDemoData(),
                result -> {
                    loadInitialData();
                    onStatusChanged.run();
                    if (result.totalCreated() == 0) {
                        showBanner("banner-info",
                                "Demo dataset is already loaded (no duplicate records created).", false);
                    } else {
                        showBanner("banner-success",
                                String.format("Loaded demo data: %d hospital(s), %d donor(s), %d request(s), %d response(s).",
                                        result.hospitalsCreated(), result.donorsCreated(),
                                        result.requestsCreated(), result.responsesCreated()),
                                false);
                    }
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        );
    }

    private void loadPublicRequests() {
        if (!appContext.isDatabaseAvailable()) {
            showBanner("banner-error", appContext.getConnectionErrorMessage(), true);
            return;
        }
        appContext.getTaskRunner().run(
                () -> appContext.getRequestService().getPublicVerifiedActiveRequests(
                        groupFilter.getValue(),
                        componentFilter.getValue(),
                        cityFilter.getText(),
                        priorityFilter.getValue()
                ),
                rows -> {
                    requestsTable.setItems(FXCollections.observableArrayList(rows));
                    if (!rows.isEmpty() && requestsTable.getSelectionModel().getSelectedItem() == null) {
                        requestsTable.getSelectionModel().selectFirst();
                    }
                    volunteerBtn.setDisable(donorSelector.getValue() == null
                            || requestsTable.getSelectionModel().getSelectedItem() == null);
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        );
    }

    private void onDonorSelected(Donor donor) {
        editProfileBtn.setDisable(donor == null);
        volunteerBtn.setDisable(donor == null || requestsTable.getSelectionModel().getSelectedItem() == null);
        if (donor == null) {
            profileSummaryLabel.setText("Register or select a donor profile.");
            responsesTable.getItems().clear();
            historyTable.getItems().clear();
            return;
        }
        profileSummaryLabel.setText(
                "Status: " + donor.getAvailabilityStatus()
                        + " | Consent to share contact: " + (donor.isConsentToShareContact() ? "Yes" : "No")
                        + " | Last donation: " + UiFormatters.formatDate(donor.getLastDonationDate())
        );
        loadDonorActivity(donor.getId());
    }

    private void loadDonorActivity(long donorId) {
        if (!appContext.isDatabaseAvailable()) {
            return;
        }
        appContext.getTaskRunner().run(
                () -> new DonorActivity(
                        appContext.getDonorConnectionService().getResponsesByDonor(donorId),
                        appContext.getDonorConnectionService().getDonationHistoryByDonor(donorId)
                ),
                activity -> {
                    responsesTable.setItems(FXCollections.observableArrayList(activity.responses()));
                    historyTable.setItems(FXCollections.observableArrayList(activity.history()));
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        );
    }

    private void openDonorDialog(Donor existing) {
        if (!appContext.isDatabaseAvailable()) {
            showBanner("banner-error", appContext.getConnectionErrorMessage(), true);
            return;
        }
        boolean editing = existing != null;
        Dialog<Donor> dialog = new Dialog<>();
        dialog.setTitle(editing ? "Edit Donor Profile" : "Register Donor Profile");
        dialog.setHeaderText(editing ? "Update " + existing.getFullName() : "Enter donor profile details");
        ButtonType saveType = new ButtonType(editing ? "Save Changes" : "Register", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(saveType, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(16));

        String demoTag = String.format("%04d", Math.abs(System.currentTimeMillis() % 10000));
        TextField nameField = new TextField(editing ? existing.getFullName() : "Kiran Demo " + demoTag);
        ComboBox<BloodGroup> groupBox = new ComboBox<>(FXCollections.observableArrayList(BloodGroup.values()));
        groupBox.setValue(editing ? existing.getBloodGroup() : BloodGroup.O_POSITIVE);
        groupBox.setConverter(nullableConverter("Select group", UiFormatters::formatBloodGroup));
        groupBox.setMaxWidth(Double.MAX_VALUE);

        TextField cityField = new TextField(editing ? existing.getCity() : "Mysuru");
        TextField stateField = new TextField(editing ? existing.getState() : "Karnataka");
        TextField postalField = new TextField(editing ? existing.getPostalCode() : "570001");
        TextField phoneField = new TextField(editing ? existing.getContactNumber() : "+91-90000-" + demoTag);
        TextField emailField = new TextField(
                editing ? existing.getEmail() : "donor." + demoTag + "@demo.bloodbridge.invalid");
        ComboBox<DonorAvailabilityStatus> availBox = new ComboBox<>(
                FXCollections.observableArrayList(DonorAvailabilityStatus.values()));
        availBox.setValue(editing ? existing.getAvailabilityStatus() : DonorAvailabilityStatus.AVAILABLE);
        availBox.setMaxWidth(Double.MAX_VALUE);

        CheckBox consentCheck = new CheckBox("Consent to share my contact details with authorized hospitals");
        consentCheck.setSelected(!editing || existing.isConsentToShareContact());

        TextField notesField = new TextField(
                editing && existing.getNotes() != null ? existing.getNotes()
                        : (editing ? "" : "[ACADEMIC DEMO] Fictional donor profile"));
        Label errorLabel = new Label();
        errorLabel.setStyle("-fx-text-fill: #B91C1C; -fx-font-size: 12px;");
        errorLabel.setWrapText(true);

        grid.addRow(0, new Label("Full Name *"), nameField);
        grid.addRow(1, new Label("Blood Group *"), groupBox);
        grid.addRow(2, new Label("City *"), cityField);
        grid.addRow(3, new Label("State *"), stateField);
        grid.addRow(4, new Label("Postal Code *"), postalField);
        grid.addRow(5, new Label("Phone *"), phoneField);
        grid.addRow(6, new Label("Email *"), emailField);
        grid.addRow(7, new Label("Availability *"), availBox);
        grid.addRow(8, new Label("Notes"), notesField);
        grid.add(consentCheck, 0, 9, 2, 1);
        grid.add(errorLabel, 0, 10, 2, 1);

        dialog.getDialogPane().setContent(grid);

        Button okBtn = (Button) dialog.getDialogPane().lookupButton(saveType);
        okBtn.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            try {
                Donor draft = new Donor(
                        editing ? existing.getDonorCode() : null,
                        nameField.getText(), groupBox.getValue(),
                        cityField.getText(), stateField.getText(), postalField.getText(),
                        phoneField.getText(), emailField.getText(), availBox.getValue(),
                        consentCheck.isSelected(), notesField.getText()
                );
                draft.validate(LocalDate.now());
            } catch (RuntimeException ex) {
                errorLabel.setText(ex.getMessage());
                event.consume();
            }
        });

        dialog.setResultConverter(btn -> btn == saveType ? new Donor(
                editing ? existing.getId() : null,
                editing ? existing.getDonorCode() : null,
                nameField.getText(), groupBox.getValue(),
                cityField.getText(), stateField.getText(), postalField.getText(),
                phoneField.getText(), emailField.getText(), availBox.getValue(),
                consentCheck.isSelected(),
                editing ? existing.getLastDonationDate() : null,
                notesField.getText(), null, null
        ) : null);

        dialog.showAndWait().ifPresent(donor -> appContext.getTaskRunner().run(
                () -> editing
                        ? appContext.getDonorService().updateDonorProfile(
                        existing.getId(), donor.getFullName(), donor.getBloodGroup(),
                        donor.getCity(), donor.getState(), donor.getPostalCode(),
                        donor.getContactNumber(), donor.getEmail(),
                        donor.getAvailabilityStatus(), donor.isConsentToShareContact(), donor.getNotes())
                        : appContext.getDonorService().registerDonor(donor),
                saved -> {
                    showBanner("banner-success",
                            (editing ? "Updated donor " : "Registered donor ") + saved.getDonorCode() + ".", false);
                    loadInitialData();
                    donorSelector.setValue(saved);
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        ));
    }

    private void openVolunteerDialog() {
        Donor donor = donorSelector.getValue();
        DonorPublicRequestView req = requestsTable.getSelectionModel().getSelectedItem();
        if (donor == null || req == null) {
            return;
        }

        Dialog<VolunteerInput> dialog = new Dialog<>();
        dialog.setTitle("Volunteer to Donate");
        dialog.setHeaderText("Offer to donate for " + req.requestCode() + " (" + req.hospitalName() + ")");
        ButtonType submitType = new ButtonType("I'm Willing to Donate", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(submitType, ButtonType.CANCEL);

        VBox content = new VBox(10);
        content.setPadding(new Insets(16));
        Label info = new Label(
                "Offering to donate expresses availability only. Hospital staff will conduct "
                        + "clinical screening before confirming any donation."
        );
        info.setWrapText(true);
        info.getStyleClass().add("muted-label");

        CheckBox consentCheck = new CheckBox("Share my phone & email with " + req.hospitalName());
        consentCheck.setSelected(donor.isConsentToShareContact());

        TextArea msgArea = new TextArea();
        msgArea.setPromptText("Optional availability note for the hospital");
        msgArea.setPrefRowCount(2);

        content.getChildren().addAll(info, consentCheck, new Label("Message (Optional)"), msgArea);
        dialog.getDialogPane().setContent(content);
        dialog.setResultConverter(btn -> btn == submitType
                ? new VolunteerInput(consentCheck.isSelected(), msgArea.getText())
                : null);

        dialog.showAndWait().ifPresent(input -> appContext.getTaskRunner().run(
                () -> appContext.getDonorConnectionService().volunteerToDonate(
                        donor.getId(), req.requestId(), input.shareConsent(), input.message()),
                saved -> {
                    showBanner("banner-success",
                            "Volunteer response " + saved.getResponseCode() + " recorded as PENDING.", false);
                    loadDonorActivity(donor.getId());
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        ));
    }

    private void withdrawSelectedResponse() {
        Donor donor = donorSelector.getValue();
        DonorResponse selected = responsesTable.getSelectionModel().getSelectedItem();
        if (donor == null || selected == null) {
            return;
        }
        if (!UiComponents.confirmAction("Withdraw Response",
                "Withdraw volunteer response " + selected.getResponseCode() + "?",
                "The hospital will no longer see this as an active offer.")) {
            return;
        }
        appContext.getTaskRunner().run(
                () -> appContext.getDonorConnectionService().withdrawResponse(selected.getId(), donor.getId()),
                withdrawn -> {
                    showBanner("banner-success",
                            "Withdrew response " + withdrawn.getResponseCode() + ".", false);
                    loadDonorActivity(donor.getId());
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        );
    }

    private static <T> StringConverter<T> nullableConverter(String nullLabel, java.util.function.Function<T, String> fn) {
        return new StringConverter<>() {
            @Override
            public String toString(T obj) {
                return obj == null ? nullLabel : fn.apply(obj);
            }

            @Override
            public T fromString(String s) {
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

    private record PortalSnapshot(
            List<Donor> donors,
            List<Hospital> hospitals,
            List<BloodRequest> allRequests,
            List<DonorPublicRequestView> publicRequests
    ) {
    }

    private record DonorActivity(List<DonorResponse> responses, List<DonationHistoryRecord> history) {
    }

    private record VolunteerInput(boolean shareConsent, String message) {
    }
}
