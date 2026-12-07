package org.tauasa.faux.app;

import java.util.List;
import java.util.TreeSet;

/**
 * The counts the Count menu and the company dialog offer: the same ones
 * faux-person-web's company dialog does, up to {@code max-count}.
 */
final class CountChoices {

    /** Every choice, before {@code max-count} cuts the list short. */
    static final List<Integer> ALL = List.of(10, 25, 50, 100, 250, 500, 1000, 2500, 5000);

    private CountChoices() {
    }

    /** {@link #ALL} up to {@code maxCount}, or just {@code maxCount} when it's under all of them. */
    static List<Integer> upTo(int maxCount) {
        List<Integer> counts = ALL.stream().filter(c -> c <= maxCount).toList();
        return counts.isEmpty() ? List.of(maxCount) : counts;
    }

    /**
     * {@link #upTo(int)} with {@code extra} added in order, so a count the list
     * doesn't have, such as the default or one from the seed history, can still
     * be shown and chosen.
     */
    static List<Integer> with(int maxCount, int extra) {
        TreeSet<Integer> counts = new TreeSet<>(upTo(maxCount));
        counts.add(extra);
        return List.copyOf(counts);
    }

    /** "1,000" for 1000. */
    static String label(int count) {
        return String.format(java.util.Locale.US, "%,d", count);
    }
}
