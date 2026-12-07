package org.tauasa.faux.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.tauasa.faux.model.Company;
import org.tauasa.faux.model.Person;

/**
 * The real JavaFX table, on the FX thread: it opens sorted by the default
 * column, and re-sorts when the sort column changes. Needs a display (CI runs
 * it under xvfb).
 */
class ResultsTableTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 21);
    private final FauxService service = new FauxService(new FauxFxProperties(100, 1000));

    @BeforeAll
    static void startToolkit() throws InterruptedException {
        Fx.start();
    }

    @Test
    void peopleOpenSortedByLastName() throws Exception {
        List<Person> people = service.people(new GenerateRequest(200, null, 21L, false)).rows();
        List<Person> shown = Fx.call(() -> {
            ResultsTable<Person> table = new ResultsTable<>(Columns.people(TODAY), Columns.defaultSort(Kind.PEOPLE));
            table.setRows(people);
            return new ArrayList<>(table.view().getItems());
        });

        List<Person> expected = new ArrayList<>(people);
        expected.sort(column(Columns.people(TODAY), "Last name").comparator());
        assertEquals(expected, shown);
    }

    /** Age is centered in its cells; the other columns keep the default alignment. */
    @Test
    void ageIsCentered() throws Exception {
        List<Person> people = service.people(new GenerateRequest(5, null, 21L, false)).rows();
        List<javafx.geometry.Pos> alignments = Fx.call(() -> {
            ResultsTable<Person> table = new ResultsTable<>(Columns.people(TODAY), Columns.defaultSort(Kind.PEOPLE));
            table.setRows(people);
            javafx.stage.Stage stage = new javafx.stage.Stage();
            stage.setScene(new javafx.scene.Scene(table.view(), 2400, 400));
            stage.show();
            table.view().applyCss();
            table.view().layout();
            List<javafx.geometry.Pos> found = new ArrayList<>();
            for (String title : List.of(Columns.AGE, "Email")) {
                found.add(table.view().lookupAll(".table-cell").stream()
                        .map(n -> (javafx.scene.control.TableCell<?, ?>) n)
                        .filter(c -> c.getTableColumn().getText().equals(title) && !c.isEmpty())
                        .findFirst().orElseThrow().getAlignment());
            }
            stage.close();
            return found;
        });
        assertEquals(javafx.geometry.Pos.CENTER, alignments.get(0));
        assertEquals(javafx.geometry.Pos.CENTER_LEFT, alignments.get(1));
    }

    /** Companies open in their seed's order, a page at a time: page 1 is the first 100. */
    @Test
    void companiesOpenInTheirOwnOrderAPageAtATime() throws Exception {
        List<Company> companies = service.companies(new GenerateRequest(1, null, 21L, false)).rows();
        List<Object> shown = Fx.call(() -> {
            ResultsTable<Company> table = new ResultsTable<>(Columns.companies(), Columns.defaultSort(Kind.COMPANIES), true);
            table.node();
            table.setRows(companies);
            List<Company> first = new ArrayList<>(table.view().getItems());
            table.showPage(2);
            List<Company> third = new ArrayList<>(table.view().getItems());
            table.showPage(1_000_000);
            int lastPage = table.page();
            return List.of(first, third, lastPage, table.pages(), table.size());
        });
        assertEquals(companies.subList(0, 100), shown.get(0));
        assertEquals(companies.subList(200, 300), shown.get(1));
        int pages = (companies.size() + 99) / 100;
        assertEquals(pages, shown.get(3));
        assertEquals(pages - 1, shown.get(2), "a page past the end isn't kept in range");
        assertEquals(companies.size(), shown.get(4));
    }

    /** Sorting a paged table sorts every row, not just the page, and goes back to page 1. */
    @Test
    void sortingAPagedTableSortsEveryRow() throws Exception {
        List<Company> companies = service.companies(new GenerateRequest(1, null, 21L, false)).rows();
        List<Column<Company>> columns = Columns.companies();
        List<Object> shown = Fx.call(() -> {
            ResultsTable<Company> table = new ResultsTable<>(columns, null, true);
            table.node();
            table.setRows(companies);
            table.showPage(3);
            TableColumn<Company, ?> name = table.view().getColumns().get(0);
            table.view().getSortOrder().setAll(name);
            List<Company> firstPage = new ArrayList<>(table.view().getItems());
            int page = table.page();
            java.io.StringWriter out = new java.io.StringWriter();
            try {
                table.export(ExportFormat.PIPE, out);
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            return List.of(firstPage, page, out.toString().lines().count());
        });
        List<Company> expected = new ArrayList<>(companies);
        expected.sort(column(columns, "Name").comparator());
        assertEquals(expected.subList(0, 100), shown.get(0));
        assertEquals(0, shown.get(1));
        assertEquals((long) companies.size() + 1, shown.get(2), "saving wrote only a page");
    }

    /** First, Previous, Next and Last move the page, and are disabled where they can't. */
    @Test
    void thePagerButtonsMoveThePage() throws Exception {
        List<Company> companies = service.companies(new GenerateRequest(1, null, 21L, false)).rows();
        List<Object> seen = Fx.call(() -> {
            ResultsTable<Company> table = new ResultsTable<>(Columns.companies(), null, true);
            javafx.scene.Parent node = (javafx.scene.Parent) table.node();
            table.setRows(companies);
            java.util.function.Function<String, javafx.scene.control.Button> button =
                    id -> (javafx.scene.control.Button) node.lookup("#" + id);
            String label = "#pageLabel";
            List<Object> out = new ArrayList<>();
            out.add(button.apply("firstPage").isDisabled() && button.apply("previousPage").isDisabled());
            button.apply("nextPage").fire();
            button.apply("nextPage").fire();
            out.add(table.page());
            out.add(table.view().getItems().get(0));
            button.apply("previousPage").fire();
            out.add(table.page());
            button.apply("lastPage").fire();
            out.add(table.page());
            out.add(button.apply("nextPage").isDisabled() && button.apply("lastPage").isDisabled());
            out.add(((javafx.scene.control.Label) node.lookup(label)).getText());
            button.apply("firstPage").fire();
            out.add(table.page());
            return out;
        });
        int pages = (companies.size() + 99) / 100;
        assertEquals(true, seen.get(0), "First and Previous are enabled on page 1");
        assertEquals(2, seen.get(1));
        assertEquals(companies.get(200), seen.get(2));
        assertEquals(1, seen.get(3));
        assertEquals(pages - 1, seen.get(4));
        assertEquals(true, seen.get(5), "Next and Last are enabled on the last page");
        assertEquals("Page " + pages + " of " + pages, seen.get(6));
        assertEquals(0, seen.get(7));
    }

    /** Rows per page offers faux-person-web's sizes, and a new size starts on page 1. */
    @Test
    void rowsPerPageChangesThePage() throws Exception {
        List<Company> companies = service.companies(new GenerateRequest(1, null, 21L, false)).rows();
        List<Object> shown = Fx.call(() -> {
            ResultsTable<Company> table = new ResultsTable<>(Columns.companies(), null, true);
            javafx.scene.Parent node = (javafx.scene.Parent) table.node();
            table.setRows(companies);
            table.showPage(4);
            @SuppressWarnings("unchecked")
            javafx.scene.control.ComboBox<Integer> sizes =
                    (javafx.scene.control.ComboBox<Integer>) node.lookup("#pageSize");
            List<Integer> choices = List.copyOf(sizes.getItems());
            sizes.setValue(25);
            String label = ((javafx.scene.control.Label) node.lookup("#pageLabel")).getText();
            return List.of(choices, table.view().getItems().size(), label);
        });
        assertEquals(List.of(25, 50, 100, 250), shown.get(0));
        assertEquals(25, shown.get(1));
        assertEquals("Page 1 of " + ((companies.size() + 24) / 25), shown.get(2));
    }

    @Test
    void choosingAnotherColumnResorts() throws Exception {
        List<Person> people = service.people(new GenerateRequest(200, null, 22L, false)).rows();
        List<Column<Person>> columns = Columns.people(TODAY);
        List<Person> byAgeDescending = Fx.call(() -> {
            ResultsTable<Person> table = new ResultsTable<>(columns, Columns.defaultSort(Kind.PEOPLE));
            table.setRows(people);
            TableView<Person> view = table.view();
            TableColumn<Person, ?> age = view.getColumns().stream()
                    .filter(c -> c.getText().equals("Age")).findFirst().orElseThrow();
            age.setSortType(TableColumn.SortType.DESCENDING);
            view.getSortOrder().setAll(List.of(age));
            return new ArrayList<>(view.getItems());
        });

        Column<Person> age = column(columns, "Age");
        for (int i = 1; i < byAgeDescending.size(); i++) {
            int before = (Integer) age.valueOf(byAgeDescending.get(i - 1));
            int after = (Integer) age.valueOf(byAgeDescending.get(i));
            assertTrue(before >= after, "ages out of order at " + i + ": " + before + " then " + after);
        }
        assertEquals(people.size(), byAgeDescending.size());
    }

    @Test
    void clearEmptiesTheTable() throws Exception {
        List<Person> people = service.people(new GenerateRequest(10, null, 23L, false)).rows();
        int size = Fx.call(() -> {
            ResultsTable<Person> table = new ResultsTable<>(Columns.people(TODAY), Columns.defaultSort(Kind.PEOPLE));
            table.setRows(people);
            table.clear();
            return table.view().getItems().size();
        });
        assertEquals(0, size);
    }

    @Test
    void copiesSelectedRowsAsTabSeparatedTextInShownOrder() throws Exception {
        List<org.tauasa.faux.model.Name> names = List.of(
                new org.tauasa.faux.model.Name("Ana", "Zed"),
                new org.tauasa.faux.model.Name("Bo\tb", "Avery"),
                new org.tauasa.faux.model.Name("Cy", "Moss"));
        String[] copied = Fx.call(() -> {
            ResultsTable<org.tauasa.faux.model.Name> table =
                    new ResultsTable<>(Columns.names(), Columns.defaultSort(Kind.NAMES));
            table.setRows(names);
            String none = table.selectedAsTsv();
            table.view().getSelectionModel().select(2); // Zed, last by last name
            table.view().getSelectionModel().select(0); // Avery, first
            return new String[] {none, table.selectedAsTsv()};
        });
        assertEquals("", copied[0]);
        assertEquals("First name\tLast name\tNative name\nBo b\tAvery\t\nAna\tZed\t\n", copied[1]);
    }

    private static <T> Column<T> column(List<Column<T>> columns, String title) {
        return columns.stream().filter(c -> c.title().equals(title)).findFirst().orElseThrow();
    }
}
