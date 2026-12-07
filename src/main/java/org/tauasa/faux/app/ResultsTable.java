package org.tauasa.faux.app;

import java.io.IOException;
import java.io.Writer;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.ListChangeListener;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

/**
 * A {@link TableView} built from {@link Column}s. Every column sorts, and the
 * table opens sorted ascending by the column named, or in the rows' own order
 * when none is.
 *
 * <p>A paged table shows a page of the rows at a time, with a pager below
 * ({@link #node()}). It sorts every row, not just the page, so page 1 is the
 * first rows in that order, and saving writes every row.
 *
 * @param <T> the row type
 */
final class ResultsTable<T> {

    /** The rows-per-page choices, as faux-person-web's. */
    static final List<Integer> PAGE_SIZES = List.of(25, 50, 100, 250);
    /** The rows per page a paged table opens with. */
    static final int DEFAULT_PAGE_SIZE = 100;

    private final ObservableList<T> rows = FXCollections.observableArrayList();
    /** Every row, in the table's sort order. */
    private final SortedList<T> sorted = new SortedList<>(rows);
    private final TableView<T> view = new TableView<>();
    private final List<Column<T>> columns;
    private final boolean paged;
    /** A paged table's shown page. */
    private final ObservableList<T> pageRows = FXCollections.observableArrayList();
    private int page;
    private int pageSize = DEFAULT_PAGE_SIZE;
    private Node node;
    private Label pageLabel;
    private Button first;
    private Button previous;
    private Button next;
    private Button last;

    ResultsTable(List<Column<T>> columns, String sortFirstBy) {
        this(columns, sortFirstBy, false);
    }

    /**
     * @param sortFirstBy the column it opens sorted by, or {@code null} for the rows' own order
     * @param paged       whether it shows a page at a time
     */
    ResultsTable(List<Column<T>> columns, String sortFirstBy, boolean paged) {
        this.paged = paged;
        this.columns = List.copyOf(columns);
        view.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        TableColumn<T, Object> sortColumn = null;
        for (Column<T> column : columns) {
            TableColumn<T, Object> tc = new TableColumn<>(column.title());
            tc.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(column.valueOf(cell.getValue())));
            tc.setComparator(Column.VALUE_ORDER);
            tc.setSortable(true);
            if (column.title().equals(Columns.NATIVE_NAME)) {
                tc.setCellFactory(c -> new NativeNameCell<>());
            }
            if (column.title().equals(Columns.AGE)) {
                // A column's style reaches its cells, so every age sits in the middle.
                tc.setStyle("-fx-alignment: CENTER;");
            }
            view.getColumns().add(tc);
            if (column.title().equals(sortFirstBy)) {
                sortColumn = tc;
            }
        }
        if (sortColumn == null && sortFirstBy != null) {
            throw new IllegalArgumentException("no column titled " + sortFirstBy);
        }

        // The table sorts this view of the rows, never the rows themselves.
        sorted.comparatorProperty().bind(view.comparatorProperty());
        if (paged) {
            view.setItems(pageRows);
            // Every row is sorted above, so the table mustn't sort the page on its own.
            view.setSortPolicy(t -> true);
            // A new sort starts on page 1. The sorted rows may already have shown the old page, so show it again.
            view.comparatorProperty().addListener((obs, was, now) -> {
                page = 0;
                showPage();
            });
            sorted.addListener((ListChangeListener<T>) c -> showPage());
        } else {
            view.setItems(sorted);
        }

        if (sortColumn != null) {
            sortColumn.setSortType(TableColumn.SortType.ASCENDING);
            view.getSortOrder().add(sortColumn);
        }
        view.setPlaceholder(new Label("Nothing yet. Press Generate."));
    }

    /** What the table's tab shows: the table, and below it the pager when it's paged. */
    Node node() {
        if (node == null) {
            node = paged ? withPager() : view;
        }
        return node;
    }

    private Node withPager() {
        first = pagerButton("firstPage", "\u00ab First", () -> page = 0);
        previous = pagerButton("previousPage", "\u2039 Previous", () -> page--);
        next = pagerButton("nextPage", "Next \u203a", () -> page++);
        last = pagerButton("lastPage", "Last \u00bb", () -> page = pages() - 1);
        pageLabel = new Label();
        pageLabel.setId("pageLabel");

        ComboBox<Integer> sizes = new ComboBox<>(FXCollections.observableArrayList(PAGE_SIZES));
        sizes.setId("pageSize");
        sizes.setValue(pageSize);
        sizes.valueProperty().addListener((obs, was, now) -> {
            if (now != null) {
                setPageSize(now);
            }
        });
        Label sizesLabel = new Label("Rows per page");
        sizesLabel.setLabelFor(sizes);

        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox pager = new HBox(8, sizesLabel, sizes, gap, first, previous, pageLabel, next, last);
        pager.setAlignment(Pos.CENTER_LEFT);
        pager.setPadding(new Insets(6, 8, 6, 8));
        BorderPane pane = new BorderPane(view);
        pane.setBottom(pager);
        showPage();
        return pane;
    }

    private Button pagerButton(String id, String text, Runnable move) {
        Button button = new Button(text);
        button.setId(id);
        button.setOnAction(e -> {
            move.run();
            showPage();
        });
        return button;
    }

    /** Shows the current page, kept in range, and updates the pager. */
    private void showPage() {
        if (!paged) {
            return;
        }
        page = Math.max(0, Math.min(page, pages() - 1));
        int from = Math.min(page * pageSize, sorted.size());
        int to = Math.min(from + pageSize, sorted.size());
        pageRows.setAll(sorted.subList(from, to));
        if (pageLabel != null) {
            pageLabel.setText("Page " + (page + 1) + " of " + pages());
            first.setDisable(page == 0);
            previous.setDisable(page == 0);
            next.setDisable(page >= pages() - 1);
            last.setDisable(page >= pages() - 1);
        }
    }

    /** The shown page, from 0. Always 0 for a table that isn't paged. */
    int page() {
        return paged ? page : 0;
    }

    /** How many pages the rows fill, at least 1. Always 1 for a table that isn't paged. */
    int pages() {
        return paged ? Math.max(1, (sorted.size() + pageSize - 1) / pageSize) : 1;
    }

    /** Shows {@code size} rows a page, from page 1. */
    void setPageSize(int size) {
        if (size < 1) {
            throw new IllegalArgumentException("page size must be 1 or more: " + size);
        }
        pageSize = size;
        page = 0;
        showPage();
    }

    /** Shows the page, from 0, kept in range. */
    void showPage(int index) {
        page = index;
        showPage();
    }

    /** The text shown when there are no rows. */
    void setPlaceholder(String text) {
        view.setPlaceholder(new Label(text));
    }

    /**
     * What a double-click on a row does, given the row. Double-clicking an
     * empty line below the rows, or with another button, does nothing.
     */
    void setOnRowOpen(Consumer<T> open) {
        view.setRowFactory(table -> {
            TableRow<T> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2 && !row.isEmpty()) {
                    open.accept(row.getItem());
                }
            });
            return row;
        });
    }

    List<Column<T>> columns() {
        return columns;
    }

    TableView<T> view() {
        return view;
    }

    void setRows(List<T> newRows) {
        page = 0;
        rows.setAll(newRows);
        showPage();
    }

    void clear() {
        page = 0;
        rows.clear();
        showPage();
    }

    int size() {
        return rows.size();
    }

    /** Every row, on every page, in the order the table shows them, written as {@code format}. */
    void export(ExportFormat format, Writer out) throws IOException {
        Exporter.write(columns, List.copyOf(sorted), format, out);
    }

    void selectAll() {
        view.getSelectionModel().selectAll();
    }

    boolean hasSelection() {
        return !view.getSelectionModel().isEmpty();
    }

    /**
     * The selected rows, in the order the table shows them, as tab-separated
     * text with a header line: what a spreadsheet pastes as columns. Empty
     * when nothing is selected.
     */
    String selectedAsTsv() {
        List<Integer> indices = new ArrayList<>(view.getSelectionModel().getSelectedIndices());
        if (indices.isEmpty()) {
            return "";
        }
        indices.sort(null);
        StringBuilder out = new StringBuilder();
        out.append(columns.stream().map(c -> cell(c.title())).collect(Collectors.joining("\t"))).append('\n');
        for (int i : indices) {
            T row = view.getItems().get(i);
            out.append(columns.stream().map(c -> cell(String.valueOf(c.valueOf(row))))
                    .collect(Collectors.joining("\t"))).append('\n');
        }
        return out.toString();
    }

    /** A tab or line break inside a value would split it into two cells. */
    private static String cell(String text) {
        return text.replaceAll("[\\t\\r\\n]", " ");
    }
}
