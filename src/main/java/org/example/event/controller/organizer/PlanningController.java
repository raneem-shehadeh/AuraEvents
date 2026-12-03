package org.example.event.controller.organizer;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.util.StringConverter;
import org.example.event.model.*;
import org.example.event.controller.shared.ManagementDialogs;
import org.example.event.controller.shared.EventDialogs;
import org.example.event.util.EventPlanning;
import org.example.event.util.SchemaValidation;
import org.example.event.util.ApplicationData;
import org.example.event.util.Money;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Comparator;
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
    @FXML private Label feedback, vendorTotal, progress, planningContext, djEstimate;
    @FXML private Button cancelEdit, directoryShortcut;

    private OrganizerWorkspace workspace;
    private ApplicationData data;
    private Integer organizer;
    private PlanningCategory kind;
    private Object editing;
    private boolean updatingForm;
    private boolean restoringEvent;
    private boolean automaticCost;
    private FormState original;
    private record FormState(Object vendor, List<String> fields) {}

    void configure(OrganizerWorkspace workspace, ApplicationData data, Integer organizer, PlanningCategory kind, Integer eventKey) {
        this.workspace = workspace;
        this.data = data;
        this.organizer = organizer;
        this.kind = kind;

        selectedEvent.getItems().setAll(data.planning.assigned(organizer));
        selectedEvent.setConverter(new StringConverter<>() {
            @Override public String toString(Event event) { return event == null ? "" : event.name(); }
            @Override public Event fromString(String value) { throw new UnsupportedOperationException(); }
        });
        selectedEvent.getItems().stream().filter(event -> event.key().equals(eventKey)).findFirst()
                .ifPresentOrElse(selectedEvent::setValue, () -> selectedEvent.getItems().stream()
                        .filter(event -> !event.date().isBefore(LocalDate.now()) && !List.of("Cancelled", "Completed").contains(event.status()))
                        .findFirst().ifPresentOrElse(selectedEvent::setValue, () -> selectedEvent.getSelectionModel().selectFirst()));
        workspace.selectEvent(selectedEvent.getValue());
        switch (kind) {
            case SPEAKER -> speakerField.getItems().setAll(data.speakers);
            case DJ -> djField.getItems().setAll(data.djs);
            case CATERING -> menuField.getItems().setAll(data.foods);
        }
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
        eventSettings.setOnAction(action -> {
            if (!approveLeaving()) return;
            Event event = selectedEvent.getValue();
            if (event != null && PlanningDialogs.setup(selectedEvent.getScene().getWindow(), data, organizer, event).isPresent()) {
                workspace.planning(kind, event.key());
            }
        });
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
        clearForm();
        refresh();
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
            case EventSpeaker row -> List.of(data.planning.speaker(row.speakerId()).name(), row.sessionTime().toString(),
                    row.topic(), Money.format(row.agreedFee()));
            case EventDJ row -> List.of(data.planning.dj(row.djId()).fullName(), row.performanceStart().toString(),
                    row.performanceEnd().toString(), Money.format(row.agreedCost()));
            case EventFood row -> List.of(data.planning.food(row.foodId()).menuName(), row.servingTime().toString(),
                    Integer.toString(row.servingsCount()), Money.format(row.agreedUnitCost()), row.specialNotes());
            default -> throw new IllegalArgumentException("Unknown booking type.");
        };
    }

    private void refresh() {
        Event event = selectedEvent.getValue();
        List<?> rows = event == null ? List.of() : switch (kind) {
            case SPEAKER -> data.planning.speakers(event).stream().sorted(Comparator.comparing(EventSpeaker::sessionTime)).toList();
            case DJ -> data.planning.djs(event).stream().sorted(Comparator.comparing(EventDJ::performanceStart)).toList();
            case CATERING -> data.planning.foods(event).stream().sorted(Comparator.comparing(EventFood::servingTime)).toList();
        };
        scheduleTable.getItems().setAll(rows);
        vendorTotal.setText(event == null ? "—" : Money.format(data.planning.vendorTotal(event)));
        planningContext.setText(event == null ? "" : EventDialogs.DATE.format(event.date()) + "  ·  " + event.startTime()
                + "–" + event.endTime() + "  ·  " + data.planning.venueName(event));
        progress.setText(event == null ? "" : "Progress: " + data.planning.progress(event));
        updateButtons();
    }

    private void updateButtons() {
        Event event = selectedEvent.getValue();
        boolean locked = event == null || List.of("Cancelled", "Completed").contains(event.status())
                || event.date().isBefore(LocalDate.now());
        boolean noSelection = scheduleTable.getSelectionModel().getSelectedItem() == null;
        addButton.setDisable(locked);
        removeButton.setDisable(locked || noSelection);
        editSchedule.setDisable(locked || noSelection);
        eventSettings.setDisable(locked);
    }

    private void edit() {
        Object selected = scheduleTable.getSelectionModel().getSelectedItem();
        if (selected == null || !approveLeaving()) return;
        editing = selected;
        switch (selected) {
            case EventSpeaker row -> {
                speakerField.setValue(data.planning.speaker(row.speakerId()));
                sessionTimeField.setText(row.sessionTime().toString());
                topicField.setText(row.topic());
                amount().setText(row.agreedFee().toPlainString());
            }
            case EventDJ row -> {
                automaticCost = false;
                djField.setValue(data.planning.dj(row.djId()));
                performanceStartField.setText(row.performanceStart().toString());
                performanceEndField.setText(row.performanceEnd().toString());
                amount().setText(row.agreedCost().toPlainString());
            }
            case EventFood row -> {
                menuField.setValue(data.planning.food(row.foodId()));
                servingTimeField.setText(row.servingTime().toString());
                servingsCountField.setText(Integer.toString(row.servingsCount()));
                specialNotesField.setText(row.specialNotes());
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
        if (vendorField().getValue() == null) {
            feedback.setText("Select a vendor.");
            return;
        }
        try {
            Event event = selectedEvent.getValue();
            if (event == null) throw new IllegalArgumentException("Select an event.");
            BigDecimal agreed = SchemaValidation.money(amount().getText());
            LocalTime start = SchemaValidation.time(time().getText());
            switch (kind) {
                case SPEAKER -> data.planning.saveBooking(organizer, event, (EventSpeaker) editing,
                        new EventSpeaker(event.key(), speakerField.getValue().speakerId(), start,
                                SchemaValidation.required(topicField.getText(), "a speaker topic"), agreed));
                case DJ -> data.planning.saveBooking(organizer, event, (EventDJ) editing,
                        new EventDJ(event.key(), djField.getValue().djId(), start,
                                SchemaValidation.time(performanceEndField.getText()), agreed));
                case CATERING -> data.planning.saveBooking(organizer, event, (EventFood) editing,
                        new EventFood(event.key(), menuField.getValue().foodId(), start,
                                Integer.parseInt(servingsCountField.getText().strip()), agreed, specialNotesField.getText().strip()));
            }
            clearForm();
            refresh();
        } catch (NumberFormatException exception) {
            feedback.setText("Enter a valid number of servings.");
        } catch (IllegalArgumentException exception) {
            feedback.setText(exception.getMessage());
        }
    }

    private void remove() {
        Object selected = scheduleTable.getSelectionModel().getSelectedItem();
        if (selected == null || !confirm("Remove Booking", "Remove this booking from the selected event?", "Remove Booking", "Cancel")) return;
        if (!approveLeaving()) return;
        try {
            Event event = selectedEvent.getValue();
            switch (selected) {
                case EventSpeaker row -> data.planning.removeBooking(organizer, event, row);
                case EventDJ row -> data.planning.removeBooking(organizer, event, row);
                case EventFood row -> data.planning.removeBooking(organizer, event, row);
                default -> throw new IllegalArgumentException("Unknown booking type.");
            }
            clearForm();
            refresh();
        } catch (IllegalArgumentException exception) {
            feedback.setText(exception.getMessage());
        }
    }

    boolean approveLeaving() {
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
                BigDecimal total = EventPlanning.suggestedDjCost(dj.hourlyRate(), SchemaValidation.time(time().getText()),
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
