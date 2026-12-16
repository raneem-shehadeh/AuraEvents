package org.example.event.controller.organizer;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.util.StringConverter;
import org.example.event.model.*;
import org.example.event.controller.shared.ManagementDialogs;
import org.example.event.controller.shared.EventDialogs;
import org.example.event.util.SchemaValidation;
import org.example.event.dao.*;
import org.example.event.util.Navigation;
import java.util.concurrent.Callable;
import org.example.event.util.Money;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;

public final class PlanningController {
    @FXML private ComboBox<Event> selectedEvent;
    @FXML private ComboBox<Speaker> speakerField;
    @FXML private ComboBox<DJ> djField;
    @FXML private ComboBox<Food> menuField;
    @FXML private TextField topicField, sessionTimeField, agreedFeeField, performanceStartField, performanceEndField,
            agreedCostField, servingsCountField, servingTimeField, agreedUnitCostField, specialNotesField;
    @FXML private Button addButton, removeButton, editSchedule, eventSettings, speakersTab, djsTab, cateringTab;
    @FXML private TableView<Object> scheduleTable;
    @FXML private Label feedback, vendorTotal, costBreakdown, approvedBudget, progress, planningContext, djEstimate;
    @FXML private Button cancelEdit, directoryShortcut;
    @FXML private TextField organizationFeeField;
    @FXML private Label suggestedClientPrice;

    private OrganizerWorkspace workspace;
    private Navigation navigation;
    private final EventDAO events = new EventDAO();
    private final EventSpeakerDAO speakers = new EventSpeakerDAO();
    private final EventDjDAO djs = new EventDjDAO();
    private final EventFoodDAO foods = new EventFoodDAO();
    private final VenueDAO venues = new VenueDAO();
    private boolean loading;
    private boolean saving;
    private int request;
    private record Directory(List<Event> events, List<?> vendors) {}
    private record Snapshot(EventDAO.Details details, List<?> rows, List<?> vendors) {}
    private PlanningCategory kind;
    private Object editing;
    private boolean updatingForm;
    private boolean restoringEvent;
    private boolean automaticCost;
    private BigDecimal actualExpenses;
    private FormState original;
    private record FormState(Object vendor, List<String> fields) {}

    void configure(OrganizerWorkspace workspace, Navigation navigation, PlanningCategory kind) {
        this.workspace = workspace;
        this.navigation = navigation;
        this.kind = kind;

        selectedEvent.setConverter(new StringConverter<>() {
            @Override public String toString(Event event) { return event == null ? "" : event.name(); }
            @Override public Event fromString(String value) { throw new UnsupportedOperationException(); }
        });
        vendorField().valueProperty().addListener((observable, previous, value) -> {
            if (kind == PlanningCategory.DJ) refreshSuggestion();
            if (kind == PlanningCategory.CATERING && value instanceof Food food && editing == null) {
                amount().setText(food.costPerPerson().toPlainString());
            }
        });
        if (kind == PlanningCategory.DJ) {
            performanceStartField.textProperty().addListener((obs, before, after) -> refreshSuggestion());
            performanceEndField.textProperty().addListener((obs, before, after) -> refreshSuggestion());
            agreedCostField.textProperty().addListener((obs, before, after) -> {
                if (!updatingForm) automaticCost = after.isBlank();
            });
        }
        selectedEvent.valueProperty().addListener((observable, previous, value) -> {
            if (restoringEvent) return;
            if (!approveLeaving()) {
                restoringEvent = true;
                selectedEvent.setValue(previous);
                restoringEvent = false;
                return;
            }
            workspace.selectEvent(value);
            clearForm();
            refresh();
        });
        wireTab(speakersTab, PlanningCategory.SPEAKER);
        wireTab(djsTab, PlanningCategory.DJ);
        wireTab(cateringTab, PlanningCategory.CATERING);
        addButton.setOnAction(action -> save());
        removeButton.setOnAction(action -> remove());
        editSchedule.setOnAction(action -> edit());
        cancelEdit.setOnAction(action -> clearForm());
        directoryShortcut.setOnAction(action -> workspace.vendors(kind));
        eventSettings.setOnAction(action -> setup());
        for (int i = 0; i < scheduleTable.getColumns().size(); i++) {
            int column = i;
            @SuppressWarnings("unchecked")
            TableColumn<Object, String> heading = (TableColumn<Object, String>) scheduleTable.getColumns().get(i);
            heading.setCellValueFactory(cell -> new ReadOnlyStringWrapper(values(cell.getValue()).get(column)));
        }
        scheduleTable.getSelectionModel().selectedItemProperty().addListener((obs, previous, value) -> updateButtons());
        Label empty = new Label("No vendors scheduled for this tab.");
        empty.getStyleClass().add("management-empty");
        scheduleTable.setPlaceholder(empty);
        SchemaValidation.restrictMoney(amount());
        SchemaValidation.restrictMoney(organizationFeeField);
        organizationFeeField.setText("0");
        organizationFeeField.setDisable(true);
        organizationFeeField.textProperty().addListener((obs, before, after) -> updateSuggestedPrice());
        if (topicField != null) SchemaValidation.limitText(topicField, 100);
        if (specialNotesField != null) SchemaValidation.limitText(specialNotesField, 255);
        if (servingsCountField != null) SchemaValidation.restrict(servingsCountField, "[0-9]{0,10}");
        clearForm();
        updateButtons();
    }

    void load(Integer preferredId) {
        int token = ++request;
        var scene = selectedEvent.getScene();
        var actor = navigation.currentUser();
        setLoading(true);
        navigation.manage(scene, () -> new Directory(events.list(actor).stream().map(EventDAO.Row::event).toList(),
                catalog(actor)), directory -> {
                    if (request != token || scene != selectedEvent.getScene()) return;
                    setVendors(directory.vendors());
                    restoringEvent = true;
                    selectedEvent.getItems().setAll(directory.events());
                    Event selection = directory.events().stream().filter(event -> event.key().equals(preferredId))
                            .findFirst().orElseGet(() -> directory.events().stream()
                                    .filter(event -> event.isPlanning() && !event.date().isBefore(EventDAO.today()))
                                    .findFirst().orElse(directory.events().isEmpty() ? null : directory.events().getFirst()));
                    selectedEvent.setValue(selection);
                    restoringEvent = false;
                    workspace.selectEvent(selection);
                    if (preferredId != null && (selection == null || !preferredId.equals(selection.key()))) {
                        feedback.setText("That event is no longer assigned to you. Select an available event.");
                    }
                    refresh();
                }, error -> failLoad(token, error));
    }

    private List<?> catalog(User actor) throws java.sql.SQLException {
        return switch (kind) {
            case SPEAKER -> new SpeakerDAO().list(actor);
            case DJ -> new DjDAO().list(actor);
            case CATERING -> new FoodDAO().list(actor);
        };
    }

    private void setVendors(List<?> rows) {
        switch (kind) {
            case SPEAKER -> speakerField.getItems().setAll(rows.stream().map(Speaker.class::cast).toList());
            case DJ -> djField.getItems().setAll(rows.stream().map(DJ.class::cast).toList());
            case CATERING -> menuField.getItems().setAll(rows.stream().map(Food.class::cast).toList());
        }
    }

    private void setup() {
        Event event = selectedEvent.getValue();
        if (event == null || saving || loading || !approveLeaving()) return;
        var scene = selectedEvent.getScene();
        var actor = navigation.currentUser();
        int token = ++request;
        setLoading(true);
        navigation.manage(scene, () -> venues.list(actor), choices -> {
            if (request != token || scene != selectedEvent.getScene()) return;
            setLoading(false);
            PlanningDialogs.setup(scene, navigation, events, event, choices).ifPresent(updated -> refresh());
        }, error -> {
            if (request != token) return;
            setLoading(false);
            feedback.setText(error);
        });
    }

    private void wireTab(Button button, PlanningCategory tab) {
        boolean active = kind == tab;
        button.getStyleClass().add("organizer-tab");
        if (!active) button.getStyleClass().add("finance-secondary");
        button.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("active"), active);
        button.setAccessibleHelp(active ? "Current tab" : null);
        button.setOnAction(action -> {
            Event event = selectedEvent.getValue();
            if (!active) workspace.planning(tab, event == null ? null : event.key());
        });
    }

    private ComboBox<?> vendorField() {
        return switch (kind) {
            case SPEAKER -> speakerField;
            case DJ -> djField;
            case CATERING -> menuField;
        };
    }

    private TextField amount() {
        return switch (kind) {
            case SPEAKER -> agreedFeeField;
            case DJ -> agreedCostField;
            case CATERING -> agreedUnitCostField;
        };
    }

    private TextField time() {
        return switch (kind) {
            case SPEAKER -> sessionTimeField;
            case DJ -> performanceStartField;
            case CATERING -> servingTimeField;
        };
    }

    private List<String> values(Object booking) {
        return switch (booking) {
            case EventSpeaker row -> List.of(findSpeaker(row.speakerId()).name(), row.sessionTime().toString(),
                    row.topic(), Money.format(row.agreedFee()));
            case EventDJ row -> List.of(findDj(row.djId()).fullName(), row.performanceStart().toString(),
                    row.performanceEnd().toString(), Money.format(row.agreedCost()));
            case EventFood row -> List.of(findFood(row.foodId()).menuName(), row.servingTime().toString(),
                    Integer.toString(row.servingsCount()), Money.format(row.agreedUnitCost()), java.util.Objects.toString(row.specialNotes(), ""));
            default -> throw new IllegalArgumentException("Unknown booking type.");
        };
    }

    private Speaker findSpeaker(int id) {
        return speakerField.getItems().stream().filter(row -> row.speakerId() == id).findFirst().orElseThrow();
    }

    private DJ findDj(int id) {
        return djField.getItems().stream().filter(row -> row.djId() == id).findFirst().orElseThrow();
    }

    private Food findFood(int id) {
        return menuField.getItems().stream().filter(row -> row.foodId() == id).findFirst().orElseThrow();
    }

    private void refresh() {
        Event event = selectedEvent.getValue();
        int token = ++request;
        clearSchedule();
        if (event == null) {
            setLoading(false);
            return;
        }
        var scene = selectedEvent.getScene();
        var actor = navigation.currentUser();
        setLoading(true);
        navigation.manage(scene, () -> {
            List<?> rows = switch (kind) {
                case SPEAKER -> speakers.list(actor, event.key());
                case DJ -> djs.list(actor, event.key());
                case CATERING -> foods.list(actor, event.key());
            };
            return new Snapshot(events.findDetails(actor, event.key()), rows, catalog(actor));
        }, snapshot -> {
            if (request != token || scene != selectedEvent.getScene()) return;
            Event current = snapshot.details().row().event();
            restoringEvent = true;
            int index = selectedEvent.getItems().indexOf(event);
            if (index >= 0) selectedEvent.getItems().set(index, current);
            selectedEvent.setValue(current);
            restoringEvent = false;
            workspace.selectEvent(current);
            setVendors(snapshot.vendors());
            scheduleTable.getItems().setAll(snapshot.rows());
            var bookings = snapshot.details().bookings();
            var costs = snapshot.details().costs();
            organizationFeeField.setText(workspace.planningPrice().fee(current.key()).toPlainString());
            actualExpenses = snapshot.details().expenses();
            vendorTotal.setText(Money.format(actualExpenses));
            updateSuggestedPrice();
            costBreakdown.setText("Venue " + Money.format(costs.venue()) + "  ·  Speakers " + Money.format(costs.speaker())
                    + "  ·  DJs " + Money.format(costs.dj()) + "  ·  Catering " + Money.format(costs.food()));
            approvedBudget.setText("Approved Budget: " + Money.format(current.budget()));
            planningContext.setText(EventDialogs.DATE.format(current.date()) + "  ·  " + current.startTime()
                    + "–" + current.endTime() + "  ·  " + snapshot.details().row().venue());
            progress.setText(bookings.isEmpty() ? "Progress: No bookings yet" : "Progress: Bookings recorded");
            if (!current.isPlanning()) feedback.setText("Venue and vendor bookings are locked after Planning.");
            setLoading(false);
        }, error -> failLoad(token, error));
    }

    private void updateSuggestedPrice() {
        Event event = selectedEvent.getValue();
        if (event == null || actualExpenses == null) {
            suggestedClientPrice.setText("—");
            return;
        }
        PlanningPrice pricing = workspace.planningPrice();
        pricing.setFee(event.key(), organizationFeeField.getText());
        suggestedClientPrice.setText(Money.format(pricing.suggestedPrice(event.key(), actualExpenses)));
    }

    private void clearSchedule() {
        actualExpenses = null;
        organizationFeeField.setDisable(true);
        organizationFeeField.setText("0");
        suggestedClientPrice.setText("—");
        scheduleTable.getItems().clear();
        vendorTotal.setText("—");
        costBreakdown.setText("");
        approvedBudget.setText("");
        planningContext.setText("");
        progress.setText("");
    }

    private void failLoad(int token, String error) {
        if (request != token) return;
        clearSchedule();
        setLoading(false);
        addButton.setDisable(true);
        eventSettings.setDisable(true);
        feedback.setText(error);
    }

    private void setLoading(boolean value) {
        loading = value;
        updateButtons();
    }

    private void updateButtons() {
        Event event = selectedEvent.getValue();
        boolean locked = loading || saving || event == null || !event.isPlanning()
                || event.date().isBefore(EventDAO.today());
        boolean noSelection = scheduleTable.getSelectionModel().getSelectedItem() == null;
        addButton.setDisable(locked);
        removeButton.setDisable(locked || noSelection);
        editSchedule.setDisable(locked || noSelection);
        eventSettings.setDisable(locked);
        organizationFeeField.setDisable(locked || actualExpenses == null);
        selectedEvent.setDisable(saving);
        cancelEdit.setDisable(saving);
    }

    private void edit() {
        Object selected = scheduleTable.getSelectionModel().getSelectedItem();
        if (selected == null || !approveLeaving()) return;
        editing = selected;
        switch (selected) {
            case EventSpeaker row -> {
                speakerField.setValue(findSpeaker(row.speakerId()));
                sessionTimeField.setText(row.sessionTime().toString());
                topicField.setText(row.topic());
                amount().setText(row.agreedFee().toPlainString());
            }
            case EventDJ row -> {
                automaticCost = false;
                djField.setValue(findDj(row.djId()));
                performanceStartField.setText(row.performanceStart().toString());
                performanceEndField.setText(row.performanceEnd().toString());
                amount().setText(row.agreedCost().toPlainString());
            }
            case EventFood row -> {
                menuField.setValue(findFood(row.foodId()));
                servingTimeField.setText(row.servingTime().toString());
                servingsCountField.setText(Integer.toString(row.servingsCount()));
                specialNotesField.setText(java.util.Objects.toString(row.specialNotes(), ""));
                amount().setText(row.agreedUnitCost().toPlainString());
            }
            default -> throw new IllegalArgumentException("Unknown booking type.");
        }
        addButton.setText("Save Changes");
        cancelEdit.setVisible(true);
        feedback.setText("");
        original = formState();
    }

    private void save() {
        if (saving || loading) return;
        if (vendorField().getValue() == null) {
            feedback.setText("Select a vendor.");
            return;
        }
        try {
            Event event = selectedEvent.getValue();
            if (event == null) throw new IllegalArgumentException("Select an event.");
            var actor = navigation.currentUser();
            BigDecimal agreed = SchemaValidation.money(amount().getText());
            LocalTime start = SchemaValidation.time(time().getText());
            Callable<Void> operation = switch (kind) {
                case SPEAKER -> {
                    var original = (EventSpeaker) editing;
                    var draft = new EventSpeaker(event.key(), speakerField.getValue().speakerId(), start, topicField.getText(), agreed);
                    yield () -> {
                        if (original == null) speakers.create(actor, draft); else speakers.update(actor, original, draft);
                        return null;
                    };
                }
                case DJ -> {
                    var original = (EventDJ) editing;
                    var draft = new EventDJ(event.key(), djField.getValue().djId(), start,
                            SchemaValidation.time(performanceEndField.getText()), agreed);
                    yield () -> {
                        if (original == null) djs.create(actor, draft); else djs.update(actor, original, draft);
                        return null;
                    };
                }
                case CATERING -> {
                    var original = (EventFood) editing;
                    var draft = new EventFood(event.key(), menuField.getValue().foodId(), start,
                            Integer.parseInt(servingsCountField.getText().strip()), agreed, specialNotesField.getText());
                    yield () -> {
                        if (original == null) foods.create(actor, draft); else foods.update(actor, original, draft);
                        return null;
                    };
                }
            };
            saveBooking(operation);
        } catch (NumberFormatException exception) {
            feedback.setText("Enter a valid number of servings.");
        } catch (IllegalArgumentException exception) {
            feedback.setText(exception.getMessage());
        }
    }

    private void remove() {
        if (saving || loading) return;
        Object selected = scheduleTable.getSelectionModel().getSelectedItem();
        if (selected == null || !confirm("Remove Booking", "Remove this booking from the selected event?", "Remove Booking", "Cancel")) return;
        if (!approveLeaving()) return;
        var actor = navigation.currentUser();
        saveBooking(() -> {
            switch (selected) {
                case EventSpeaker row -> speakers.remove(actor, row);
                case EventDJ row -> djs.remove(actor, row);
                case EventFood row -> foods.remove(actor, row);
                default -> throw new IllegalArgumentException("Unknown booking type.");
            }
            return null;
        });
    }

    private void saveBooking(Callable<Void> operation) {
        saving = true;
        setFormDisabled(true);
        updateButtons();
        navigation.manage(selectedEvent.getScene(), operation, ignored -> {
            saving = false;
            setFormDisabled(false);
            clearForm();
            refresh();
        }, error -> {
            saving = false;
            setFormDisabled(false);
            updateButtons();
            feedback.setText(error);
        });
    }

    private void setFormDisabled(boolean disabled) {
        vendorField().setDisable(disabled);
        for (TextField field : Arrays.asList(amount(), time(), topicField, performanceEndField, servingsCountField, specialNotesField)) {
            if (field != null) field.setDisable(disabled);
        }
    }

    boolean approveLeaving() {
        if (saving) return false;
        if (original.equals(formState())) return true;
        if (!confirm("Unsaved Booking Changes", "Discard unsaved changes to this booking?", "Discard Changes", "Continue Editing")) return false;
        clearForm();
        return true;
    }

    private boolean confirm(String title, String message, String confirmText, String cancelText) {
        ButtonType ok = new ButtonType(confirmText, ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType(cancelText, ButtonBar.ButtonData.CANCEL_CLOSE);
        Dialog<ButtonType> dialog = ManagementDialogs.open(selectedEvent.getScene().getWindow(), title, ok, cancel);
        Label text = new Label(message);
        text.setWrapText(true);
        text.getStyleClass().add("client-delete-message");
        dialog.getDialogPane().setContent(text);
        ((Button) dialog.getDialogPane().lookupButton(ok)).setDefaultButton(false);
        ((Button) dialog.getDialogPane().lookupButton(cancel)).setDefaultButton(true);
        return dialog.showAndWait().filter(ok::equals).isPresent();
    }

    private FormState formState() {
        var fields = Arrays.asList(amount(), time(), topicField, performanceEndField, servingsCountField, specialNotesField);
        return new FormState(vendorField().getValue(), fields.stream().filter(java.util.Objects::nonNull)
                .map(field -> field.getText().strip()).toList());
    }

    private void refreshSuggestion() {
        if (updatingForm) return;
        DJ dj = djField.getValue();
        String text = dj == null ? "Select a DJ to see the default hourly rate."
                : "Default rate " + Money.format(dj.hourlyRate()) + "/hour";
        String suggested = "";
        if (dj != null) {
            try {
                BigDecimal total = Money.suggestedDjCost(dj.hourlyRate(), SchemaValidation.time(time().getText()),
                        SchemaValidation.time(performanceEndField.getText()));
                text += "  ·  Suggested total " + Money.format(total);
                suggested = total.toPlainString();
            } catch (IllegalArgumentException ignored) {
                // The save action shows invalid times inline.
            }
        }
        djEstimate.setText(text);
        if (automaticCost) {
            updatingForm = true;
            amount().setText(suggested);
            updatingForm = false;
        }
    }

    private void clearForm() {
        updatingForm = true;
        editing = null;
        vendorField().setValue(null);
        for (TextField field : Arrays.asList(amount(), time(), topicField, performanceEndField, servingsCountField, specialNotesField)) {
            if (field != null) field.clear();
        }
        updatingForm = false;
        automaticCost = true;
        if (kind == PlanningCategory.DJ) refreshSuggestion();
        feedback.setText("");
        addButton.setText("Add Booking");
        cancelEdit.setVisible(false);
        original = formState();
    }
}
