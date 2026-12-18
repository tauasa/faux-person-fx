package org.tauasa.faux.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Drives the real window: generate, tabs, clear, and bad input. Needs a display. */
class MainViewTest {

    private Stage stage;
    private Scene scene;
    private MainView view;
    /** The OS's light or dark setting, as the app's System mode sees it. */
    private final java.util.concurrent.atomic.AtomicBoolean osDark = new java.util.concurrent.atomic.AtomicBoolean();
    private final SystemTheme systemTheme = new SystemTheme(
            cmd -> osDark.get() ? java.util.Optional.of("Dark\n") : java.util.Optional.empty(), "Mac OS X");
    private final java.util.List<String> opened = new java.util.concurrent.CopyOnWriteArrayList<>();

    @BeforeAll
    static void startToolkit() throws InterruptedException {
        Fx.start();
    }

    @BeforeEach
    void openWindow() throws Exception {
        FauxFxProperties properties = new FauxFxProperties(100, 1000);
        view = new MainView(new FauxService(properties), properties, new About("1.2.3", "0.2.0"), systemTheme);
        stage = Fx.call(() -> {
            Stage s = new Stage();
            view.show(s, opened::add);
            return s;
        });
        scene = stage.getScene();
        // The window opens on People; most tests start from Names.
        selectTab(Kind.NAMES);
    }

    /** People, Companies, Venues, Names, left to right; the window opens on People. */
    @Test
    void peopleIsTheFirstTabAndNamesTheLast() throws Exception {
        FauxFxProperties properties = new FauxFxProperties(100, 1000);
        MainView fresh = new MainView(new FauxService(properties), properties, new About("1.2.3", "0.2.0"), systemTheme);
        Stage other = Fx.call(() -> {
            Stage s = new Stage();
            fresh.show(s, opened::add);
            return s;
        });
        try {
            TabPane tabs = (TabPane) other.getScene().lookup("#tabs");
            assertEquals(java.util.List.of("People", "Companies", "Venues", "Names"),
                    Fx.call(() -> tabs.getTabs().stream().map(Tab::getText).toList()));
            assertEquals("People", Fx.call(() -> tabs.getSelectionModel().getSelectedItem().getText()));
        } finally {
            Fx.run(other::close);
        }
    }

    /** The selected tab's row count sits on the tab row, and follows generating, clearing and switching. */
    @Test
    void theRowCountShowsOnTheTabRow() throws Exception {
        Label count = node("#rowCount", Label.class);
        assertEquals("0 names", Fx.call(count::getText));
        generate("25", "42");
        assertEquals("25 names", Fx.call(count::getText));
        selectTab(Kind.PEOPLE);
        assertEquals("0 people", Fx.call(count::getText));
        selectTab(Kind.NAMES);
        assertEquals("25 names", Fx.call(count::getText));
        Fx.run(() -> node("#clear", Button.class).fire());
        assertEquals("0 names", Fx.call(count::getText));
        // On the tab row: level with the tab headers, centered, and not in the way of a click.
        assertTrue(Fx.call(count::isMouseTransparent));
        double countY = Fx.call(() -> count.localToScene(0, 0).getY());
        double tabY = Fx.call(() -> node("#tabs", TabPane.class).localToScene(0, 0).getY());
        assertTrue(countY - tabY < 20, "count " + countY + ", tabs " + tabY);
        double middle = Fx.call(() -> count.localToScene(count.getWidth() / 2, 0).getX());
        double width = Fx.call(() -> scene.getWidth());
        assertTrue(Math.abs(middle - width / 2) < 20, "count's middle " + middle + ", window " + width);
    }

    @AfterEach
    void closeWindow() throws Exception {
        Fx.run(stage::close);
    }

    @Test
    void generateFillsTheTabAndReportsTheSeed() throws Exception {
        assertEquals("No names yet.", status());
        generate("25", "42");
        assertEquals("25 names, seed 42", status());
        assertEquals(25, rowsOnSelectedTab());
        assertFalse(Fx.call(() -> node("#clear", Button.class).isDisabled()));
    }

    @Test
    void blankSeedReportsTheOneUsed() throws Exception {
        generate("10", "");
        String status = status();
        assertTrue(status.matches("10 names, seed -?\\d+"), status);
    }

    @Test
    void otherTabsKeepTheirRows() throws Exception {
        generate("25", "42");
        selectTab(Kind.PEOPLE);
        assertEquals("No people yet.", status());
        assertEquals(0, rowsOnSelectedTab());
        generate("5", "7");
        assertEquals("5 people, seed 7", status());

        selectTab(Kind.NAMES);
        assertEquals("25 names, seed 42", status());
        assertEquals(25, rowsOnSelectedTab());
    }

    @Test
    void controlsThatDontApplyAreDisabled() throws Exception {
        selectTab(Kind.NAMES);
        assertTrue(Fx.call(() -> node("#realCompanies", CheckBox.class).isDisabled()), "names have no company");
        assertFalse(Fx.call(() -> node("#region", ComboBox.class).isDisabled()));
        selectTab(Kind.COMPANIES);
        assertFalse(Fx.call(() -> node("#region", ComboBox.class).isVisible()), "companies have no region");
        assertFalse(Fx.call(() -> count().isVisible()), "companies have no count");
        assertTrue(Fx.call(() -> node("#nameFilter", TextField.class).isVisible()));
        assertEquals("Filter", Fx.call(() -> node("#generate", Button.class).getText()));
        assertEquals("Filter", Fx.call(() -> menuItem("menuGenerate").getText()));
        // The name box sits right before Filter, its label before it.
        java.util.List<javafx.scene.Node> bar = Fx.call(() -> java.util.List.copyOf(
                node("#generate", Button.class).getParent().getChildrenUnmodifiable()));
        int filter = bar.indexOf(Fx.call(() -> node("#generate", Button.class)));
        assertEquals(Fx.call(() -> node("#nameFilter", TextField.class)), bar.get(filter - 1));
        assertEquals("Name", Fx.call(() -> ((Label) bar.get(filter - 2)).getText()));
        assertFalse(Fx.call(() -> node("#realCompanies", CheckBox.class).isDisabled()));
        selectTab(Kind.PEOPLE);
        assertFalse(Fx.call(() -> node("#region", ComboBox.class).isDisabled()));
        assertTrue(Fx.call(() -> count().isVisible()));
        assertFalse(Fx.call(() -> node("#nameFilter", TextField.class).isVisible()), "people have no name filter");
        assertEquals("Generate", Fx.call(() -> node("#generate", Button.class).getText()));
        assertFalse(Fx.call(() -> node("#realCompanies", CheckBox.class).isDisabled()));
    }

    /** The Companies tab lists every company as soon as it's shown, a page at a time. */
    @Test
    void theCompaniesTabListsEveryCompanyWhenShown() throws Exception {
        selectTab(Kind.COMPANIES);
        int every = new FauxService(new FauxFxProperties(100, 1000))
                .companies(new GenerateRequest(1, null, 1L, false)).rows().size();
        assertTrue(status().matches(java.util.regex.Pattern.quote(Kind.COMPANIES.count(every)) + ", seed -?\\d+"),
                status());
        assertEquals(100, rowsOnSelectedTab());
        assertEquals(Kind.COMPANIES.count(every), Fx.call(() -> node("#rowCount", Label.class).getText()));
        assertEquals("Page 1 of " + ((every + 99) / 100),
                Fx.call(() -> ((Label) selectedTable().getParent().lookup("#pageLabel")).getText()));
    }

    /** The Venues tab lists every venue when shown, with Filter, and its switch says Real venues. */
    @Test
    void theVenuesTabListsEveryVenueWithARealVenuesSwitch() throws Exception {
        selectTab(Kind.VENUES);
        int every = new FauxService(new FauxFxProperties(100, 1000))
                .venues(new GenerateRequest(1, null, 1L, false)).rows().size();
        assertTrue(status().matches(java.util.regex.Pattern.quote(Kind.VENUES.count(every)) + ", seed -?\\d+"),
                status());
        assertEquals(100, rowsOnSelectedTab());
        assertEquals("Filter", Fx.call(() -> node("#generate", Button.class).getText()));
        assertEquals("Real venues", Fx.call(() -> node("#realCompanies", CheckBox.class).getText()));
        assertTrue(Fx.call(() -> node("#nameFilter", TextField.class).isVisible()));
        selectTab(Kind.COMPANIES);
        assertEquals("Real companies", Fx.call(() -> node("#realCompanies", CheckBox.class).getText()));
    }

    /** The People tab shows a page at a time, sorted across every page, with the pager below. */
    @Test
    void thePeopleTabShowsAPageAtATime() throws Exception {
        selectTab(Kind.PEOPLE);
        generate("250", "3");
        assertEquals("250 people, seed 3", status());
        assertEquals("250 people", Fx.call(() -> node("#rowCount", Label.class).getText()));
        assertEquals(100, rowsOnSelectedTab());
        assertEquals("Page 1 of 3", Fx.call(() -> ((Label) selectedTable().getParent().lookup("#pageLabel")).getText()));
        java.util.List<org.tauasa.faux.model.Person> people = new FauxService(new FauxFxProperties(100, 1000))
                .people(new GenerateRequest(250, null, 3L, false)).rows();
        java.util.List<org.tauasa.faux.model.Person> byLastName = new java.util.ArrayList<>(people);
        byLastName.sort(Columns.people(java.time.LocalDate.now()).get(1).comparator());
        Fx.run(() -> ((Button) selectedTable().getParent().lookup("#lastPage")).fire());
        assertEquals(byLastName.subList(200, 250), Fx.call(() -> selectedTable().getItems().stream()
                .map(p -> (org.tauasa.faux.model.Person) p).toList()));
    }

    /** Filter keeps the companies whose name starts with the text, in any case. */
    @Test
    void filterKeepsCompaniesStartingWithTheName() throws Exception {
        selectTab(Kind.COMPANIES);
        Fx.run(() -> {
            node("#nameFilter", TextField.class).setText("ora");
            seedField().setText("7");
            node("#generate", Button.class).fire();
        });
        awaitDone();
        java.util.List<String> names = Fx.call(() -> selectedTable().getItems().stream()
                .map(c -> ((org.tauasa.faux.model.Company) c).name()).toList());
        assertFalse(names.isEmpty(), "no company starts with Ora");
        assertTrue(names.stream().allMatch(n -> n.toLowerCase().startsWith("ora")), names.toString());
        assertEquals(Kind.COMPANIES.count(names.size()) + " starting with \"ora\", seed 7", status());
    }

    /** A filter nothing matches says so, in the table and the status line. */
    @Test
    void aFilterNothingMatchesSaysNoMatches() throws Exception {
        selectTab(Kind.COMPANIES);
        Fx.run(() -> {
            node("#nameFilter", TextField.class).setText("zzzzqx");
            node("#generate", Button.class).fire();
        });
        awaitDone();
        assertEquals(0, rowsOnSelectedTab());
        assertEquals("No companies start with \"zzzzqx\".", status());
        assertEquals("No Matches", Fx.call(() -> ((Label) selectedTable().getPlaceholder()).getText()));
    }

    /** A past Companies seed empties the Name box, since the history keeps no filter, and says Filter. */
    @Test
    void aPastCompaniesSeedEmptiesTheNameBox() throws Exception {
        selectTab(Kind.COMPANIES);
        Fx.run(() -> {
            node("#nameFilter", TextField.class).setText("ora");
            seedField().setText("7");
            node("#generate", Button.class).fire();
        });
        awaitDone();
        Fx.run(() -> {
            seedField().setText("8");
            node("#generate", Button.class).fire();
        });
        awaitDone();
        Fx.run(() -> {
            seedBox().show();
            seedBox().setValue("7");
            seedBox().hide();
        });
        assertEquals("", Fx.call(() -> node("#nameFilter", TextField.class).getText()));
        assertEquals("Seed 7 chosen: every company. Press Filter to make it again.", status());
    }

    /** The name box takes at most 100 characters, as faux-person-web does. */
    @Test
    void theNameBoxTakesAtMostAHundredCharacters() throws Exception {
        selectTab(Kind.COMPANIES);
        Fx.run(() -> node("#nameFilter", TextField.class).setText("x".repeat(100)));
        Fx.run(() -> node("#nameFilter", TextField.class).appendText("y"));
        assertEquals(100, Fx.call(() -> node("#nameFilter", TextField.class).getText().length()));
    }

    @Test
    void clearEmptiesOnlyTheSelectedTab() throws Exception {
        generate("25", "42");
        selectTab(Kind.COMPANIES);
        Fx.run(() -> node("#clear", Button.class).fire());
        assertEquals("No companies yet.", status());
        assertEquals(0, rowsOnSelectedTab());
        selectTab(Kind.NAMES);
        assertEquals(25, rowsOnSelectedTab());
    }

    @Test
    void badSeedIsReportedAndGeneratesNothing() throws Exception {
        generate("25", "42");
        typeAndGenerate("25", "not a number");
        assertTrue(status().startsWith("Seed must be a whole number"), status());
        assertEquals(25, rowsOnSelectedTab());
    }

    @Test
    void badCountIsReported() throws Exception {
        typeAndGenerate("0", "");
        assertEquals("Count must be from 1 to 1000", status());
        typeAndGenerate("1001", "");
        assertEquals("Count must be from 1 to 1000", status());
        assertEquals(0, rowsOnSelectedTab());
    }

    /** Count is a menu of the company dialog's counts up to max-count, with the default among them. */
    @Test
    void countIsAMenuOfTheCompanyDialogsCounts() throws Exception {
        assertEquals(java.util.List.of(10, 25, 50, 100, 250, 500, 1000),
                Fx.call(() -> java.util.List.copyOf(count().getItems())));
        assertEquals(100, Fx.call(() -> count().getValue()));
        assertFalse(Fx.call(() -> count().isEditable()), "the count can be typed");
        assertEquals("1,000", Fx.call(() -> count().getConverter().toString(1000)));
        for (Kind kind : MainView.TAB_ORDER) {
            selectTab(kind);
            assertFalse(Fx.call(() -> count().isDisabled()), kind + " has no count");
        }
    }

    /** A past run's count that the menu doesn't have is added in order, so it can be shown and chosen. */
    @Test
    void aPastCountTheMenuLacksIsAddedInOrder() throws Exception {
        generate("12", "5");
        generate("10", "6");
        Fx.run(() -> {
            seedBox().show();
            seedBox().setValue("5");
            seedBox().hide();
        });
        assertEquals(12, Fx.call(() -> count().getValue()));
        assertEquals(java.util.List.of(10, 12, 25, 50, 100, 250, 500, 1000),
                Fx.call(() -> java.util.List.copyOf(count().getItems())));
    }

    @Test
    void regionsAreListedAToZAfterMixed() throws Exception {
        java.util.List<String> items = Fx.call(() -> java.util.List.copyOf(
                node("#region", ComboBox.class).getItems().stream().map(Object::toString).toList()));
        assertEquals(MainView.MIXED, items.get(0));
        java.util.List<String> rest = items.subList(1, items.size());
        assertEquals(rest.stream().sorted().toList(), rest);
        assertEquals(org.tauasa.faux.model.Region.values().length, rest.size());
    }

    @Test
    void menuBarHasTheStandardMenus() throws Exception {
        java.util.List<String> menus = Fx.call(() -> node("#menuBar", MenuBar.class).getMenus().stream()
                .map(Menu::getText).toList());
        assertEquals(java.util.List.of("File", "Edit", "View", "Help"), menus);
        assertEquals("About faux-person-fx", Fx.call(() -> menuItem("menuAbout").getText()));
    }

    /** Help > About opens its dialog from the menu, as a click does, without an exception. */
    @Test
    void helpAboutOpensItsDialog() throws Exception {
        java.util.List<Throwable> thrown = new java.util.concurrent.CopyOnWriteArrayList<>();
        Thread.UncaughtExceptionHandler was = Fx.call(() -> Thread.currentThread().getUncaughtExceptionHandler());
        Fx.run(() -> Thread.currentThread().setUncaughtExceptionHandler((t, e) -> thrown.add(e)));
        try {
            // Not Fx.run: About waits for its dialog to close, so this mustn't wait for it.
            javafx.application.Platform.runLater(() -> {
                try {
                    menuItem("menuAbout").fire();
                } catch (Throwable e) {
                    thrown.add(e);
                }
            });
            long deadline = System.nanoTime() + 5_000_000_000L;
            java.util.List<Stage> open = java.util.List.of();
            while (open.isEmpty() && thrown.isEmpty() && System.nanoTime() < deadline) {
                Thread.sleep(20);
                open = Fx.call(this::otherWindows);
            }
            for (Stage dialog : open) {
                assertEquals("About faux-person-fx", Fx.call(dialog::getTitle));
                Fx.run(dialog::close);
            }
            if (!thrown.isEmpty()) {
                throw new AssertionError("Help > About threw", thrown.get(0));
            }
            assertEquals(1, open.size(), "no About dialog opened");
        } finally {
            Fx.run(() -> Thread.currentThread().setUncaughtExceptionHandler(was));
        }
    }

    @Test
    void theMenuBarIsVisibleInTheWindow() throws Exception {
        MenuBar bar = Fx.call(() -> node("#menuBar", MenuBar.class));
        assertFalse(Fx.call(bar::isUseSystemMenuBar), "menus go to the screen's menu bar, not the window");
        assertTrue(Fx.call(() -> bar.isVisible() && bar.isManaged()), "menu bar hidden");
        assertTrue(Fx.call(bar::getHeight) > 0, "menu bar takes no space in the window");
    }

    @Test
    void fileGenerateAndEditClearActOnTheSelectedTab() throws Exception {
        selectTab(Kind.PEOPLE);
        Fx.run(() -> {
            count().setValue(15);
            seedField().setText("8");
            menuItem("menuGenerate").fire();
        });
        awaitDone();
        assertEquals("15 people, seed 8", status());
        selectTab(Kind.NAMES);
        assertEquals("No names yet.", status(), "File > Generate filled the wrong tab");
        selectTab(Kind.PEOPLE);
        Fx.run(() -> menuItem("menuClear").fire());
        assertEquals("No people yet.", status());
        assertTrue(Fx.call(() -> menuItem("menuClear").isDisable()), "nothing left to clear");
    }

    @Test
    void viewMenuAndTabsStayInStep() throws Exception {
        Fx.run(() -> menuItem("menuViewPeople").fire());
        assertEquals(0, Fx.call(() -> node("#tabs", TabPane.class).getSelectionModel().getSelectedIndex()));
        selectTab(Kind.COMPANIES);
        assertTrue(Fx.call(() -> ((RadioMenuItem) menuItem("menuViewCompanies")).isSelected()));
        assertFalse(Fx.call(() -> ((RadioMenuItem) menuItem("menuViewPeople")).isSelected()));
    }

    @Test
    void selectAllSelectsEveryRowAndCopyPutsThemOnTheClipboard() throws Exception {
        Fx.run(() -> node("#tabs", TabPane.class).requestFocus());
        assertTrue(Fx.call(() -> menuItem("menuCopy").isDisable()), "nothing to copy yet");
        generate("4", "2");
        Fx.run(() -> node("#tabs", TabPane.class).requestFocus());
        Fx.run(() -> menuItem("menuSelectAll").fire());
        assertEquals(4, Fx.call(() -> selectedTable().getSelectionModel().getSelectedIndices().size()));
        assertFalse(Fx.call(() -> menuItem("menuCopy").isDisable()));

        String saved = Fx.call(() -> javafx.scene.input.Clipboard.getSystemClipboard().getString());
        try {
            Fx.run(() -> menuItem("menuCopy").fire());
            String copied = Fx.call(() -> javafx.scene.input.Clipboard.getSystemClipboard().getString());
            String[] lines = copied.split("\n");
            assertEquals("First name\tLast name\tNative name", lines[0]);
            assertEquals(5, lines.length);
        } finally {
            restoreClipboard(saved);
        }
    }

    @Test
    void theCopyIconBesideTheSeedCopiesItAndShowsACheckMark() throws Exception {
        assertFalse(Fx.call(() -> node("#copySeed", Button.class).isVisible()), "no seed yet, no icon");
        generate("4", "4242");
        assertTrue(status().endsWith("seed 4242"), status());
        assertTrue(Fx.call(() -> node("#copySeed", Button.class).isVisible()), "beside the seed");
        assertEquals("Copy seed", Fx.call(() -> node("#copySeed", Button.class).getAccessibleText()));

        String saved = Fx.call(() -> javafx.scene.input.Clipboard.getSystemClipboard().getString());
        try {
            Fx.run(() -> node("#copySeed", Button.class).fire());
            assertEquals("4242", Fx.call(() -> javafx.scene.input.Clipboard.getSystemClipboard().getString()));
            assertEquals("Seed copied", Fx.call(() -> node("#copySeed", Button.class).getAccessibleText()));
            long deadline = System.nanoTime() + 5_000_000_000L;
            while (!"Copy seed".equals(Fx.call(() -> node("#copySeed", Button.class).getAccessibleText()))) {
                if (System.nanoTime() > deadline) {
                    throw new AssertionError("the check mark never went back to the copy icon");
                }
                Thread.sleep(50);
            }
        } finally {
            restoreClipboard(saved);
        }

        Fx.run(() -> node("#clear", Button.class).fire());
        assertFalse(Fx.call(() -> node("#copySeed", Button.class).isVisible()), "cleared: no seed, no icon");
    }

    @Test
    void inATextBoxSelectAllAndCopyActOnItsText() throws Exception {
        generate("4", "2");
        Fx.run(() -> {
            TextField seed = seedField();
            seed.setText("12345");
            seed.requestFocus();
        });
        // Focus moving into the box enables Copy even with no rows selected.
        assertFalse(Fx.call(() -> menuItem("menuCopy").isDisable()), "Copy stayed disabled in the seed box");
        Fx.run(() -> menuItem("menuSelectAll").fire());
        assertEquals("12345", Fx.call(() -> seedField().getSelectedText()));
        assertEquals(0, Fx.call(() -> selectedTable().getSelectionModel().getSelectedIndices().size()),
                "Select All in a text box selected the rows");

        String saved = Fx.call(() -> javafx.scene.input.Clipboard.getSystemClipboard().getString());
        try {
            Fx.run(() -> menuItem("menuCopy").fire());
            assertEquals("12345", Fx.call(() -> javafx.scene.input.Clipboard.getSystemClipboard().getString()));
        } finally {
            restoreClipboard(saved);
        }
    }

    @Test
    void menuShortcutsAreTheStandardOnes() throws Exception {
        assertEquals("Shortcut+C", Fx.call(() -> menuItem("menuCopy").getAccelerator().getName()));
        assertEquals("Shortcut+A", Fx.call(() -> menuItem("menuSelectAll").getAccelerator().getName()));
        assertEquals("Shortcut+S", Fx.call(() -> menuItem("menuSave").getAccelerator().getName()));
        assertEquals("Shortcut+G", Fx.call(() -> menuItem("menuGenerate").getAccelerator().getName()));
        // The View shortcuts follow the tabs: People first, Names last.
        assertEquals("Shortcut+1", Fx.call(() -> menuItem("menuViewPeople").getAccelerator().getName()));
        assertEquals("Shortcut+3", Fx.call(() -> menuItem("menuViewVenues").getAccelerator().getName()));
        assertEquals("Shortcut+4", Fx.call(() -> menuItem("menuViewNames").getAccelerator().getName()));
    }

    @Test
    void aBlankSeedIsFilledInWithTheOneUsed() throws Exception {
        generate("10", "");
        String shown = Fx.call(() -> seedField().getText());
        assertTrue(shown.matches("-?\\d+"), "seed box shows: " + shown);
        assertEquals("10 names, seed " + shown, status());
    }

    @Test
    void eachTabShowsItsOwnLastSeed() throws Exception {
        generate("10", "11");
        selectTab(Kind.PEOPLE);
        assertEquals("", Fx.call(() -> seedField().getText()), "a tab with no runs shows no seed");
        generate("5", "22");
        assertEquals("22", Fx.call(() -> seedField().getText()));
        selectTab(Kind.NAMES);
        assertEquals("11", Fx.call(() -> seedField().getText()));
        selectTab(Kind.PEOPLE);
        assertEquals("22", Fx.call(() -> seedField().getText()));

        // Clear empties the table but the box keeps the last seed, to make it again.
        Fx.run(() -> node("#clear", Button.class).fire());
        assertEquals("22", Fx.call(() -> seedField().getText()));
    }

    @Test
    void theListHoldsThisTabsSeedsMostRecentFirst() throws Exception {
        generate("3", "1");
        generate("3", "2");
        generate("3", "3");
        generate("3", "1");
        assertEquals(java.util.List.of("1", "3", "2"), Fx.call(() -> java.util.List.copyOf(seedBox().getItems())));
        selectTab(Kind.COMPANIES);
        // Only its own run: the list it showed when it opened.
        assertEquals(1, Fx.call(() -> seedBox().getItems().size()), "another tab's seeds leaked in");
        assertFalse(Fx.call(() -> seedBox().getItems().contains("2")));
    }

    @Test
    void clickingTheSeedBoxOpensTheList() throws Exception {
        Fx.run(() -> seedField().fireEvent(click()));
        assertFalse(Fx.call(() -> seedBox().isShowing()), "opened an empty list");
        generate("3", "1");
        Fx.run(() -> seedField().fireEvent(click()));
        assertTrue(Fx.call(() -> seedBox().isShowing()));
        Fx.run(() -> seedBox().hide());
    }

    @Test
    void choosingAPastSeedRestoresItsSettingsAndRemakesTheSameRows() throws Exception {
        selectTab(Kind.PEOPLE);
        Fx.run(() -> {
            node("#region", ComboBox.class).getSelectionModel().select("JPN");
            node("#realCompanies", CheckBox.class).setSelected(true);
        });
        generate("12", "5");
        java.util.List<Object> first = Fx.call(() -> java.util.List.copyOf(selectedTable().getItems()));

        Fx.run(() -> {
            node("#region", ComboBox.class).getSelectionModel().select(MainView.MIXED);
            node("#realCompanies", CheckBox.class).setSelected(false);
        });
        generate("30", "6");

        Fx.run(() -> {
            seedBox().show();
            seedBox().setValue("5");
            seedBox().hide();
        });
        assertEquals(12, Fx.call(() -> count().getValue()));
        assertEquals("JPN", Fx.call(() -> node("#region", ComboBox.class).getValue()));
        assertTrue(Fx.call(() -> node("#realCompanies", CheckBox.class).isSelected()));
        assertEquals("5", Fx.call(() -> seedField().getText()));

        Fx.run(() -> node("#generate", Button.class).fire());
        awaitDone();
        assertEquals("12 people, seed 5", status());
        assertEquals(first, Fx.call(() -> java.util.List.copyOf(selectedTable().getItems())));
    }

    @Test
    void typingASeedDoesntChangeTheOtherSettings() throws Exception {
        generate("12", "5");
        Fx.run(() -> {
            count().setValue(40);
            seedField().setText("5");
            seedBox().setValue("5");
        });
        assertEquals(40, Fx.call(() -> count().getValue()));
    }

    @Test
    void randomClearsTheSeedSoTheNextRunPicksANewOne() throws Exception {
        generate("5", "77");
        Fx.run(() -> node("#randomSeed", Button.class).fire());
        assertEquals("", Fx.call(() -> seedField().getText()));
        Fx.run(() -> node("#generate", Button.class).fire());
        awaitDone();
        String shown = Fx.call(() -> seedField().getText());
        assertTrue(shown.matches("-?\\d+") && !shown.equals("77"), "seed box shows: " + shown);
    }

    @Test
    void enterInTheSeedBoxGeneratesOnce() throws Exception {
        Fx.run(() -> {
            count().setValue(6);
            seedField().setText("9");
            seedField().fireEvent(enter());
        });
        awaitDone();
        assertEquals("6 names, seed 9", status());
        assertEquals(java.util.List.of("9"), Fx.call(() -> java.util.List.copyOf(seedBox().getItems())));
    }

    @Test
    void theNextSessionOpensWithEachTabsHistory(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws Exception {
        String file = dir.resolve("history.txt").toString();
        Stage first = openWith(file);
        Scene firstScene = first.getScene();
        Fx.run(() -> {
            ((ComboBox<Integer>) firstScene.lookup("#count")).setValue(7);
            ((ComboBox<?>) firstScene.lookup("#seed")).getEditor().setText("31");
            ((Button) firstScene.lookup("#generate")).fire();
        });
        awaitText(firstScene, "7 people, seed 31");
        Fx.run(() -> {
            ((TabPane) firstScene.lookup("#tabs")).getSelectionModel().select(3);
            ((ComboBox<?>) firstScene.lookup("#seed")).getEditor().setText("32");
            ((Button) firstScene.lookup("#generate")).fire();
        });
        awaitText(firstScene, "7 names, seed 32");
        Fx.run(first::close);

        Stage second = openWith(file);
        Scene secondScene = second.getScene();
        try {
            assertEquals("31", Fx.call(() -> ((ComboBox<?>) secondScene.lookup("#seed")).getEditor().getText()),
                    "the People tab opened without its last seed");
            assertEquals(java.util.List.of("31"),
                    Fx.call(() -> java.util.List.copyOf(((ComboBox<?>) secondScene.lookup("#seed")).getItems())));
            Fx.run(() -> ((TabPane) secondScene.lookup("#tabs")).getSelectionModel().select(3));
            assertEquals("32", Fx.call(() -> ((ComboBox<?>) secondScene.lookup("#seed")).getEditor().getText()));
        } finally {
            Fx.run(second::close);
        }
    }

    private static Stage openWith(String historyFile) throws Exception {
        return openWith(new FauxFxProperties(100, 1000, historyFile));
    }

    private static Stage openWith(FauxFxProperties properties) throws Exception {
        MainView other = new MainView(new FauxService(properties), properties, new About("1.2.3", "0.2.0"),
                new SystemTheme(cmd -> java.util.Optional.empty(), "Mac OS X"));
        return Fx.call(() -> {
            Stage s = new Stage();
            other.show(s, url -> { });
            return s;
        });
    }

    private static void awaitText(Scene scene, String expected) throws Exception {
        long deadline = System.nanoTime() + 10_000_000_000L;
        while (!expected.equals(Fx.call(() -> ((Label) scene.lookup("#status")).getText()))) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("status never became: " + expected);
            }
            Thread.sleep(20);
        }
    }

    @Test
    void doubleClickingAPersonOpensItInAModalDialog() throws Exception {
        selectTab(Kind.PEOPLE);
        generate("20", "4");
        org.tauasa.faux.model.Person first = Fx.call(() ->
                (org.tauasa.faux.model.Person) selectedTable().getItems().get(0));

        Fx.run(() -> row(0).fireEvent(click(2)));
        Stage dialog = awaitDialog();
        try {
            assertEquals("Person: " + first.name().fullName(), Fx.call(dialog::getTitle));
            assertEquals(javafx.stage.Modality.APPLICATION_MODAL, Fx.call(dialog::getModality));
            assertEquals(stage, Fx.call(dialog::getOwner));
            assertEquals(first.lastName(), field(dialog, "lastName").getText());
            assertEquals(String.valueOf(first.ageOn(java.time.LocalDate.now())), field(dialog, "age").getText());
            assertEquals(first.employer().domain(), field(dialog, "employerDomain").getText());
            assertEquals(first.dateOfBirth().toString(), field(dialog, "dateOfBirth").getText());
            TextField email = field(dialog, "email");
            assertFalse(Fx.call(email::isEditable), "the record can be edited");
            int fields = Fx.call(() -> dialog.getScene().getRoot().lookupAll(".text-field").size());
            // Every column but Employer, which is a link to the company.
            assertEquals(Columns.people(java.time.LocalDate.now()).size() - 1, fields, "a field is missing");
            assertEquals(first.employer().name(), Fx.call(() -> employerLink(dialog).getText()));
        } finally {
            Fx.run(dialog::close);
        }
    }

    @Test
    void doubleClickingACompanyOpensItInAModalDialog() throws Exception {
        selectTab(Kind.COMPANIES);
        generate("10", "4");
        org.tauasa.faux.model.Company second = Fx.call(() ->
                (org.tauasa.faux.model.Company) selectedTable().getItems().get(1));
        Fx.run(() -> row(1).fireEvent(click(2)));
        Stage dialog = awaitDialog();
        try {
            assertEquals("Company: " + second.name(), Fx.call(dialog::getTitle));
            assertEquals(second.domain(), field(dialog, "domain").getText());
            assertEquals(second.address().city(), field(dialog, "city").getText());
        } finally {
            Fx.run(dialog::close);
        }
    }

    /** The company dialog offers the counts up to max-count, starting on the first. */
    @Test
    void theCompanyDialogOffersCountsToGenerate() throws Exception {
        selectTab(Kind.COMPANIES);
        generate("10", "4");
        Fx.run(() -> row(0).fireEvent(click(2)));
        Stage dialog = awaitDialog();
        try {
            ComboBox<?> counts = Fx.call(() -> (ComboBox<?>) dialog.getScene().lookup("#hireCount"));
            assertEquals(java.util.List.of(10, 25, 50, 100, 250, 500, 1000),
                    Fx.call(() -> java.util.List.copyOf(counts.getItems())));
            assertEquals(10, Fx.call(counts::getValue));
            assertEquals("Generate", Fx.call(() -> ((Button) dialog.getScene().lookup("#hire")).getText()));
        } finally {
            Fx.run(dialog::close);
        }
    }

    /** Generate in the company dialog fills the People tab with people who all work there. */
    @Test
    @SuppressWarnings("unchecked")
    void theCompanyDialogGeneratesPeopleWhoWorkThere() throws Exception {
        selectTab(Kind.COMPANIES);
        generate("10", "4");
        org.tauasa.faux.model.Company company = Fx.call(() ->
                (org.tauasa.faux.model.Company) selectedTable().getItems().get(2));
        Fx.run(() -> row(2).fireEvent(click(2)));
        Stage dialog = awaitDialog();
        Fx.run(() -> {
            ((ComboBox<Integer>) dialog.getScene().lookup("#hireCount")).setValue(25);
            ((Button) dialog.getScene().lookup("#hire")).fire();
        });
        awaitDone();

        assertFalse(Fx.call(dialog::isShowing), "the company dialog stayed open");
        assertEquals("People", Fx.call(() -> node("#tabs", TabPane.class).getSelectionModel().getSelectedItem().getText()));
        java.util.List<org.tauasa.faux.model.Person> people = Fx.call(() -> selectedTable().getItems().stream()
                .map(p -> (org.tauasa.faux.model.Person) p).toList());
        assertEquals(25, people.size());
        for (org.tauasa.faux.model.Person person : people) {
            assertEquals(company, person.employer());
            assertTrue(person.email().endsWith("@" + company.domain()), person.email());
        }
        String seed = Fx.call(() -> seedField().getText());
        assertEquals("25 people at " + company.name() + ", seed " + seed, status());
        assertEquals(25, Fx.call(() -> count().getValue()));
        assertEquals(MainView.MIXED, Fx.call(() -> node("#region", ComboBox.class).getValue()));

        // The toolbar's Generate makes the same people, each with their own employer.
        Fx.run(() -> node("#generate", Button.class).fire());
        awaitDone();
        assertEquals("25 people, seed " + seed, status());
        java.util.List<org.tauasa.faux.model.Person> own = Fx.call(() -> selectedTable().getItems().stream()
                .map(p -> (org.tauasa.faux.model.Person) p).toList());
        assertEquals(people.stream().map(org.tauasa.faux.model.Person::name).toList(),
                own.stream().map(org.tauasa.faux.model.Person::name).toList());
    }

    /** A person's employer opens that company's dialog, whose Generate closes both and fills the People tab. */
    @Test
    @SuppressWarnings("unchecked")
    void aPersonsEmployerOpensTheCompanyDialog() throws Exception {
        selectTab(Kind.PEOPLE);
        generate("20", "4");
        org.tauasa.faux.model.Person first = Fx.call(() ->
                (org.tauasa.faux.model.Person) selectedTable().getItems().get(0));
        Fx.run(() -> row(0).fireEvent(click(2)));
        Stage personDialog = awaitDialog();
        Fx.run(() -> employerLink(personDialog).fire());
        Stage companyDialog = awaitDialogOwnedBy(personDialog);
        assertEquals("Company: " + first.employer().name(), Fx.call(companyDialog::getTitle));
        assertEquals(first.employer().domain(), field(companyDialog, "domain").getText());

        Fx.run(() -> {
            ((ComboBox<Integer>) companyDialog.getScene().lookup("#hireCount")).setValue(10);
            ((Button) companyDialog.getScene().lookup("#hire")).fire();
        });
        awaitDone();
        assertFalse(Fx.call(companyDialog::isShowing), "the company dialog stayed open");
        assertFalse(Fx.call(personDialog::isShowing), "the person dialog stayed open");
        assertEquals(10, rowsOnSelectedTab());
        assertTrue(status().startsWith("10 people at " + first.employer().name() + ", seed "), status());
    }

    /** Closing the employer's dialog leaves the person's open. */
    @Test
    void closingTheEmployersDialogLeavesThePersonsOpen() throws Exception {
        selectTab(Kind.PEOPLE);
        generate("10", "4");
        Fx.run(() -> row(0).fireEvent(click(2)));
        Stage personDialog = awaitDialog();
        try {
            Fx.run(() -> employerLink(personDialog).fire());
            Stage companyDialog = awaitDialogOwnedBy(personDialog);
            Fx.run(companyDialog::close);
            assertTrue(Fx.call(personDialog::isShowing), "the person dialog closed");
            assertEquals("10 people, seed 4", status());
        } finally {
            Fx.run(personDialog::close);
        }
    }

    @Test
    void namesAndSingleClicksOpenNothing() throws Exception {
        generate("10", "4");
        Fx.run(() -> row(0).fireEvent(click(2)));
        selectTab(Kind.PEOPLE);
        generate("10", "4");
        Fx.run(() -> row(0).fireEvent(click(1)));
        Thread.sleep(200);
        assertEquals(java.util.List.of(), Fx.call(this::otherWindows), "a dialog opened");
    }

    /** The table row showing the item at this index, laid out first so it exists. */
    private javafx.scene.control.TableRow<?> row(int index) {
        TableView<?> table = selectedTable();
        table.applyCss();
        table.layout();
        return table.lookupAll(".table-row-cell").stream()
                .map(n -> (javafx.scene.control.TableRow<?>) n)
                .filter(r -> r.getIndex() == index && !r.isEmpty())
                .findFirst().orElseThrow(() -> new AssertionError("no row " + index));
    }

    private java.util.List<Stage> otherWindows() {
        return javafx.stage.Window.getWindows().stream()
                .filter(w -> w instanceof Stage && w != stage && w.isShowing()
                        && ((Stage) w).getOwner() == stage)
                .map(w -> (Stage) w).toList();
    }

    private Stage awaitDialog() throws Exception {
        long deadline = System.nanoTime() + 5_000_000_000L;
        while (true) {
            java.util.List<Stage> open = Fx.call(this::otherWindows);
            if (open.size() == 1) {
                return open.get(0);
            }
            if (System.nanoTime() > deadline) {
                throw new AssertionError("expected one dialog, found " + open.size());
            }
            Thread.sleep(20);
        }
    }

    /** The person dialog's Employer link. Call on the FX thread. */
    private static javafx.scene.control.Hyperlink employerLink(Stage dialog) {
        return (javafx.scene.control.Hyperlink) dialog.getScene().getRoot().lookup("#record-employer");
    }

    private Stage awaitDialogOwnedBy(Stage owner) throws Exception {
        long deadline = System.nanoTime() + 5_000_000_000L;
        while (true) {
            java.util.List<Stage> open = Fx.call(() -> javafx.stage.Window.getWindows().stream()
                    .filter(w -> w instanceof Stage && w.isShowing() && ((Stage) w).getOwner() == owner)
                    .map(w -> (Stage) w).toList());
            if (open.size() == 1) {
                return open.get(0);
            }
            if (System.nanoTime() > deadline) {
                throw new AssertionError("expected one dialog over " + owner.getTitle() + ", found " + open.size());
            }
            Thread.sleep(20);
        }
    }

    private static TextField field(Stage dialog, String key) throws Exception {
        return Fx.call(() -> (TextField) dialog.getScene().getRoot().lookup("#record-" + key));
    }

    private static javafx.scene.input.MouseEvent click(int count) {
        return new javafx.scene.input.MouseEvent(javafx.scene.input.MouseEvent.MOUSE_CLICKED, 5, 5, 5, 5,
                javafx.scene.input.MouseButton.PRIMARY, count,
                false, false, false, false, true, false, false, true, false, false, null);
    }

    @SuppressWarnings("unchecked")
    private ComboBox<Integer> count() {
        return node("#count", ComboBox.class);
    }

    @SuppressWarnings("unchecked")
    private ComboBox<String> seedBox() {
        return node("#seed", ComboBox.class);
    }

    private TextField seedField() {
        return seedBox().getEditor();
    }

    private static javafx.scene.input.MouseEvent click() {
        return new javafx.scene.input.MouseEvent(javafx.scene.input.MouseEvent.MOUSE_CLICKED, 5, 5, 5, 5,
                javafx.scene.input.MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null);
    }

    /** The selected tab's table: its content, or inside it when the tab has a pager. */
    private TableView<?> selectedTable() {
        javafx.scene.Node content = node("#tabs", TabPane.class).getSelectionModel().getSelectedItem().getContent();
        return content instanceof TableView<?> table ? table : (TableView<?>) content.lookup(".table-view");
    }

    private static void restoreClipboard(String saved) throws Exception {
        Fx.run(() -> {
            javafx.scene.input.ClipboardContent content = new javafx.scene.input.ClipboardContent();
            content.putString(saved == null ? "" : saved);
            javafx.scene.input.Clipboard.getSystemClipboard().setContent(content);
        });
    }

    @Test
    void saveWritesTheSelectedTabInTheOrderShown(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws Exception {
        assertTrue(Fx.call(() -> menuItem("menuSave").isDisable()), "nothing to save yet");
        generate("30", "6");
        assertFalse(Fx.call(() -> menuItem("menuSave").isDisable()));

        java.nio.file.Path written = Fx.call(() -> view.save(dir.resolve("names"), ExportFormat.CSV));
        assertEquals(dir.resolve("names.csv"), written);
        assertTrue(status().startsWith("Saved 30 names to names.csv"), status());

        java.util.List<String> lines = java.nio.file.Files.readAllLines(written);
        assertEquals("First name,Last name,Native name", lines.get(0));
        assertEquals(31, lines.size());
        java.util.List<String> lastNames = lines.subList(1, lines.size()).stream()
                .map(l -> l.split(",", -1)[1]).toList();
        assertEquals(lastNames.stream().sorted(String.CASE_INSENSITIVE_ORDER).toList(), lastNames,
                "saved in the table's last-name order");

        java.nio.file.Path json = Fx.call(() -> view.save(dir.resolve("names.json"), ExportFormat.CSV));
        java.util.List<?> rows = com.jayway.jsonpath.JsonPath.read(json.toFile(), "$");
        assertEquals(30, rows.size());
    }

    @Test
    void aZippedSaveHoldsTheSameFileAndTheDataCredit(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws Exception {
        generate("30", "6");
        java.nio.file.Path bare = Fx.call(() -> view.save(dir.resolve("names.csv"), ExportFormat.CSV));
        java.nio.file.Path zipped = Fx.call(() -> view.save(dir.resolve("names"),
                new ExportFormat.SaveType(ExportFormat.CSV, true)));
        assertEquals(dir.resolve("names.csv.zip"), zipped);
        assertTrue(status().startsWith("Saved 30 names to names.csv.zip as CSV, zipped"), status());

        try (java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(
                java.nio.file.Files.newInputStream(zipped))) {
            assertEquals("names.csv", zip.getNextEntry().getName());
            org.junit.jupiter.api.Assertions.assertArrayEquals(java.nio.file.Files.readAllBytes(bare),
                    zip.readAllBytes(), "the same bytes as the bare file");
            assertEquals(Exporter.NOTICE_NAME, zip.getNextEntry().getName());
            org.junit.jupiter.api.Assertions.assertArrayEquals(
                    java.nio.file.Files.readAllBytes(java.nio.file.Path.of("NOTICE")), zip.readAllBytes(),
                    "the repo's NOTICE");
            assertEquals(null, zip.getNextEntry(), "the file and the credit, nothing else");
        }
        String notice = new String(Exporter.NOTICE, java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(notice.contains("GeoNames") && notice.contains("one postal code per street"), notice);
    }

    @Test
    void theSaveDialogSuggestsTheTabNowAndTheLastTypeSaved(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws Exception {
        generate("3", "6");
        String before = java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmm")
                .format(java.time.LocalDateTime.now());
        String first = Fx.call(() -> view.suggestedName());
        String after = java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmm")
                .format(java.time.LocalDateTime.now());
        assertTrue(first.equals("names-" + before + ".csv.zip") || first.equals("names-" + after + ".csv.zip"),
                "the tab, this minute, zipped CSV: " + first);

        Fx.call(() -> view.save(dir.resolve("names"), new ExportFormat.SaveType(ExportFormat.PIPE, true)));
        assertTrue(Fx.call(() -> view.suggestedName()).endsWith(".txt.zip"), "starts on the type saved last");
        Fx.call(() -> view.save(dir.resolve("names.json"), ExportFormat.CSV));
        assertTrue(Fx.call(() -> view.suggestedName()).matches("names-\\d{12}\\.json"), "bare JSON, as the name chose");
    }

    @Test
    void aSaveThatFailsSaysSo(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        generate("3", "6");
        java.nio.file.Path missing = dir.resolve("no-such-folder").resolve("names.csv");
        assertEquals(null, Fx.call(() -> view.save(missing, ExportFormat.CSV)));
        assertTrue(status().startsWith("Couldn't save names.csv"), status());
    }

    private MenuItem menuItem(String id) {
        return node("#menuBar", MenuBar.class).getMenus().stream()
                .flatMap(m -> items(m).stream())
                .filter(i -> id.equals(i.getId())).findFirst().orElseThrow(() -> new AssertionError("no " + id));
    }

    /** A menu's items, and its submenus' items, all the way down. */
    private static java.util.List<MenuItem> items(Menu menu) {
        java.util.List<MenuItem> all = new java.util.ArrayList<>();
        for (MenuItem item : menu.getItems()) {
            all.add(item);
            if (item instanceof Menu sub) {
                all.addAll(items(sub));
            }
        }
        return all;
    }

    @Test
    void viewEndsWithAppearanceAndHelpHasAbout() throws Exception {
        java.util.List<String> view = Fx.call(() -> node("#menuBar", MenuBar.class).getMenus().get(2).getItems()
                .stream().map(i -> i.getText() == null ? "---" : i.getText()).toList());
        assertEquals(java.util.List.of("People", "Companies", "Venues", "Names", "---", "Appearance"), view);
        java.util.List<String> help = Fx.call(() -> node("#menuBar", MenuBar.class).getMenus().get(3).getItems()
                .stream().map(MenuItem::getText).toList());
        assertEquals(java.util.List.of("About faux-person-fx"), help);
        java.util.List<String> choices = Fx.call(() -> ((Menu) menuItem("menuAppearance")).getItems().stream()
                .map(MenuItem::getText).toList());
        assertEquals(java.util.List.of("Light", "Dark", "System"), choices);
        assertTrue(Fx.call(() -> ((RadioMenuItem) menuItem("menuAppearanceSystem")).isSelected()),
                "System should be the starting choice");
    }

    @Test
    void lightAndDarkSwitchTheWholeWindow() throws Exception {
        assertFalse(Fx.call(view::showsDark), "opened dark with the OS light");
        Fx.run(() -> menuItem("menuAppearanceDark").fire());
        assertTrue(Fx.call(view::showsDark));
        assertTrue(Fx.call(() -> ((RadioMenuItem) menuItem("menuAppearanceDark")).isSelected()));
        Fx.run(() -> menuItem("menuAppearanceLight").fire());
        assertFalse(Fx.call(view::showsDark));
        assertFalse(Fx.call(() -> ((RadioMenuItem) menuItem("menuAppearanceDark")).isSelected()));
    }

    @Test
    void systemFollowsTheOs() throws Exception {
        Fx.run(() -> menuItem("menuAppearanceLight").fire());
        osDark.set(true);
        Fx.run(() -> menuItem("menuAppearanceSystem").fire());
        awaitDark(true);

        // Choosing System again asks the OS again, rather than reusing the last answer.
        osDark.set(false);
        Fx.run(() -> menuItem("menuAppearanceSystem").fire());
        awaitDark(false);

        // Light and Dark ignore the OS.
        osDark.set(true);
        Fx.run(() -> menuItem("menuAppearanceLight").fire());
        Thread.sleep(200);
        assertFalse(Fx.call(view::showsDark), "Light followed the OS");
    }

    @Test
    void theAboutDialogFollowsTheAppearance() throws Exception {
        Fx.run(() -> menuItem("menuAppearanceDark").fire());
        boolean dark = Fx.call(() -> AboutDialog.create(stage, new About("1", "2"), url -> { })
                .getDialogPane().getScene().getStylesheets().contains(Appearance.DARK_STYLESHEET));
        assertTrue(dark, "About stayed light in a dark window");
    }

    @Test
    void theAppearanceIsKeptForTheNextSession(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws Exception {
        FauxFxProperties properties = new FauxFxProperties(100, 1000, "", dir.resolve("appearance.txt").toString());
        Stage first = openWith(properties);
        Fx.run(() -> ((RadioMenuItem) appearanceItem(first, "Dark")).fire());
        Fx.run(first::close);

        Stage second = openWith(properties);
        try {
            assertTrue(Fx.call(() -> second.getScene().getStylesheets().contains(Appearance.DARK_STYLESHEET)),
                    "the next session opened light");
            assertTrue(Fx.call(() -> ((RadioMenuItem) appearanceItem(second, "Dark")).isSelected()));
        } finally {
            Fx.run(second::close);
        }
    }

    private static MenuItem appearanceItem(Stage window, String label) {
        MenuBar bar = (MenuBar) window.getScene().lookup("#menuBar");
        return items(bar.getMenus().get(2)).stream()
                .filter(i -> ("menuAppearance" + label).equals(i.getId())).findFirst().orElseThrow();
    }

    private void awaitDark(boolean expected) throws Exception {
        long deadline = System.nanoTime() + 5_000_000_000L;
        while (Fx.call(view::showsDark) != expected) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("never became " + (expected ? "dark" : "light"));
            }
            Thread.sleep(20);
        }
    }

    private void generate(String count, String seed) throws Exception {
        typeAndGenerate(count, seed);
        awaitDone();
    }

    private void typeAndGenerate(String count, String seed) throws Exception {
        Fx.run(() -> {
            count().setValue(Integer.valueOf(count));
            seedField().setText(seed);
            node("#generate", Button.class).fire();
        });
    }

    private void awaitDone() throws Exception {
        long deadline = System.nanoTime() + 10_000_000_000L;
        while (status().startsWith("Generating")) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("still generating");
            }
            Thread.sleep(20);
        }
    }

    /** Selects the tab for a kind, wherever it sits in the tab row. */
    private void selectTab(Kind kind) throws Exception {
        Fx.run(() -> {
            TabPane tabs = node("#tabs", TabPane.class);
            tabs.getTabs().stream().filter(t -> t.getUserData() == kind).findFirst()
                    .ifPresent(t -> tabs.getSelectionModel().select(t));
        });
        // The Companies tab loads its list when first shown.
        awaitDone();
    }

    private String status() throws Exception {
        return Fx.call(() -> node("#status", Label.class).getText());
    }

    private int rowsOnSelectedTab() throws Exception {
        return Fx.call(() -> selectedTable().getItems().size());
    }

    private <N> N node(String id, Class<N> type) {
        return type.cast(scene.lookup(id));
    }

    private static KeyEvent enter() {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "\r", "", KeyCode.ENTER, false, false, false, false);
    }
}
