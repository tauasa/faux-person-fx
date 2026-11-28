package org.tauasa.faux.app;

import javafx.geometry.NodeOrientation;
import javafx.geometry.Pos;
import javafx.scene.control.TableCell;

/**
 * A Native name cell. A name in a right-to-left script (Hebrew, Arabic,
 * Persian) sits on the right of the cell, as faux-person-web's {@code dir="auto"}
 * puts it; any other sits on the left, as every other cell does.
 *
 * @param <T> the row type
 */
final class NativeNameCell<T> extends TableCell<T, Object> {

    NativeNameCell() {
        getStyleClass().add("native-name");
    }

    @Override
    protected void updateItem(Object item, boolean empty) {
        super.updateItem(item, empty);
        show(empty || item == null ? null : item.toString());
    }

    /**
     * Shows {@code text}, laid out in its direction. A right-to-left cell
     * mirrors {@code CENTER_LEFT} to the right, and when the name is too long
     * for the column it keeps the name's start and puts the ellipsis at its
     * end, on the left. Right-aligning a left-to-right cell instead cut off
     * the name's first letter.
     */
    void show(String text) {
        setText(text);
        setAlignment(Pos.CENTER_LEFT);
        setNodeOrientation(isRightToLeft(text) ? NodeOrientation.RIGHT_TO_LEFT : NodeOrientation.LEFT_TO_RIGHT);
    }

    /**
     * Whether text reads right to left: its first strongly directional
     * character is, as the Unicode bidirectional algorithm (and a browser's
     * {@code dir="auto"}) decides. Empty text, or text of digits and spaces
     * only, reads left to right.
     */
    static boolean isRightToLeft(String text) {
        if (text == null) {
            return false;
        }
        for (int i = 0; i < text.length(); ) {
            int c = text.codePointAt(i);
            switch (Character.getDirectionality(c)) {
                case Character.DIRECTIONALITY_RIGHT_TO_LEFT,
                     Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC,
                     Character.DIRECTIONALITY_RIGHT_TO_LEFT_EMBEDDING,
                     Character.DIRECTIONALITY_RIGHT_TO_LEFT_OVERRIDE,
                     Character.DIRECTIONALITY_RIGHT_TO_LEFT_ISOLATE -> {
                    return true;
                }
                case Character.DIRECTIONALITY_LEFT_TO_RIGHT,
                     Character.DIRECTIONALITY_LEFT_TO_RIGHT_EMBEDDING,
                     Character.DIRECTIONALITY_LEFT_TO_RIGHT_OVERRIDE,
                     Character.DIRECTIONALITY_LEFT_TO_RIGHT_ISOLATE -> {
                    return false;
                }
                default -> i += Character.charCount(c);
            }
        }
        return false;
    }
}
