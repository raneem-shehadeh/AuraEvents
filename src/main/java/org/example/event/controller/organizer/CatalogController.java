package org.example.event.controller.organizer;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.*;
import org.example.event.model.Venue;
import org.example.event.model.Speaker;
import org.example.event.model.DJ;
import org.example.event.model.Food;
import org.example.event.util.SchemaValidation;
import org.example.event.util.ApplicationData;
import org.example.event.util.Money;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.ToIntFunction;
import java.util.function.BiFunction;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

public final class CatalogController {
    private static final List<String> VENUE_FIELDS = List.of("Name", "City", "Address", "Capacity", "Rental Cost");

    @FXML private TableView<Venue> venuesTable;
    @FXML private TableView<?> vendorsTable;
    @FXML private TextField citySearch, vendorSearch;
    @FXML private Button addVenueButton, addVendorButton, resetSearch, speakersTab, djsTab, foodmenusTab;

    void configureVenues(ApplicationData data) {
        configure(venuesTable, citySearch, addVenueButton, "Venue", () -> List.copyOf(data.venues), VENUE_FIELDS,
                venue -> List.of(venue.name(), venue.city(), venue.address(), Integer.toString(venue.capacity()),
                        venue.rentalCost().toPlainString()), 4, this::venue, data::saveVenue);
    }

    void configureVendors(OrganizerWorkspace workspace, ApplicationData data, PlanningCategory kind) {
        wireTab(workspace, speakersTab, PlanningCategory.SPEAKER, kind);
        wireTab(workspace, djsTab, PlanningCategory.DJ, kind);
        wireTab(workspace, foodmenusTab, PlanningCategory.CATERING, kind);
        switch (kind) {
            case SPEAKER -> configure(directoryTable(), vendorSearch, addVendorButton, "Speaker", () -> List.copyOf(data.speakers),
                    List.of("Name", "Specialty", "Phone", "Email", "Organization"),
                    row -> List.of(row.name(), row.specialty(), row.phone(), row.email(), row.organization()), -1,
                    (old, fields) -> new Speaker(old == null ? nextId(data.speakers, Speaker::speakerId) : old.speakerId(),
                            fields.get(0), SchemaValidation.required(fields.get(1), "a specialty"), phone(fields.get(2)),
                            email(fields.get(3)), fields.get(4)),
                    data::saveSpeaker);
            case DJ -> configure(directoryTable(), vendorSearch, addVendorButton, "DJ", () -> List.copyOf(data.djs),
                    List.of("Full Name", "Stage Name", "Phone", "Music Genre", "Default Hourly Rate"),
                    row -> List.of(row.fullName(), row.stageName(), row.phone(), row.musicGenre(), row.hourlyRate().toPlainString()), 4,
                    (old, fields) -> new DJ(old == null ? nextId(data.djs, DJ::djId) : old.djId(), fields.get(0),
                            SchemaValidation.required(fields.get(1), "a stage name"), phone(fields.get(2)),
                            SchemaValidation.required(fields.get(3), "a music genre"), SchemaValidation.money(fields.get(4))),
                    data::saveDJ);
            case CATERING -> configure(directoryTable(), vendorSearch, addVendorButton, "Food Menu", () -> List.copyOf(data.foods),
                    List.of("Menu Name", "Category", "Default Cost per Person", "Description"),
                    row -> List.of(row.menuName(), row.category(), row.costPerPerson().toPlainString(), row.description()), 2,
                    (old, fields) -> {
                        if (!Food.CATEGORIES.contains(fields.get(1))) throw new IllegalArgumentException("Choose a food category.");
                        return new Food(old == null ? nextId(data.foods, Food::foodId) : old.foodId(), fields.get(0),
                                fields.get(1), SchemaValidation.money(fields.get(2)), fields.get(3));
                    }, data::saveFood);
        }
    }

    @SuppressWarnings("unchecked")
    private <T> TableView<T> directoryTable() { return (TableView<T>) vendorsTable; }

    private static <T> int nextId(List<T> rows, ToIntFunction<T> id) {
        return rows.stream().mapToInt(id).max().orElse(0) + 1;
    }

    private void wireTab(OrganizerWorkspace workspace, Button button, PlanningCategory tab, PlanningCategory active) {
        button.getStyleClass().add("organizer-tab");
        if (tab != active) button.getStyleClass().add("finance-secondary");
        button.setAccessibleHelp(tab == active ? "Current tab" : null);
        button.setOnAction(action -> { if (tab != active) workspace.vendors(tab); });
    }

    private <T> void configure(TableView<T> table, TextField search, Button add, String title, Supplier<List<T>> source,
                               List<String> labels, Function<T, List<String>> fields, int amount,
                               BiFunction<T, List<String>, T> factory, BiConsumer<T, T> save) {
        search.setPromptText("Search " + title.toLowerCase(Locale.ROOT) + " records…");
        Runnable refresh = () -> {
            String needle = search.getText().strip().toLowerCase(Locale.ROOT);
            table.getItems().setAll(source.get().stream().filter(row -> fields.apply(row).stream()
                    .anyMatch(value -> value.toLowerCase(Locale.ROOT).contains(needle))).toList());
            table.sort();
        };
        for (int i = 0; i < labels.size(); i++) {
            int index = i;
            @SuppressWarnings("unchecked")
            TableColumn<T, String> column = (TableColumn<T, String>) table.getColumns().get(i);
            column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(index == amount
                    ? Money.format(new BigDecimal(fields.apply(cell.getValue()).get(index)))
                    : fields.apply(cell.getValue()).get(index)));
            column.setMinWidth(labels.get(i).startsWith("Default") ? 150 : 105);
            column.setCellFactory(ignored -> new TableCell<>() {
                @Override protected void updateItem(String value, boolean empty) {
                    super.updateItem(value, empty);
                    setText(empty ? null : value);
                    setTooltip(empty || value == null ? null : new Tooltip(value));
                }
            });
        }
        Consumer<T> edit = old -> {
            List<String> current = old == null ? java.util.Collections.nCopies(labels.size(), "") : fields.apply(old);
            var inputs = new ArrayList<Node>();
            for (int i = 0; i < labels.size(); i++) {
                if ("Category".equals(labels.get(i))) {
                    ComboBox<String> category = new ComboBox<>();
                    category.getItems().setAll(Food.CATEGORIES);
                    category.setValue(current.get(i).isBlank() ? null : current.get(i));
                    inputs.add(category);
                } else {
                    inputs.add(new TextField(current.get(i)));
                }
            }
            if (old instanceof Venue) ((TextField) inputs.getFirst()).setEditable(false);
            OrganizerDialogs.edit(table.getScene().getWindow(), (old == null ? "Add " : "Edit ") + title, labels, inputs, () -> {
                List<String> values = inputs.stream().map(field -> field instanceof TextField text ? text.getText().strip()
                        : java.util.Objects.toString(((ComboBox<?>) field).getValue(), "")).toList();
                if (values.getFirst().isEmpty()) throw new IllegalArgumentException("Enter a name.");
                if (source.get().stream().anyMatch(row -> row != old
                        && fields.apply(row).getFirst().equalsIgnoreCase(values.getFirst()))) {
                    throw new IllegalArgumentException("A record with that name already exists.");
                }
                T updated = factory.apply(old, values);
                save.accept(old, updated);
                return updated;
            }).ifPresent(value -> refresh.run());
        };
        @SuppressWarnings("unchecked")
        TableColumn<T, T> actions = (TableColumn<T, T>) table.getColumns().getLast();
        actions.setMinWidth(100);
        actions.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue()));
        actions.setCellFactory(column -> new TableCell<>() {
            private final MenuItem details = new MenuItem("View Details");
            private final MenuItem editItem = new MenuItem("Edit");
            private final MenuButton menu = new MenuButton("Actions", null, details, editItem);
            {
                menu.getStyleClass().add("client-actions");
                details.setOnAction(event -> {
                    if (getItem() != null) OrganizerDialogs.details(table.getScene().getWindow(), title + " Details",
                            labels, detailValues(getItem(), fields, amount));
                });
                editItem.setOnAction(event -> { if (getItem() != null) edit.accept(getItem()); });
            }
            @Override protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty || item == null ? null : menu);
            }
        });
        Label empty = new Label("No matching records found.");
        empty.getStyleClass().add("management-empty");
        table.setPlaceholder(empty);
        add.setOnAction(action -> edit.accept(null));
        search.textProperty().addListener((obs, previous, value) -> refresh.run());
        resetSearch.setOnAction(action -> search.clear());
        refresh.run();
    }

    private static <T> List<String> detailValues(T row, Function<T, List<String>> fields, int amount) {
        var values = new ArrayList<>(fields.apply(row));
        if (amount >= 0) values.set(amount, Money.format(new BigDecimal(values.get(amount))));
        return values;
    }

    private Venue venue(Venue old, List<String> values) {
        if (values.get(1).isEmpty() || values.get(2).isEmpty()) throw new IllegalArgumentException("Enter a city and address.");
        if (!values.get(3).matches("[1-9][0-9]{0,5}")) throw new IllegalArgumentException("Enter a positive capacity.");
        return new Venue(old == null ? org.example.event.util.DemoIds.next() : old.venueId(), values.getFirst(), values.get(1), values.get(2), Integer.parseInt(values.get(3)), price(values.get(4)));
    }

    private static String phone(String value) {
        if (!value.matches("\\+?[0-9 ()-]{7,20}")) throw new IllegalArgumentException("Enter a valid phone number.");
        return value;
    }

    private static String email(String value) {
        if (!value.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) throw new IllegalArgumentException("Enter a valid email address.");
        return value;
    }

    private static BigDecimal price(String text) { return SchemaValidation.money(text); }
}
