package org.tauasa.faux.app;

import java.io.File;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.Tooltip;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.scene.shape.SVGPath;
import javafx.util.Duration;
import javafx.stage.Window;
import javafx.util.StringConverter;

import org.springframework.stereotype.Component;
import org.tauasa.faux.model.Company;
import org.tauasa.faux.model.Person;

/**
 * The window. Its controls are built in {@link #show(Stage)}, on the FX
 * thread, not when Spring creates the bean, so the context starts without
 * building any of them.
 *
 * <p>Each control has an id ({@code #count}, {@code #region}, {@code #seed},
 * {@code #randomSeed},
 * {@code #realCompanies}, {@code #generate}, {@code #clear}, {@code #status},
 * {@code #tabs}, {@code #menuBar}) so tests can find it. Menu items have ids
 * too, found through the menu bar.
 */
@Component
public class MainView {

    static final String MIXED = "Mixed";

    private final FauxService service;
    private final FauxFxProperties properties;
    private final About about;
    private final SeedHistoryFile historyFile;
    private final AppearanceFile appearanceFile;
    private final SystemTheme systemTheme;
    private Appearance appearance = Appearance.SYSTEM;
    private final ToggleGroup appearanceGroup = new ToggleGroup();

    private final Map<Kind, Sheet<?>> sheets = new EnumMap<>(Kind.class);
    /** The People tab's sheet, typed, for the company dialog's Generate. */
    private Sheet<Person> peopleSheet;
    private TabPane tabs;
    private ComboBox<Integer> count;
    private ComboBox<String> region;
    private Label countLabel;
    private Label regionLabel;
    private Label nameLabel;
    /** The Companies tab's name filter: only companies whose name starts with it. */
    private TextField nameFilter;
    private MenuItem generateItem;
    private ComboBox<String> seed;
    private Button randomSeed;
    private CheckBox realCompanies;
    private Button generate;
    private Button clear;
    private Label status;
    private Button copySeed;
    /** How long the check mark shows once the seed is copied. */
    private final PauseTransition seedCopied = new PauseTransition(Duration.millis(1500));
    /** The selected tab's row count, in the middle of the tab row. */
    private Label rowCount;

    /** The tabs, left to right: People first, Names last. */
    static final List<Kind> TAB_ORDER = List.of(Kind.PEOPLE, Kind.COMPANIES, Kind.VENUES, Kind.NAMES);
    private Stage stage;
    private Consumer<String> openLink;
    private MenuItem copy;
    private MenuItem save;
    private Path lastDirectory;
    /** The type File > Save starts on: zipped CSV, then whatever was saved last. */
    private ExportFormat.SaveType lastType = ExportFormat.SaveType.all().get(0);
    private MenuItem selectAll;
    private final ToggleGroup viewGroup = new ToggleGroup();

    public MainView(FauxService service, FauxFxProperties properties, About about, SystemTheme systemTheme) {
        this.service = service;
        this.properties = properties;
        this.about = about;
        this.systemTheme = systemTheme;
        this.historyFile = properties.historyPath().map(SeedHistoryFile::new).orElse(null);
        this.appearanceFile = properties.appearancePath().map(AppearanceFile::new).orElse(null);
    }

    /**
     * Builds the window and shows it. Call on the FX thread.
     *
     * @param stage    the window
     * @param openLink opens a URL in the browser, for Help > About
     */
    public void show(Stage stage, Consumer<String> openLink) {
        this.stage = stage;
        this.openLink = openLink;
        sheets.put(Kind.NAMES, new Sheet<>(Kind.NAMES, Columns.names(), service::names));
        sheets.put(Kind.COMPANIES, new Sheet<>(Kind.COMPANIES, Columns.companies(), service::companies));
        sheets.put(Kind.VENUES, new Sheet<>(Kind.VENUES, Columns.venues(), service::venues));
        peopleSheet = new Sheet<>(Kind.PEOPLE, Columns.people(LocalDate.now()), service::people);
        sheets.put(Kind.PEOPLE, peopleSheet);
        if (historyFile != null) {
            historyFile.load().forEach((kind, runs) -> sheets.get(kind).history.restore(runs));
        }
        if (appearanceFile != null) {
            appearance = appearanceFile.load();
        }

        tabs = new TabPane();
        tabs.setId("tabs");
        for (Kind kind : TAB_ORDER) {
            Sheet<?> sheet = sheets.get(kind);
            Tab tab = new Tab(sheet.kind.title(), sheet.table.node());
            tab.setClosable(false);
            tab.setUserData(sheet.kind);
            tabs.getTabs().add(tab);
        }
        tabs.getSelectionModel().selectedItemProperty().addListener((obs, was, now) -> {
            refreshControls();
            showSeedOf(selected());
            loadCompaniesOnce();
        });
        for (Sheet<?> sheet : sheets.values()) {
            sheet.table.view().getSelectionModel().getSelectedIndices()
                    .addListener((javafx.collections.ListChangeListener<Integer>) c -> refreshEditMenu());
        }

        HBox toolbar = toolbar();
        BorderPane root = new BorderPane();
        root.setTop(new VBox(menuBar(), toolbar));
        // The row count sits on the tab row, centered. It lets clicks through,
        // so it never covers a tab.
        rowCount = new Label();
        rowCount.setId("rowCount");
        rowCount.setMouseTransparent(true);
        StackPane tabsAndCount = new StackPane(tabs, rowCount);
        StackPane.setAlignment(rowCount, Pos.TOP_CENTER);
        StackPane.setMargin(rowCount, new Insets(6, 0, 0, 0));
        root.setCenter(tabsAndCount);
        root.setBottom(statusBar());

        refreshControls();
        showSeedOf(selected());
        Scene scene = new Scene(root, 1100, 700);
        // Edit > Copy and Select All follow whether a text box has focus.
        scene.focusOwnerProperty().addListener((obs, was, now) -> refreshEditMenu());
        stage.setScene(scene);
        showDark(appearance.isDark(systemTheme.lastKnownIsDark()));
        // In System, pick up a change made in the OS while the app was in the background.
        stage.focusedProperty().addListener((obs, was, focused) -> {
            if (focused && appearance == Appearance.SYSTEM) {
                followSystem();
            }
        });
        // Style and lay out before showing, so the window opens whole rather
        // than painting blank and then filling in.
        root.applyCss();
        root.layout();
        stage.setTitle(About.NAME);
        stage.centerOnScreen();
        stage.show();
    }

    private HBox toolbar() {
        // A menu of counts, the same ones as the company dialog's, with the default among them.
        count = countMenu(CountChoices.with(properties.maxCount(), properties.defaultCount()),
                properties.defaultCount());
        count.setId("count");

        region = new ComboBox<>();
        region.setId("region");
        region.getItems().add(MIXED);
        Arrays.stream(org.tauasa.faux.model.Region.values()).map(Enum::name).sorted()
                .forEach(region.getItems()::add);
        region.getSelectionModel().select(MIXED);

        // The seed box always shows the last seed this tab used. Clicking it
        // lists the tab's earlier runs; choosing one restores its settings.
        seed = new ComboBox<>();
        seed.setId("seed");
        seed.setEditable(true);
        seed.setPromptText("random");
        seed.getEditor().setPrefColumnCount(14);
        seed.setVisibleRowCount(10);
        seed.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    return;
                }
                Sheet<?> sheet = selected();
                setText(sheet.history.find(item).map(run -> item + "   " + run.describe(sheet.kind)).orElse(item));
            }
        });
        seed.getEditor().setOnMouseClicked(e -> {
            if (!seed.getItems().isEmpty() && !seed.isShowing()) {
                seed.show();
            }
        });
        // A pick from the list happens while it's open; typing doesn't restore settings.
        seed.valueProperty().addListener((obs, was, now) -> {
            if (seed.isShowing()) {
                selected().history.find(now).ifPresent(this::applyRun);
            }
        });
        seed.getEditor().addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ENTER && !seed.isShowing()) {
                generate();
                e.consume();
            }
        });

        randomSeed = new Button("Random");
        randomSeed.setId("randomSeed");
        randomSeed.setTooltip(new Tooltip("Clear the seed, so the next Generate picks a new one"));
        randomSeed.setOnAction(e -> {
            seed.setValue(null);
            seed.getEditor().clear();
        });

        // Companies only: Enter here reaches the default button, Filter.
        nameFilter = new TextField();
        nameFilter.setId("nameFilter");
        nameFilter.setPromptText("starts with");
        nameFilter.setPrefColumnCount(14);
        nameFilter.setTextFormatter(new TextFormatter<String>(
                change -> change.getControlNewText().length() <= GenerateRequest.MAX_NAME ? change : null));

        realCompanies = new CheckBox("Real companies");
        realCompanies.setId("realCompanies");

        // The default button takes Enter everywhere but the seed box, which
        // keeps Enter for itself and so calls generate() directly.
        generate = new Button("Generate");
        generate.setId("generate");
        generate.setDefaultButton(true);
        generate.setOnAction(e -> generate());

        clear = new Button("Clear");
        clear.setId("clear");
        clear.setOnAction(e -> {
            selected().clear();
            refreshControls();
        });

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox bar = new HBox(8,
                countLabel = new Label("Count"), count,
                regionLabel = new Label("Region"), region,
                new Label("Seed"), seed, randomSeed,
                // The Companies tab's name box sits beside the button it goes with, Filter.
                realCompanies, spacer, nameLabel = new Label("Name"), nameFilter, generate, clear);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(8));
        return bar;
    }

    /** A menu of counts, shown as "1,000", with {@code selected} chosen. */
    private static ComboBox<Integer> countMenu(List<Integer> counts, int selected) {
        ComboBox<Integer> menu = new ComboBox<>(javafx.collections.FXCollections.observableArrayList(counts));
        menu.setConverter(new StringConverter<>() {
            @Override
            public String toString(Integer n) {
                return n == null ? "" : CountChoices.label(n);
            }

            @Override
            public Integer fromString(String text) {
                return Integer.valueOf(text.replace(",", "").strip());
            }
        });
        menu.setValue(selected);
        return menu;
    }

    /** Chooses a count on the Count menu, adding it in order when the menu doesn't have it. */
    private void setCount(int n) {
        if (!count.getItems().contains(n)) {
            count.getItems().add(n);
            javafx.collections.FXCollections.sort(count.getItems());
        }
        count.setValue(n);
    }

    private MenuBar menuBar() {
        generateItem = item("menuGenerate", "Generate", KeyCode.G, e -> generate());
        generateItem.disableProperty().bind(generate.disableProperty());
        save = item("menuSave", "Save\u2026", KeyCode.S, e -> chooseAndSave());
        MenuItem exit = item("menuExit", "Exit", null, e -> {
            stage.close();
            Platform.exit();
        });
        Menu file = new Menu("File", null, generateItem, save, new SeparatorMenuItem(), exit);

        copy = item("menuCopy", "Copy", KeyCode.C, e -> copy());
        selectAll = item("menuSelectAll", "Select All", KeyCode.A, e -> selectAll());
        MenuItem clearItem = item("menuClear", "Clear Tab", null, e -> clear.fire());
        clearItem.disableProperty().bind(clear.disableProperty());
        Menu edit = new Menu("Edit", null, copy, selectAll, new SeparatorMenuItem(), clearItem);
        edit.setOnShowing(e -> refreshEditMenu());

        Menu view = new Menu("View");
        KeyCode[] digits = {KeyCode.DIGIT1, KeyCode.DIGIT2, KeyCode.DIGIT3, KeyCode.DIGIT4};
        for (int i = 0; i < tabs.getTabs().size(); i++) {
            Tab tab = tabs.getTabs().get(i);
            RadioMenuItem show = new RadioMenuItem(tab.getText());
            show.setId("menuView" + tab.getText());
            show.setToggleGroup(viewGroup);
            show.setUserData(tab);
            if (i < digits.length) {
                show.setAccelerator(new KeyCodeCombination(digits[i], KeyCombination.SHORTCUT_DOWN));
            }
            show.setOnAction(e -> tabs.getSelectionModel().select(tab));
            view.getItems().add(show);
        }

        // Appearance is the last item in View, after the tabs.
        Menu appearanceMenu = new Menu("Appearance");
        appearanceMenu.setId("menuAppearance");
        for (Appearance choice : Appearance.values()) {
            RadioMenuItem option = new RadioMenuItem(choice.label());
            option.setId("menuAppearance" + choice.label());
            option.setToggleGroup(appearanceGroup);
            option.setUserData(choice);
            option.setSelected(choice == appearance);
            option.setOnAction(e -> setAppearance(choice));
            appearanceMenu.getItems().add(option);
        }
        view.getItems().addAll(new SeparatorMenuItem(), appearanceMenu);
        MenuItem aboutItem = item("menuAbout", "About " + About.NAME, null, e -> showAbout());
        Menu help = new Menu("Help", null, aboutItem);

        MenuBar bar = new MenuBar(file, edit, view, help);
        bar.setId("menuBar");
        // In the window on every platform. The macOS screen menu bar put the
        // menus under a "java" app name at the top of the display, where they
        // were easy to miss.
        bar.setUseSystemMenuBar(false);
        return bar;
    }

    private static MenuItem item(String id, String text, KeyCode shortcut,
            javafx.event.EventHandler<javafx.event.ActionEvent> action) {
        MenuItem item = new MenuItem(text);
        item.setId(id);
        if (shortcut != null) {
            item.setAccelerator(new KeyCodeCombination(shortcut, KeyCombination.SHORTCUT_DOWN));
        }
        item.setOnAction(action);
        return item;
    }

    /** Copy and Select All act on a text box when one has focus, so its own copy still works. */
    private void copy() {
        if (focusedText() instanceof TextInputControl text) {
            text.copy();
            return;
        }
        String tsv = selected().table.selectedAsTsv();
        if (!tsv.isEmpty()) {
            ClipboardContent content = new ClipboardContent();
            content.putString(tsv);
            Clipboard.getSystemClipboard().setContent(content);
        }
    }

    private void selectAll() {
        if (focusedText() instanceof TextInputControl text) {
            text.selectAll();
            return;
        }
        selected().table.selectAll();
        refreshEditMenu();
    }

    /**
     * The text box with focus, if any. An editable combo box is reported as
     * focused itself, not its editor, so look inside it.
     */
    private Node focusedText() {
        Node focus = stage.getScene() == null ? null : stage.getScene().getFocusOwner();
        if (focus instanceof ComboBox<?> box && box.isEditable()) {
            return box.getEditor();
        }
        return focus instanceof TextInputControl ? focus : null;
    }

    private void refreshEditMenu() {
        boolean text = focusedText() != null;
        copy.setDisable(!text && !selected().table.hasSelection());
        selectAll.setDisable(!text && selected().table.size() == 0);
    }

    /** File > Save: asks where, then writes the selected tab. */
    private void chooseAndSave() {
        Sheet<?> sheet = selected();
        if (sheet.running || sheet.table.size() == 0) {
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save " + sheet.kind.title());
        List<ExportFormat.SaveType> types = ExportFormat.SaveType.all();
        for (ExportFormat.SaveType type : types) {
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(type.description(), type.patterns()));
        }
        // Zipped CSV first and chosen, so a saved file comes with its data credit; after a
        // save, the type saved. The dialog can't rename as the type changes, so this is its one chance.
        chooser.setSelectedExtensionFilter(chooser.getExtensionFilters().get(types.indexOf(lastType)));
        chooser.setInitialFileName(suggestedName());
        if (lastDirectory != null && Files.isDirectory(lastDirectory)) {
            chooser.setInitialDirectory(lastDirectory.toFile());
        }
        File chosen = chooser.showSaveDialog(stage);
        if (chosen == null) {
            return;
        }
        int filter = chooser.getExtensionFilters().indexOf(chooser.getSelectedExtensionFilter());
        save(chosen.toPath(), filter < 0 ? types.get(0) : types.get(filter));
    }

    /** The save dialog's suggested name for the selected tab, now, in the type it starts on. */
    String suggestedName() {
        return ExportFormat.suggestedName(selected().kind.title().toLowerCase(), LocalDateTime.now(), lastType);
    }

    /** {@link #save(Path, ExportFormat.SaveType)}, unzipped unless the name ends {@code .zip}. */
    Path save(Path chosen, ExportFormat fallback) {
        return save(chosen, new ExportFormat.SaveType(fallback, false));
    }

    /**
     * Writes the selected tab's rows, in the order shown, as UTF-8, and says
     * so in the status bar. The file's name picks the format and whether it's
     * zipped, as {@link ExportFormat#resolve(Path, ExportFormat.SaveType)}
     * says; a zip holds the rows and {@link Exporter#NOTICE_NAME}.
     *
     * @return the file written, or {@code null} if writing failed
     */
    Path save(Path chosen, ExportFormat.SaveType fallback) {
        Sheet<?> sheet = selected();
        ExportFormat.Target target = ExportFormat.resolve(chosen, fallback);
        try {
            if (target.zip()) {
                Exporter.zip(target.file(), target.entryName(), out -> sheet.table.export(target.format(), out));
            } else {
                try (Writer out = Files.newBufferedWriter(target.file(), StandardCharsets.UTF_8)) {
                    sheet.table.export(target.format(), out);
                }
            }
        } catch (IOException e) {
            status.setText("Couldn't save " + target.file().getFileName() + ": " + e.getMessage());
            return null;
        }
        lastDirectory = target.file().toAbsolutePath().getParent();
        lastType = new ExportFormat.SaveType(target.format(), target.zip());
        status.setText("Saved " + sheet.kind.count(sheet.table.size()) + " to " + target.file().getFileName()
                + " as " + target.label());
        return target.file();
    }

    /** View > Appearance: switches now and remembers the choice for the next session. */
    void setAppearance(Appearance choice) {
        appearance = choice;
        appearanceGroup.getToggles().forEach(t -> t.setSelected(t.getUserData() == choice));
        if (appearanceFile != null) {
            appearanceFile.save(choice);
        }
        showDark(choice.isDark(systemTheme.lastKnownIsDark()));
        if (choice == Appearance.SYSTEM) {
            followSystem();
        }
    }

    /** The current choice. */
    Appearance appearance() {
        return appearance;
    }

    /** Asks the system for light or dark off the FX thread, then shows it if still in System. */
    private void followSystem() {
        Thread ask = new Thread(() -> {
            boolean dark = systemTheme.isDark();
            Platform.runLater(() -> {
                if (appearance == Appearance.SYSTEM) {
                    showDark(dark);
                }
            });
        }, "faux-system-theme");
        ask.setDaemon(true);
        ask.start();
    }

    /** Dialogs and popups copy the window's stylesheets, so they follow it. */
    private void showDark(boolean dark) {
        List<String> styles = stage.getScene().getStylesheets();
        if (dark && !styles.contains(Appearance.DARK_STYLESHEET)) {
            styles.add(Appearance.DARK_STYLESHEET);
        } else if (!dark) {
            styles.remove(Appearance.DARK_STYLESHEET);
        }
    }

    /** Whether the window shows dark now. */
    boolean showsDark() {
        return stage.getScene().getStylesheets().contains(Appearance.DARK_STYLESHEET);
    }

    private void showAbout() {
        AboutDialog.create(stage, about, openLink).showAndWait();
    }

    private HBox statusBar() {
        status = new Label();
        status.setId("status");
        copySeed = new Button();
        copySeed.setId("copySeed");
        copySeed.getStyleClass().add("copy-seed");
        copySeed.setFocusTraversable(true);
        copySeed.setOnAction(e -> copySeedToClipboard());
        showCopyIcon();
        HBox bar = new HBox(6, status, copySeed);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(4, 8, 4, 8));
        return bar;
    }

    /** The copy icon faux-person-web shows beside its seed: two overlapping sheets. */
    private static final String COPY_ICON =
            "M11 9h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-8a2 2 0 0 1-2-2v-8a2 2 0 0 1 2-2z"
            + "M5 15H4a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1h10a1 1 0 0 1 1 1v1";
    /** The check mark it shows for a moment once the seed is copied. */
    private static final String DONE_ICON = "M4 12.5 9.5 18 20 6.5";

    private void showCopyIcon() {
        copySeed.setGraphic(icon(COPY_ICON));
        copySeed.setTooltip(new Tooltip("Copy seed"));
        copySeed.setAccessibleText("Copy seed");
    }

    /** A 16-pixel line icon in the text color, so it follows the appearance. */
    private static Node icon(String path) {
        SVGPath svg = new SVGPath();
        svg.setContent(path);
        svg.setStyle("-fx-fill: transparent; -fx-stroke: -fx-text-base-color; -fx-stroke-width: 2;"
                + " -fx-stroke-line-cap: round; -fx-stroke-line-join: round;");
        // The paths are drawn on a 24-pixel grid.
        svg.setScaleX(16.0 / 24);
        svg.setScaleY(16.0 / 24);
        return new javafx.scene.Group(svg);
    }

    /** Copies the selected tab's seed, and shows a check mark for 1.5 seconds. */
    private void copySeedToClipboard() {
        Long shown = selected().shownSeed();
        if (shown == null) {
            return;
        }
        ClipboardContent content = new ClipboardContent();
        content.putString(Long.toString(shown));
        Clipboard.getSystemClipboard().setContent(content);
        copySeed.setGraphic(icon(DONE_ICON));
        copySeed.setTooltip(new Tooltip("Copied"));
        copySeed.setAccessibleText("Seed copied");
        seedCopied.stop();
        seedCopied.setOnFinished(e -> showCopyIcon());
        seedCopied.playFromStart();
    }

    private void generate() {
        Sheet<?> sheet = selected();
        if (sheet.running) {
            return;
        }
        GenerateRequest request;
        try {
            request = new GenerateRequest(
                    readCount(),
                    MIXED.equals(region.getValue()) ? null : org.tauasa.faux.model.Region.valueOf(region.getValue()),
                    GenerateRequest.parseSeed(seed.getEditor().getText()),
                    realCompanies.isSelected(),
                    sheet.kind.listsAll() ? nameFilter.getText() : null);
        } catch (IllegalArgumentException e) {
            status.setText(e.getMessage());
            return;
        }
        sheet.generate(request);
    }

    /** The Count menu's choice, checked against {@code max-count}. */
    private int readCount() {
        Integer n = count.getValue();
        if (n == null || n < 1 || n > properties.maxCount()) {
            throw new IllegalArgumentException("Count must be from 1 to " + properties.maxCount());
        }
        return n;
    }

    /** The seed box shows the tab's last seed, and lists its runs, most recent first. */
    private void showSeedOf(Sheet<?> sheet) {
        seed.getItems().setAll(sheet.history.runs().stream().map(r -> Long.toString(r.seed())).toList());
        String last = sheet.history.last().map(r -> Long.toString(r.seed())).orElse(null);
        seed.setValue(last);
        seed.getEditor().setText(last == null ? "" : last);
    }

    /** Writes every tab's history, so the next session has it. */
    private void saveHistory() {
        if (historyFile == null) {
            return;
        }
        Map<Kind, SeedHistory> histories = new EnumMap<>(Kind.class);
        sheets.forEach((kind, sheet) -> histories.put(kind, sheet.history));
        historyFile.save(histories);
    }

    /** Puts a past run's settings back, so Generate makes the same rows again. */
    private void applyRun(SeedHistory.Run run) {
        String text = Long.toString(run.seed());
        seed.getEditor().setText(text);
        // Companies and venues have no count or region: leave the other tabs' as they are.
        if (!selected().kind.listsAll()) {
            setCount(run.count());
            region.getSelectionModel().select(run.region() == null ? MIXED : run.region().name());
        }
        realCompanies.setSelected(run.realCompanies());
        // The history keeps no name filter, so a Companies or Venues run comes back with every row.
        if (selected().kind.listsAll()) {
            nameFilter.clear();
        }
        status.setText("Seed " + text + " chosen: " + run.describe(selected().kind) + ". Press "
                + generate.getText() + " to make it again.");
    }

    private Sheet<?> selected() {
        Tab tab = tabs.getSelectionModel().getSelectedItem();
        return sheets.get((Kind) tab.getUserData());
    }

    /**
     * The Companies and Venues tabs list every row as soon as they're first
     * shown, in the order of the seed the box shows, or a new one.
     */
    private void loadCompaniesOnce() {
        Sheet<?> sheet = selected();
        if (sheet.kind.listsAll() && !sheet.loaded && !sheet.running) {
            generate();
        }
    }

    /** Shows a control and gives it room, or hides it and takes the room back. */
    private static void show(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }

    private void refreshControls() {
        Sheet<?> sheet = selected();
        // Companies and venues show every one, filtered by name: no count or region, and Filter for Generate.
        boolean companies = sheet.kind.listsAll();
        for (Node node : List.of(countLabel, count, regionLabel, region)) {
            show(node, !companies);
        }
        show(nameLabel, companies);
        show(nameFilter, companies);
        generate.setText(companies ? "Filter" : "Generate");
        if (generateItem != null) {
            generateItem.setText(companies ? "Filter" : "Generate");
        }
        realCompanies.setDisable(sheet.kind == Kind.NAMES);
        // One switch: real employers on People and Companies, real venue names and websites on Venues.
        realCompanies.setText(sheet.kind == Kind.VENUES ? "Real venues" : "Real companies");
        generate.setDisable(sheet.running);
        clear.setDisable(sheet.running || sheet.table.size() == 0);
        status.setText(sheet.describe());
        // Beside the seed in the status line, and only while the line shows one.
        boolean hasSeed = sheet.shownSeed() != null;
        copySeed.setVisible(hasSeed);
        copySeed.setManaged(hasSeed);
        if (rowCount != null) {
            rowCount.setText(sheet.kind.count(sheet.table.size()));
        }
        Tab tab = tabs.getSelectionModel().getSelectedItem();
        viewGroup.getToggles().stream().filter(t -> t.getUserData() == tab).findFirst()
                .ifPresent(t -> t.setSelected(true));
        if (copy != null) {
            refreshEditMenu();
            save.setDisable(sheet.running || sheet.table.size() == 0);
        }
    }

    /**
     * A company in a modal dialog of its own: its fields, then a menu of
     * counts and Generate, which makes that many people who all work there,
     * on the People tab.
     *
     * @param owner      the window it belongs to and blocks: the main window, or a person's dialog
     * @param company    the company
     * @param closeOwner closes the owner too, when it's a dialog, once Generate is pressed
     */
    private void openCompany(Window owner, Company company, Runnable closeOwner) {
        ComboBox<Integer> hireCount = countMenu(CountChoices.upTo(properties.maxCount()),
                CountChoices.upTo(properties.maxCount()).get(0));
        hireCount.setId("hireCount");
        Label generateLabel = new Label("Generate");
        generateLabel.setLabelFor(hireCount);
        Button hire = new Button("Generate");
        hire.setId("hire");
        hire.setDefaultButton(true);
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox footer = new HBox(8, generateLabel, hireCount, new Label("People"), gap, hire);
        footer.setAlignment(Pos.CENTER_LEFT);

        Label busy = new Label();
        busy.setId("hireBusy");
        busy.setWrapText(true);
        busy.setManaged(false);
        VBox foot = new VBox(6, footer, busy);
        Dialog<Void> dialog = RecordDialog.create(owner, Kind.COMPANIES, company.name(), Columns.companies(),
                company, Map.of(), foot);
        hire.setOnAction(e -> {
            // The People tab can make one run at a time: say so and keep the dialogs open.
            if (peopleSheet.running) {
                busy.setText("People are still generating. Try again when they're done.");
                busy.setManaged(true);
                return;
            }
            dialog.close();
            closeOwner.run();
            hire(company, hireCount.getValue());
        });
        dialog.show();
    }

    /**
     * Shows the People tab and generates {@code n} people, Mixed and on a
     * new seed, who all work for {@code company}. The toolbar is set to the
     * same count, region and seed, so its Generate remakes the same people,
     * each with their own employer.
     */
    private void hire(Company company, int n) {
        tabs.getTabs().stream().filter(t -> t.getUserData() == Kind.PEOPLE).findFirst()
                .ifPresent(t -> tabs.getSelectionModel().select(t));
        setCount(n);
        region.getSelectionModel().select(MIXED);
        seed.setValue(null);
        seed.getEditor().clear();
        GenerateRequest request = new GenerateRequest(n, null, null, realCompanies.isSelected());
        peopleSheet.generate(request, r -> service.hire(r, company), company.name());
    }

    /** One tab: its table, how it generates, and the state behind its status line. */
    private final class Sheet<T> {
        final Kind kind;
        final ResultsTable<T> table;
        final Function<GenerateRequest, Generated<T>> generator;
        Long seed;
        final SeedHistory history = new SeedHistory();
        boolean running;
        int pending;
        String error;
        /** The company everyone works for, when the company dialog made them; otherwise {@code null}. */
        String workplace;
        /** The name filter the rows were made with, or {@code null}. */
        String filter;
        /** Whether it has generated, or been asked to, since the window opened. */
        boolean loaded;

        Sheet(Kind kind, List<Column<T>> columns, Function<GenerateRequest, Generated<T>> generator) {
            this.kind = kind;
            // Companies, venues and people come in thousands, so they show a page at a time.
            this.table = new ResultsTable<>(columns, Columns.defaultSort(kind),
                    kind.listsAll() || kind == Kind.PEOPLE);
            if (kind.listsAll()) {
                table.setPlaceholder("Nothing yet. Press Filter.");
            }
            if (kind.listsAll() || kind == Kind.PEOPLE) {
                table.setOnRowOpen(this::open);
            }
            this.generator = generator;
        }

        void generate(GenerateRequest request) {
            generate(request, generator, null);
        }

        /**
         * Generates in the background, then shows the rows.
         *
         * @param how       makes the rows
         * @param workplace the company everyone works for, for the status line, or {@code null}
         */
        void generate(GenerateRequest request, Function<GenerateRequest, Generated<T>> how, String workplace) {
            Task<Generated<T>> task = new Task<>() {
                @Override
                protected Generated<T> call() {
                    return how.apply(request);
                }
            };
            task.setOnSucceeded(e -> {
                Generated<T> result = task.getValue();
                if (kind.listsAll()) {
                    table.setPlaceholder(request.name() == null ? "No " + kind.title().toLowerCase() + "."
                            : "No Matches");
                }
                table.setRows(result.rows());
                seed = result.seed();
                history.add(SeedHistory.Run.of(request, result.seed()));
                saveHistory();
                running = false;
                refreshControls();
                if (selected() == this) {
                    showSeedOf(this);
                }
            });
            task.setOnFailed(e -> {
                running = false;
                error = "Couldn't generate " + kind.title().toLowerCase() + ": " + task.getException().getMessage();
                refreshControls();
            });
            running = true;
            pending = request.count();
            error = null;
            this.workplace = workplace;
            filter = request.name();
            loaded = true;
            refreshControls();
            Thread worker = new Thread(task, "faux-generate");
            worker.setDaemon(true);
            worker.start();
        }

        /**
         * A double-clicked row, in a modal dialog of its own. A company's
         * dialog can generate people who work there; a person's employer
         * opens that company's.
         */
        void open(T row) {
            if (row instanceof Company company) {
                openCompany(stage, company, () -> { });
                return;
            }
            Map<String, Consumer<Dialog<Void>>> links = Map.of();
            if (row instanceof Person person) {
                links = Map.of("Employer", personDialog -> openCompany(
                        personDialog.getDialogPane().getScene().getWindow(), person.employer(), personDialog::close));
            }
            Dialog<Void> dialog = RecordDialog.create(stage, kind, heading(row), table.columns(), row, links, null);
            // show(), not showAndWait(): it's modal either way, and the FX thread stays free.
            dialog.show();
        }

        private String heading(T row) {
            if (row instanceof org.tauasa.faux.model.Person person) {
                return person.name().fullName();
            }
            if (row instanceof org.tauasa.faux.model.Company company) {
                return company.name();
            }
            if (row instanceof org.tauasa.faux.model.Venue venue) {
                return venue.name();
            }
            return String.valueOf(row);
        }

        void clear() {
            table.clear();
            seed = null;
            error = null;
            workplace = null;
            filter = null;
            if (kind.listsAll()) {
                table.setPlaceholder("Nothing yet. Press Filter.");
            }
        }

        String describe() {
            if (running) {
                return kind.listsAll() ? "Generating the " + kind.singularTitle().toLowerCase() + " list..."
                        : "Generating " + kind.count(pending) + "...";
            }
            if (error != null) {
                return error;
            }
            if (table.size() == 0 && filter != null && seed != null) {
                return "No " + kind.title().toLowerCase() + " start with \"" + filter + "\".";
            }
            if (table.size() == 0) {
                return "No " + kind.title().toLowerCase() + " yet.";
            }
            return kind.count(table.size()) + (workplace == null ? "" : " at " + workplace)
                    + (filter == null ? "" : " starting with \"" + filter + "\"") + ", seed " + seed;
        }

        /** The seed {@link #describe()} shows, or {@code null} when it shows none. */
        Long shownSeed() {
            return running || error != null || table.size() == 0 ? null : seed;
        }
    }
}
