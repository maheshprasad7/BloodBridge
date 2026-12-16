package com.bloodbridge.presentation.javafx.view;

import com.bloodbridge.domain.enums.HospitalType;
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
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Optional;

/**
 * Hospital management screen supporting registration, search, editing, and activation/deactivation.
 */
public final class HospitalsView {

    private final AppContext appContext;
    private final Runnable onStatusChanged;

    private final VBox bannerBox = new VBox();
    private final TextField searchField = new TextField();
    private final TableView<Hospital> table = new TableView<>();
    private final Button editBtn = new Button("Edit Selected");
    private final Button toggleActiveBtn = new Button("Deactivate");

    public HospitalsView(AppContext appContext, Runnable onStatusChanged) {
        this.appContext = appContext;
        this.onStatusChanged = onStatusChanged;
    }

    public Node build() {
        VBox root = new VBox(14);
        root.getStyleClass().add("page-container");

        Label title = new Label("Hospitals");
        title.getStyleClass().add("page-title");

        Button addBtn = new Button("+ Add Hospital");
        addBtn.getStyleClass().add("primary-button");
        addBtn.setOnAction(e -> openHospitalDialog(null));

        HBox header = new HBox(12, title, UiComponents.horizontalSpacer(), addBtn);
        header.setAlignment(Pos.CENTER_LEFT);

        searchField.setPromptText("Search by hospital name or city...");
        searchField.setPrefWidth(280);
        searchField.setOnAction(e -> loadHospitals(searchField.getText()));

        Button searchBtn = new Button("Search");
        searchBtn.getStyleClass().add("secondary-button");
        searchBtn.setOnAction(e -> loadHospitals(searchField.getText()));

        Button clearBtn = new Button("Clear");
        clearBtn.getStyleClass().add("secondary-button");
        clearBtn.setOnAction(e -> {
            searchField.clear();
            loadHospitals(null);
        });

        HBox toolbar = new HBox(10, searchField, searchBtn, clearBtn, UiComponents.horizontalSpacer(),
                editBtn, toggleActiveBtn);
        toolbar.getStyleClass().add("panel");
        toolbar.setAlignment(Pos.CENTER_LEFT);

        editBtn.getStyleClass().add("secondary-button");
        toggleActiveBtn.getStyleClass().add("danger-outline-button");
        editBtn.setDisable(true);
        toggleActiveBtn.setDisable(true);

        editBtn.setOnAction(e -> {
            Hospital selected = table.getSelectionModel().getSelectedItem();
            if (selected != null) {
                openHospitalDialog(selected);
            }
        });
        toggleActiveBtn.setOnAction(e -> toggleSelectedStatus());

        configureTable();
        VBox.setVgrow(table, Priority.ALWAYS);

        root.getChildren().addAll(header, bannerBox, toolbar, table);
        loadHospitals(null);
        return root;
    }

    private void configureTable() {
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("No hospitals match the current criteria."));

        TableColumn<Hospital, String> codeCol = new TableColumn<>("Code");
        codeCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getHospitalCode()));

        TableColumn<Hospital, String> nameCol = new TableColumn<>("Hospital Name");
        nameCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getName()));

        TableColumn<Hospital, String> typeCol = new TableColumn<>("Type");
        typeCol.setCellValueFactory(c -> new SimpleStringProperty(
                UiFormatters.formatHospitalType(c.getValue().getHospitalType())));

        TableColumn<Hospital, String> cityCol = new TableColumn<>("City");
        cityCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getCity()));

        TableColumn<Hospital, String> stateCol = new TableColumn<>("State");
        stateCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getState()));

        TableColumn<Hospital, String> phoneCol = new TableColumn<>("Contact");
        phoneCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getContactNumber()));

        TableColumn<Hospital, String> emailCol = new TableColumn<>("Email");
        emailCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getEmail()));

        TableColumn<Hospital, String> statusCol = UiComponents.badgeColumn(
                "Status", 95,
                h -> h.isActive() ? "ACTIVE" : "INACTIVE",
                h -> h.isActive() ? "badge-success" : "badge-neutral"
        );

        table.getColumns().setAll(List.of(codeCol, nameCol, typeCol, cityCol, stateCol, phoneCol, emailCol, statusCol));

        table.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, selected) -> {
            boolean hasSelection = selected != null;
            editBtn.setDisable(!hasSelection);
            toggleActiveBtn.setDisable(!hasSelection);
            if (hasSelection) {
                toggleActiveBtn.setText(selected.isActive() ? "Deactivate" : "Activate");
            }
        });
    }

    private void loadHospitals(String query) {
        if (!appContext.isDatabaseAvailable()) {
            showBanner("banner-error", appContext.getConnectionErrorMessage(), true);
            table.getItems().clear();
            return;
        }
        appContext.getTaskRunner().run(
                () -> (query == null || query.isBlank())
                        ? appContext.getHospitalService().getAllHospitals()
                        : appContext.getHospitalService().searchHospitals(query),
                hospitals -> {
                    table.setItems(FXCollections.observableArrayList(hospitals));
                    if (bannerBox.getChildren().stream().anyMatch(n -> n.getStyleClass().contains("banner-error"))) {
                        bannerBox.getChildren().clear();
                    }
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        );
    }

    private void toggleSelectedStatus() {
        Hospital selected = table.getSelectionModel().getSelectedItem();
        if (selected == null || !appContext.isDatabaseAvailable()) {
            return;
        }
        boolean currentlyActive = selected.isActive();
        String verb = currentlyActive ? "Deactivate" : "Activate";
        String extra = currentlyActive
                ? "Inactive hospitals cannot register new inventory or blood requests. Existing inventory is preserved."
                : "The hospital will be allowed to register inventory and submit requests.";
        if (!UiComponents.confirmAction(verb + " Hospital", verb + " " + selected.getName() + "?", extra)) {
            return;
        }

        appContext.getTaskRunner().run(
                () -> currentlyActive
                        ? appContext.getHospitalService().deactivateHospital(selected.getId())
                        : appContext.getHospitalService().activateHospital(selected.getId()),
                updated -> {
                    showBanner("banner-success",
                            updated.getName() + " is now " + (updated.isActive() ? "ACTIVE" : "INACTIVE") + ".",
                            false);
                    loadHospitals(searchField.getText());
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        );
    }

    private void openHospitalDialog(Hospital existing) {
        if (!appContext.isDatabaseAvailable()) {
            showBanner("banner-error", appContext.getConnectionErrorMessage(), true);
            return;
        }
        boolean editing = existing != null;
        Dialog<Hospital> dialog = new Dialog<>();
        dialog.setTitle(editing ? "Edit Hospital" : "Register Hospital");
        dialog.setHeaderText(editing ? "Update " + existing.getName() : "Enter hospital details");

        ButtonType saveButtonType = new ButtonType(editing ? "Save Changes" : "Register", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(saveButtonType, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(16));

        String demoTag = String.format("%04d", Math.abs(System.currentTimeMillis() % 10000));
        TextField codeField = new TextField(editing ? existing.getHospitalCode() : "");
        codeField.setPromptText("Optional (auto-generated if blank)");
        codeField.setDisable(editing);

        TextField nameField = new TextField(editing ? existing.getName() : "Demo Hospital Branch " + demoTag);
        ComboBox<HospitalType> typeBox = new ComboBox<>(FXCollections.observableArrayList(HospitalType.values()));
        typeBox.setValue(editing ? existing.getHospitalType() : HospitalType.HOSPITAL);
        typeBox.setMaxWidth(Double.MAX_VALUE);

        TextField addressField = new TextField(editing ? existing.getAddress() : "100 Academic Demo Road");
        TextField cityField = new TextField(editing ? existing.getCity() : "Mysuru");
        TextField stateField = new TextField(editing ? existing.getState() : "Karnataka");
        TextField postalField = new TextField(editing ? existing.getPostalCode() : "570001");
        TextField phoneField = new TextField(editing ? existing.getContactNumber() : "+91-000-001" + demoTag);
        TextField emailField = new TextField(
                editing ? existing.getEmail() : "demo." + demoTag + "@placeholder.bloodbridge.invalid");

        Label errorLabel = new Label();
        errorLabel.setStyle("-fx-text-fill: #B91C1C; -fx-font-size: 12px;");
        errorLabel.setWrapText(true);

        grid.addRow(0, new Label("Hospital Code"), codeField);
        grid.addRow(1, new Label("Name *"), nameField);
        grid.addRow(2, new Label("Type *"), typeBox);
        grid.addRow(3, new Label("Address *"), addressField);
        grid.addRow(4, new Label("City *"), cityField);
        grid.addRow(5, new Label("State *"), stateField);
        grid.addRow(6, new Label("Postal Code *"), postalField);
        grid.addRow(7, new Label("Contact Number *"), phoneField);
        grid.addRow(8, new Label("Email *"), emailField);
        grid.add(errorLabel, 0, 9, 2, 1);

        dialog.getDialogPane().setContent(grid);

        Button saveBtn = (Button) dialog.getDialogPane().lookupButton(saveButtonType);
        saveBtn.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            try {
                if (editing) {
                    Hospital copy = new Hospital(
                            existing.getId(), existing.getHospitalCode(),
                            nameField.getText(), typeBox.getValue(),
                            addressField.getText(), cityField.getText(),
                            stateField.getText(), postalField.getText(),
                            existing.getLatitude(), existing.getLongitude(),
                            phoneField.getText(), emailField.getText(),
                            existing.isActive(), existing.getCreatedAt(), existing.getUpdatedAt()
                    );
                    copy.validate();
                } else {
                    Hospital draft = new Hospital(
                            codeField.getText().isBlank() ? null : codeField.getText(),
                            nameField.getText(), typeBox.getValue(),
                            addressField.getText(), cityField.getText(),
                            stateField.getText(), postalField.getText(),
                            phoneField.getText(), emailField.getText()
                    );
                    draft.validate();
                }
            } catch (RuntimeException ex) {
                errorLabel.setText(ex.getMessage());
                event.consume();
            }
        });

        dialog.setResultConverter(btn -> {
            if (btn != saveButtonType) {
                return null;
            }
            if (editing) {
                existing.updateDetails(
                        nameField.getText(), typeBox.getValue(),
                        addressField.getText(), cityField.getText(),
                        stateField.getText(), postalField.getText(),
                        phoneField.getText(), emailField.getText()
                );
                return existing;
            }
            return new Hospital(
                    codeField.getText().isBlank() ? null : codeField.getText(),
                    nameField.getText(), typeBox.getValue(),
                    addressField.getText(), cityField.getText(),
                    stateField.getText(), postalField.getText(),
                    phoneField.getText(), emailField.getText()
            );
        });

        Optional<Hospital> result = dialog.showAndWait();
        result.ifPresent(hospital -> appContext.getTaskRunner().run(
                () -> editing
                        ? appContext.getHospitalService().updateHospital(hospital)
                        : appContext.getHospitalService().registerHospital(hospital),
                saved -> {
                    showBanner("banner-success",
                            (editing ? "Updated hospital: " : "Registered hospital: ") + saved.getName(),
                            false);
                    loadHospitals(searchField.getText());
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), false)
        ));
    }

    private void showBanner(String styleClass, String message, boolean withRetry) {
        Runnable retry = withRetry ? () -> appContext.getTaskRunner().run(
                () -> {
                    appContext.refreshConnection();
                    return appContext.isDatabaseAvailable();
                },
                ok -> {
                    onStatusChanged.run();
                    loadHospitals(searchField.getText());
                },
                err -> showBanner("banner-error", UiFormatters.toUserFriendlyError(err), true)
        ) : null;
        bannerBox.getChildren().setAll(UiComponents.createBanner(styleClass, message, retry));
    }
}
