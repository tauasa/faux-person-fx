package org.tauasa.faux.app;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

class CountChoicesTest {

    @Test
    void choicesStopAtMaxCount() {
        assertEquals(CountChoices.ALL, CountChoices.upTo(10000));
        assertEquals(List.of(10, 25, 50, 100, 250, 500, 1000), CountChoices.upTo(1000));
        assertEquals(List.of(10, 25), CountChoices.upTo(30));
    }

    @Test
    void aMaxCountUnderEveryChoiceIsTheOnlyOne() {
        assertEquals(List.of(5), CountChoices.upTo(5));
    }

    @Test
    void anExtraCountIsAddedInOrderOnce() {
        assertEquals(List.of(10, 12, 25), CountChoices.with(30, 12));
        assertEquals(List.of(10, 25), CountChoices.with(30, 25));
    }

    @Test
    void labelsGroupThousands() {
        assertEquals("10", CountChoices.label(10));
        assertEquals("2,500", CountChoices.label(2500));
    }
}
