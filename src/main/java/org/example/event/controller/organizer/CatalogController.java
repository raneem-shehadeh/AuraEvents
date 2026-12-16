package org.example.event.controller.organizer;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.*;
import org.example.event.model.Venue;
import org.example.event.dao.VenueDAO;
import org.example.event.dao.SpeakerDAO;
import org.example.event.dao.DjDAO;
import org.example.event.dao.FoodDAO;
import org.example.event.model.User;
import org.example.event.util.Navigation;
import org.example.event.model.Speaker;
import org.example.event.model.DJ;
import org.example.event.model.Food;
import org.example.event.util.SchemaValidation;
import org.example.event.util.Money;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

public final class CatalogController {
    private static final List<String> VENUE_FIELDS = List.of("Name", "City", "Address", "Capacity", "Rental Cost");

    @FXML private TableView<Venue> venuesTable;
    @FXML private TableView<?> vendorsTable;
    @FXML private TextField citySearch, vendorSearch;
    @FXML private Button addVenueButton, addVendorButton, resetSearch, speakersTab, djsTab, foodmenusTab;

    private Runnable reload;
    private int loadRequest;

    void configureVenues(Navigation navigation) {
        var dao = new VenueDAO();
        configure(venuesTable, citySearch, addVenueButton, "Venue", navigation, VENUE_FIELDS,
                venue -> List.of(venue.name(), venue.city(), venue.address(), Integer.toString(venue.capacity()),
                        venue.rentalCost().toPlainString()), 4, this::venue, dao::list,
                (actor, old, draft) -> old == null ? dao.create(actor, draft) : dao.update(actor, draft));
    }

    void reload() {
        reload.run();
    }

    void configureVendors(OrganizerWorkspace workspace, Navigation navigation, PlanningCategory kind) {
        wireTab(workspace, speakersTab, PlanningCategory.SPEAKER, kind);
        wireTab(workspace, djsTab, PlanningCategory.DJ, kind);
        wireTab(workspace, foodmenusTab, PlanningCategory.CATERING, kind);
        switch (kind) {
            case SPEAKER -> {
                var dao = new SpeakerDAO();
                configure(this.<Speaker>directoryTable(), vendorSearch, addVendorButton, "Speaker", navigation,
                        List.of("Name", "Specialty", "Phone", "Email", "Organization"),
                        row -> List.of(row.name(), row.specialty(), row.phone(), row.email(),
                                java.util.Objects.toString(row.organization(), "")), -1,
                        (old, fields) -> new Speaker(old == null ? 0 : old.speakerId(), fields.get(0), fields.get(1),
                                fields.get(2), fields.get(3), fields.get(4)),
                        dao::list, (actor, old, draft) -> old == null ? dao.create(actor, draft) : dao.update(actor, old, draft));
            }
            case DJ -> {
                var dao = new DjDAO();
                configure(this.<DJ>directoryTable(), vendorSearch, addVendorButton, "DJ", navigation,
                        List.of("Full Name", "Stage Name", "Phone", "Music Genre", "Default Hourly Rate"),
                        row -> List.of(row.fullName(), row.stageName(), row.phone(), row.musicGenre(),
                                row.hourlyRate().toPlainString()), 4,
                        (old, fields) -> new DJ(old == null ? 0 : old.djId(), fields.get(0), fields.get(1), fields.get(2),
                                fields.get(3), SchemaValidation.money(fields.get(4))),
                        dao::list, (actor, old, draft) -> old == null ? dao.create(actor, draft) : dao.update(actor, old, draft));
            }
            case CATERING -> {
                var dao = new FoodDAO();
                configure(this.<Food>directoryTable(), vendorSearch, addVendorButton, "Food Menu", navigation,
                        List.of("Menu Name", "Category", "Default Cost per Person", "Description"),
                        row -> List.of(row.menuName(), row.category(), row.costPerPerson().toPlainString(),
                                java.util.Objects.toString(row.description(), "")), 2,
                        (old, fields) -> new Food(old == null ? 0 : old.foodId(), fields.get(0), fields.get(1),
                                SchemaValidation.money(fields.get(2)), fields.get(3)),
                        dao::list, (actor, old, draft) -> old == null ? dao.create(actor, draft) : dao.update(actor, old, draft));
            }
        }
    }

    @SuppressWarnings("unchecked")
    private <T> TableView<T> directoryTable() { return (TableView<T>) vendorsTable; }

    @FunctionalInterface
    private interface LoadRows<T> {
        List<T> load(User actor) throws SQLException;
    }

    @FunctionalInterface
    private interface SaveRow<T> {
        T save(User actor, T old, T draft) throws SQLException;
    }

    private void wireTab(OrganizerWorkspace workspace, Button button, PlanningCategory tab, PlanningCategory active) {
        button.getStyleClass().add("organizer-tab");
        if (tab != active) button.getStyleClass().add("finance-secondary");
        button.setAccessibleHelp(tab == active ? "Current tab" : null);
        button.setOnAction(action -> { if (tab != active) workspace.vendors(tab); });
    }

    private <T> void configure(TableView<T> table, TextField search, Button add, String title, Navigation navigation,
                               List<String> labels, Function<T, List<String>> fields, int amount,
                               BiFunction<T, List<String>, T> factory, LoadRows<T> load, SaveRow<T> save) {
        var records = new ArrayList<T>();
        search.setPromptText("Search " + title.toLowerCase(Locale.ROOT) + " records…");
        Runnable refresh = () -> {
            String needle = search.getText().strip().toLowerCase(Locale.ROOT);
            table.getItems().setAll(records.stream().filter(row -> fields.apply(row).stream()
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
                    TextField field = new TextField(current.get(i));
                    String label = labels.get(i);
                    if (i == amount) SchemaValidation.restrictMoney(field);
                    else if (label.equals("Phone")) SchemaValidation.restrictPhone(field);
                    else if (label.equals("Capacity")) SchemaValidation.restrict(field, "[0-9]{0,6}");
                    else SchemaValidation.limitText(field, label.equals("Address") || label.equals("Description") ? 255 : 100);
                    inputs.add(field);
                }
            }
            if (old instanceof Venue) ((TextField) inputs.getFirst()).setEditable(false);
            String editorTitle = (old == null ? "Add " : "Edit ") + title;
            Supplier<List<String>> values = () -> inputs.stream()
                    .map(field -> field instanceof TextField text ? text.getText().strip()
                            : java.util.Objects.toString(((ComboBox<?>) field).getValue(), "")).toList();
            OrganizerDialogs.editAsync(table.getScene(), editorTitle, labels, inputs, navigation, () -> {
                var draft = factory.apply(old, values.get());
                var actor = navigation.currentUser();
                return () -> save.save(actor, old, draft);
            }).ifPresent(saved -> reload());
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
        reload = () -> {
            int request = ++loadRequest;
            var actor = navigation.currentUser();
            empty.setText("Loading records…");
            navigation.manage(table.getScene(), () -> load.load(actor), rows -> {
                if (request != loadRequest) return;
                records.clear();
                records.addAll(rows);
                empty.setText("No matching records found.");
                refresh.run();
            }, error -> {
                if (request != loadRequest) return;
                records.clear();
                empty.setText(error);
                refresh.run();
            });
        };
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
        return new Venue(old == null ? 0 : old.venueId(), values.getFirst(), values.get(1), values.get(2), Integer.parseInt(values.get(3)), price(values.get(4)));
    }

    private static BigDecimal price(String text) { return SchemaValidation.money(text); }
}
