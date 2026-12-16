package com.bloodbridge.presentation.javafx.view;

import com.bloodbridge.domain.enums.DonorResponseStatus;
import com.bloodbridge.domain.enums.RequestVerificationStatus;
import com.bloodbridge.domain.model.BloodRequest;
import com.bloodbridge.domain.model.DonorMatchResult;
import com.bloodbridge.domain.model.DonorMatchResult.MatchedDonorCandidate;
import com.bloodbridge.domain.model.Hospital;
import com.bloodbridge.domain.model.HospitalDonorResponseView;
import com.bloodbridge.presentation.javafx.AppContext;
import com.bloodbridge.presentation.javafx.AppSession;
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
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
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
 * Hospital donor-coordination screen for verifying patient-family requests, running smart
 * donor matching (with clinical screening notices), reviewing volunteer responses, and
 * confirming completed donations.
 */
public final class DonorCoordinationView {

    private final AppContext appContext;
    private final AppSession session;
    private final Runnable onStatusChanged;

    private final VBox bannerBox = new VBox();

    // Verification tab
    private final TableView<BloodRequest> pendingVerificationTable = new TableView<>();
    private final Button verifyBtn = new Button("Verify & Publish");
    private final Button rejectBtn = new Button("Reject");

    // Coordination & Matching tab
    private final ComboBox<BloodRequest> requestSelector = new ComboBox<>();
    private final CheckBox showAllResponsesCheck = new CheckBox("Show all requests' responses");
    private final TableView<HospitalDonorResponseView> responsesTable = new TableView<>();
    private final Button contactedBtn = new Button("Mark Contacted");
    private final Button acceptBtn = new Button("Accept");
    private final Button declineBtn = new Button("Decline");
    private final Button confirmDonationBtn = new Button("Confirm Completed Donation");

    private final VBox matchBannerBox = new VBox();
    private final TableView<MatchedDonorCandidate> potentialDonorsTable = new TableView<>();

    private final Map<Long, String> hospitalNames = new HashMap<>();

    public DonorCoordinationView(AppContext appContext, AppSession session, Runnable onStatusChanged) {
        this.appContext = appContext;
        this.session = session;
        this.onStatusChanged = onStatusChanged;
    }

    public Node build() {
        VBox root = new VBox(14);
        root.getStyleClass().add("page-container");

        Label title = new Label("Donor Coordination");
        title.getStyleClass().add("page-title");

        Button refreshBtn = new Button("Refresh");
        refreshBtn.getStyleClass().add("secondary-button");
        refreshBtn.setOnAction(e -> loadAllData());

        HBox header = new HBox(12, title, UiComponents.horizontalSpacer(), refreshBtn);
        header.setAlignment(Pos.CENTER_LEFT);

        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getTabs().addAll(
                new Tab("Responses & Smart Donor Matching", buildCoordinationTab()),
                new Tab("Family Request Verification", buildVerificationTab())
        );
        VBox.setVgrow(tabs, Priority.ALWAYS);

        root.getChildren().addAll(header, bannerBox, tabs);
        loadAllData();
        return root;
    }

    private Node buildCoordinationTab() {
        VBox box = new VBox(12);
        box.setPadding(new Insets(12, 0, 0, 0));

        requestSelector.setPrefWidth(460);
        requestSelector.setConverter(new StringConverter<>() {
            @Override
            public String toString(BloodRequest req) {
                if (req == null) {
                    return "Select blood request...";
                }
                return req.getRequestCode() + " | "
                        + UiFormatters.formatBloodGroup(req.getBloodGroup()) + " / "
                        + UiFormatters.formatComponent(req.getComponent())
                        + " | " + (req.getLocationCity() != null ? req.getLocationCity() : "-")
                        + " | " + req.getStatus() + " (" + req.getVerificationStatus() + ")";
            }

            @Override
            public BloodRequest fromString(String s) {
                return null;
            }
        });
        requestSelector.valueProperty().addListener((obs, o, selected) -> onRequestSelected(selected));

        Button runDonorMatchBtn = new Button("Find Potential Donors");
        runDonorMatchBtn.getStyleClass().add("primary-button");
        runDonorMatchBtn.setOnAction(e -> runPotentialDonorMatch());

        HBox selectorBar = new HBox(10, new Label("Blood Request:"), requestSelector, runDonorMatchBtn);
        selectorBar.getStyleClass().add("panel");
        selectorBar.setAlignment(Pos.CENTER_LEFT);

        // Volunteer responses panel
        configureResponsesTable();
        contactedBtn.getStyleClass().add("secondary-button");
        acceptBtn.getStyleClass().add("secondary-button");
        declineBtn.getStyleClass().add("danger-outline-button");
        confirmDonationBtn.getStyleClass().add("primary-button");
        updateResponseActionButtons(null);

        contactedBtn.setOnAction(e -> updateSelectedResponseStatus(DonorResponseStatus.CONTACTED));
        acceptBtn.setOnAction(e -> updateSelectedResponseStatus(DonorResponseStatus.ACCEPTED));
        declineBtn.setOnAction(e -> updateSelectedResponseStatus(DonorResponseStatus.DECLINED));
        confirmDonationBtn.setOnAction(e -> openConfirmDonationDialog());

        showAllResponsesCheck.setSelected(true);
        showAllResponsesCheck.selectedProperty().addListener((obs, o, n) -> reloadResponses());

        HBox responseActions = new HBox(8,
                new Label("Volunteer Responses:"),
                showAllResponsesCheck,
                UiComponents.horizontalSpacer(),
                contactedBtn, acceptBtn, declineBtn, confirmDonationBtn
        );
        responseActions.setAlignment(Pos.CENTER_LEFT);

        VBox responsesPanel = new VBox(8, responseActions, responsesTable);
        responsesPanel.getStyleClass().add("panel");
        VBox.setVgrow(responsesTable, Priority.ALWAYS);
        VBox.setVgrow(responsesPanel, Priority.ALWAYS);

        // Smart donor matching panel
        configurePotentialDonorsTable();
        Label matchHeader = new Label("Potential Matching Donors (Requires Clinical Screening)");
        matchHeader.getStyleClass().add("section-title");
        VBox matchPanel = new VBox(8, matchHeader, matchBannerBox, potentialDonorsTable);
        matchPanel.getStyleClass().add("panel");
        matchPanel.setPrefHeight(210);
        VBox.setVgrow(potentialDonorsTable, Priority.ALWAYS);

        box.getChildren().addAll(selectorBar, responsesPanel, matchPanel);
        return box;
    }

    private Node buildVerificationTab() {
        VBox box = new VBox(12);
        box.setPadding(new Insets(12, 0, 0, 0));

        configurePendingVerificationTable();
        VBox.setVgrow(pendingVerificationTable, Priority.ALWAYS);

        verifyBtn.getStyleClass().add("primary-button");
        rejectBtn.getStyleClass().add("danger-outline-button");
        verifyBtn.setDisable(true);
        rejectBtn.setDisable(true);

        verifyBtn.setOnAction(e -> verifySelectedFamilyRequest(true));
        rejectBtn.setOnAction(e -> verifySelectedFamilyRequest(false));

        Label note = new Label("Patient-family blood requests remain hidden from donors until verified by hospital staff.");
        note.getStyleClass().add("muted-label");

        HBox actions = new HBox(10, note, UiComponents.horizontalSpacer(), rejectBtn, verifyBtn);
        actions.setAlignment(Pos.CENTER_LEFT);

        box.getChildren().addAll(pendingVerificationTable, actions);
        return box;
    }

    private void configurePendingVerificationTable() {
        pendingVerificationTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        pendingVerificationTable.setPlaceholder(new Label("No family blood requests awaiting verification."));

        TableColumn<BloodRequest, String> codeCol = new TableColumn<>("Request Code");
        codeCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getRequestCode()));

        TableColumn<BloodRequest, String> hospCol = new TableColumn<>("Hospital");
        hospCol.setCellValueFactory(c -> new SimpleStringProperty(
                hospitalNames.getOrDefault(c.getValue().getHospitalId(), "#" + c.getValue().getHospitalId())));

        TableColumn<BloodRequest, String> cityCol = new TableColumn<>("Location");
        cityCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getLocationCity()));

        TableColumn<BloodRequest, String> subCol = new TableColumn<>("Submitted By");
        subCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getSubmittedByName() != null ? c.getValue().getSubmittedByName() : "-"));

        TableColumn<BloodRequest, String> contactCol = new TableColumn<>("Family Contact");
        contactCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getSubmittedByContact() != null ? c.getValue().getSubmittedByContact() : "-"));

        TableColumn<BloodRequest, String> groupCol = new TableColumn<>("Group");
        groupCol.setCellValueFactory(c -> new SimpleStringProperty(
                UiFormatters.formatBloodGroup(c.getValue().getBloodGroup())));

        TableColumn<BloodRequest, String> compCol = new TableColumn<>("Component");
        compCol.setCellValueFactory(c -> new SimpleStringProperty(
                UiFormatters.formatComponent(c.getValue().getComponent())));

        TableColumn<BloodRequest, String> unitsCol = new TableColumn<>("Units");
        unitsCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getRequestedUnits())));

        pendingVerificationTable.getColumns().setAll(List.of(
                codeCol, hospCol, cityCol, subCol, contactCol, groupCol, compCol, unitsCol));

        pendingVerificationTable.getSelectionModel().selectedItemProperty().addListener((obs, o, selected) -> {
            verifyBtn.setDisable(selected == null);
            rejectBtn.setDisable(selected == null);
        });
    }

    private void configureResponsesTable() {
        responsesTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        responsesTable.setPlaceholder(new Label("No donor volunteer responses for this request."));

        TableColumn<HospitalDonorResponseView, String> codeCol = new TableColumn<>("Response");
        codeCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().responseCode()));

        TableColumn<HospitalDonorResponseView, String> reqCol = new TableColumn<>("Request");
        reqCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().requestCode()));

        TableColumn<HospitalDonorResponseView, String> donorCol = new TableColumn<>("Donor");
        donorCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().donorName() + " (" + c.getValue().donorCode() + ")"));

        TableColumn<HospitalDonorResponseView, String> groupCol = new TableColumn<>("Group");
        groupCol.setCellValueFactory(c -> new SimpleStringProperty(
                UiFormatters.formatBloodGroup(c.getValue().bloodGroup())));

        TableColumn<HospitalDonorResponseView, String> cityCol = new TableColumn<>("City");
        cityCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().donorCity()));

        TableColumn<HospitalDonorResponseView, String> statusCol = UiComponents.badgeColumn(
                "Status", 105,
                r -> r.responseStatus().name(),
                r -> switch (r.responseStatus()) {
                    case COMPLETED, ACCEPTED -> "badge-success";
                    case CONTACTED -> "badge-info";
                    case PENDING -> "badge-warning";
                    case DECLINED, WITHDRAWN -> "badge-danger";
                }
        );

        TableColumn<HospitalDonorResponseView, String> phoneCol = new TableColumn<>("Phone");
        phoneCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().contactPhone()));

        TableColumn<HospitalDonorResponseView, String> emailCol = new TableColumn<>("Email");
        emailCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().contactEmail()));

        TableColumn<HospitalDonorResponseView, String> msgCol = new TableColumn<>("Donor Message");
        msgCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().donorMessage() != null ? c.getValue().donorMessage() : "-"));

        responsesTable.getColumns().setAll(List.of(
                codeCol, reqCol, donorCol, groupCol, cityCol, statusCol, phoneCol, emailCol, msgCol));

        responsesTable.getSelectionModel().selectedItemProperty().addListener((obs, o, selected) ->
                updateResponseActionButtons(selected));
    }

    private void configurePotentialDonorsTable() {
        potentialDonorsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        potentialDonorsTable.setPlaceholder(new Label("Click 'Find Potential Donors' to run matching."));

        TableColumn<MatchedDonorCandidate, String> codeCol = new TableColumn<>("Donor Code");
        codeCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().donorCode()));

        TableColumn<MatchedDonorCandidate, String> nameCol = new TableColumn<>("Name");
        nameCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().donorName()));

        TableColumn<MatchedDonorCandidate, String> groupCol = new TableColumn<>("Group");
        groupCol.setCellValueFactory(c -> new SimpleStringProperty(
                UiFormatters.formatBloodGroup(c.getValue().bloodGroup())));

        TableColumn<MatchedDonorCandidate, String> cityCol = new TableColumn<>("City");
        cityCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().city()));

        TableColumn<MatchedDonorCandidate, String> localCol = new TableColumn<>("Same City");
        localCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().sameCityMatch() ? "Yes" : "No"));

        TableColumn<MatchedDonorCandidate, String> lastCol = new TableColumn<>("Last Donation");
        lastCol.setCellValueFactory(c -> new SimpleStringProperty(
                UiFormatters.formatDate(c.getValue().lastDonationDate())));

        potentialDonorsTable.getColumns().setAll(List.of(
                codeCol, nameCol, groupCol, cityCol, localCol, lastCol));
    }

    private void updateResponseActionButtons(HospitalDonorResponseView selected) {
        if (selected == null) {
            contactedBtn.setDisable(true);
            acceptBtn.setDisable(true);
            declineBtn.setDisable(true);
            confirmDonationBtn.setDisable(true);
            return;
        }
        DonorResponseStatus st = selected.responseStatus();
        contactedBtn.setDisable(!st.canTransitionTo(DonorResponseStatus.CONTACTED));
        acceptBtn.setDisable(!st.canTransitionTo(DonorResponseStatus.ACCEPTED));
        declineBtn.setDisable(!st.canTransitionTo(DonorResponseStatus.DECLINED));
        confirmDonationBtn.setDisable(st != DonorResponseStatus.ACCEPTED);
    }

    private void loadAllData() {
        if (!appContext.isDatabaseAvailable()) {
            showBanner("banner-error", appContext.getConnectionErrorMessage(), true);
            return;
        }
        Long previousId = requestSelector.getValue() != null ? requestSelector.getValue().getId() : null;
        appContext.getTaskRunner().run(
                () -> new CoordSnapshot(
                        appContext.getHospitalService().getAllHospitals(),
                        appContext.getRequestService().getAllRequests()
                ),
                snapshot -> {
                    hospitalNames.clear();
                    snapshot.hospitals().forEach(h -> hospitalNames.put(h.getId(), h.getName()));

                    List<BloodRequest> pendingVerif = snapshot.requests().stream()
                            .filter(r -> r.getVerificationStatus() == RequestVerificationStatus.PENDING_VERIFICATION)
                            .toList();
                    pendingVerificationTable.setItems(FXCollections.observableArrayList(pendingVerif));

                    requestSelector.setItems(FXCollections.observableArrayList(snapshot.requests()));
                    if (previousId != null) {
                        snapshot.requests().stream()
                                .filter(r -> r.getId().equals(previousId))
                                .findFirst()
                                .ifPresent(requestSelector::setValue);
                    }
                    if (requestSelector.getValue() == null && !snapshot.requests().isEmpty()) {
                        BloodRequest preferred = snapshot.requests().stream()
                                .filter(r -> "REQ-DEMO-0002".equals(r.getRequestCode()))
                                .findFirst()
                                .orElseGet(() -> snapshot.requests().stream()
                                        .filter(BloodRequest::isPubliclyVisibleToDonors)
                                        .findFirst()
                                        .orElse(snapshot.requests().get(0)));
                        requestSelector.setValue(preferred);
                    }
                    if (showAllResponsesCheck.isSelected()) {
                        reloadResponses();
                    }
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        );
    }

    private void onRequestSelected(BloodRequest req) {
        potentialDonorsTable.getItems().clear();
        matchBannerBox.getChildren().clear();
        if (!showAllResponsesCheck.isSelected()) {
            reloadResponses();
        }
    }

    private void reloadResponses() {
        if (!appContext.isDatabaseAvailable()) {
            return;
        }
        boolean showAll = showAllResponsesCheck.isSelected();
        BloodRequest selectedReq = requestSelector.getValue();
        if (!showAll && selectedReq == null) {
            responsesTable.getItems().clear();
            return;
        }
        appContext.getTaskRunner().run(
                () -> showAll
                        ? appContext.getDonorConnectionService().getAllResponses(session.getRoleLabel())
                        : appContext.getDonorConnectionService().getResponsesForRequest(
                                selectedReq.getId(), session.getRoleLabel()),
                list -> responsesTable.setItems(FXCollections.observableArrayList(list)),
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        );
    }

    private void runPotentialDonorMatch() {
        BloodRequest req = requestSelector.getValue();
        if (req == null || !appContext.isDatabaseAvailable()) {
            return;
        }
        appContext.getTaskRunner().run(
                () -> appContext.getDonorConnectionService().findPotentialDonorsForRequest(req.getId()),
                this::applyMatchResult,
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        );
    }

    private void applyMatchResult(DonorMatchResult result) {
        String style = result.isEligibilityConfigured() ? "banner-warning" : "banner-error";
        matchBannerBox.getChildren().setAll(
                UiComponents.createBanner(style, result.getEligibilityMessage(), null)
        );
        potentialDonorsTable.setItems(FXCollections.observableArrayList(result.getPotentialDonors()));
    }

    private void updateSelectedResponseStatus(DonorResponseStatus targetStatus) {
        HospitalDonorResponseView selected = responsesTable.getSelectionModel().getSelectedItem();
        if (selected == null || !appContext.isDatabaseAvailable()) {
            return;
        }
        appContext.getTaskRunner().run(
                () -> appContext.getDonorConnectionService().updateResponseByHospital(
                        selected.responseId(),
                        targetStatus,
                        session.getOperatorName(),
                        "Updated via Donor Coordination"
                ),
                updated -> {
                    showBanner("banner-success",
                            "Updated " + updated.getResponseCode() + " to " + updated.getStatus() + ".", false);
                    reloadResponses();
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        );
    }

    private void openConfirmDonationDialog() {
        HospitalDonorResponseView selected = responsesTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        Dialog<DonationConfirmInput> dialog = new Dialog<>();
        dialog.setTitle("Confirm Completed Donation");
        dialog.setHeaderText("Record completed donation for " + selected.donorName());
        ButtonType confirmType = new ButtonType("Confirm Donation", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(confirmType, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(16));

        DatePicker datePicker = new DatePicker(LocalDate.now());
        Spinner<Integer> unitsSpinner = new Spinner<>(1, 5, 1);
        TextField notesField = new TextField("Completed screening and donation");

        grid.addRow(0, new Label("Donation Date *"), datePicker);
        grid.addRow(1, new Label("Units Donated *"), unitsSpinner);
        grid.addRow(2, new Label("Outcome Notes"), notesField);
        dialog.getDialogPane().setContent(grid);

        dialog.setResultConverter(btn -> btn == confirmType
                ? new DonationConfirmInput(datePicker.getValue(), unitsSpinner.getValue(), notesField.getText())
                : null);

        dialog.showAndWait().ifPresent(input -> appContext.getTaskRunner().run(
                () -> appContext.getDonorConnectionService().confirmCompletedDonation(
                        selected.responseId(),
                        session.getOperatorName(),
                        input.date(),
                        input.units(),
                        input.notes()
                ),
                record -> {
                    showBanner("banner-success",
                            "Recorded donation " + record.getDonationCode() + " for donor "
                                    + selected.donorCode() + ".", false);
                    reloadResponses();
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        ));
    }

    private void verifySelectedFamilyRequest(boolean approve) {
        BloodRequest selected = pendingVerificationTable.getSelectionModel().getSelectedItem();
        if (selected == null || !appContext.isDatabaseAvailable()) {
            return;
        }
        String action = approve ? "Verify" : "Reject";
        if (!UiComponents.confirmAction(action + " Family Request",
                action + " request " + selected.getRequestCode() + "?",
                approve
                        ? "Verified requests become visible on the public Donor Dashboard."
                        : "Rejected requests are cancelled and hidden from donors.")) {
            return;
        }
        appContext.getTaskRunner().run(
                () -> approve
                        ? appContext.getRequestService().verifyRequest(
                        selected.getId(), session.getOperatorName(), "Verified by hospital staff")
                        : appContext.getRequestService().rejectRequestVerification(
                        selected.getId(), session.getOperatorName(), "Verification rejected"),
                updated -> {
                    showBanner("banner-success",
                            updated.getRequestCode() + " verification status: "
                                    + updated.getVerificationStatus() + ".", false);
                    loadAllData();
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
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
                    loadAllData();
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), true)
        ) : null;
        bannerBox.getChildren().setAll(UiComponents.createBanner(styleClass, message, retry));
    }

    private record CoordSnapshot(List<Hospital> hospitals, List<BloodRequest> requests) {
    }

    private record DonationConfirmInput(LocalDate date, int units, String notes) {
    }
}
