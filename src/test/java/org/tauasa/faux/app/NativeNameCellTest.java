package org.tauasa.faux.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;

import javafx.geometry.NodeOrientation;
import javafx.geometry.Pos;
import javafx.scene.control.TableColumn;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.tauasa.faux.model.Person;
import org.tauasa.faux.model.Region;

/** Native names in a right-to-left script sit on the right of their cell. Needs a display. */
class NativeNameCellTest {

    @BeforeAll
    static void startToolkit() throws InterruptedException {
        Fx.start();
    }

    @ParameterizedTest
    @ValueSource(strings = {"דוד כהן", "محمد علی", "علی رضایی", "  שרה", "1 דוד"})
    void hebrewArabicAndPersianReadRightToLeft(String name) {
        assertTrue(NativeNameCell.isRightToLeft(name), name);
    }

    @ParameterizedTest
    @ValueSource(strings = {"전영민", "山田太郎", "Иван Петров", "Γιώργος", "", "  ", "123"})
    void otherScriptsAndBlanksReadLeftToRight(String name) {
        assertFalse(NativeNameCell.isRightToLeft(name), name);
    }

    @Test
    void aRightToLeftNameIsLaidOutRightToLeftAndOthersLeftToRight() throws Exception {
        // CENTER_LEFT is the leading edge: the right, in a right-to-left cell.
        assertEquals(List.of(NodeOrientation.RIGHT_TO_LEFT, NodeOrientation.LEFT_TO_RIGHT, NodeOrientation.LEFT_TO_RIGHT),
                Fx.call(() -> {
                    NativeNameCell<Object> cell = new NativeNameCell<>();
                    cell.show("דוד כהן");
                    NodeOrientation hebrew = cell.getEffectiveNodeOrientation();
                    assertEquals(Pos.CENTER_LEFT, cell.getAlignment());
                    cell.show("전영민");
                    NodeOrientation korean = cell.getEffectiveNodeOrientation();
                    cell.show(null);
                    return List.of(hebrew, korean, cell.getEffectiveNodeOrientation());
                }));
    }

    @Test
    void theNativeNameColumnUsesItAndNoOtherColumnDoes() throws Exception {
        List<String> uses = Fx.call(() -> {
            ResultsTable<Person> table = new ResultsTable<>(Columns.people(LocalDate.of(2026, 11, 28)),
                    Columns.defaultSort(Kind.PEOPLE));
            return table.view().getColumns().stream()
                    .filter(c -> cast(c).getCellFactory().call(cast(c)) instanceof NativeNameCell)
                    .map(TableColumn::getText).toList();
        });
        assertEquals(List.of(Columns.NATIVE_NAME), uses);
    }

    @Test
    void generatedHebrewNamesAreRightToLeft() {
        // The data, not just the rule: faux-person's Israeli names come in Hebrew.
        List<String> names = new FauxService(new FauxFxProperties(100, 1000))
                .people(new GenerateRequest(200, Region.HEB, 7L, false)).rows().stream()
                .map(p -> Columns.nativeName(p.name())).filter(n -> !n.isEmpty()).toList();
        assertFalse(names.isEmpty(), "the seed should give some Hebrew names");
        assertTrue(names.stream().allMatch(NativeNameCell::isRightToLeft), names.toString());
    }

    @SuppressWarnings("unchecked")
    private static TableColumn<Person, Object> cast(TableColumn<Person, ?> c) {
        return (TableColumn<Person, Object>) c;
    }
}
