package org.tauasa.faux.app;

import org.tauasa.faux.model.Region;

/**
 * What to generate.
 *
 * @param count         how many rows, 1 or more. Companies ignore it: they show every one
 * @param region        one region, or {@code null} for mixed. Companies ignore it
 * @param seed          a seed to replay, or {@code null} for a random one
 * @param realCompanies real employer names and domains instead of {@code [faux]} ones under {@code .example}.
 *                      Names ignore it
 * @param name          for companies, only those whose name starts with this, any case; {@code null} for
 *                      every one. Blank is {@code null}, and it's stripped. Names and people ignore it
 */
public record GenerateRequest(int count, Region region, Long seed, boolean realCompanies, String name) {

    /** The longest name filter, as faux-person-web takes. */
    public static final int MAX_NAME = 100;

    public GenerateRequest {
        if (count < 1) {
            throw new IllegalArgumentException("count must be 1 or more: " + count);
        }
        name = name == null || name.isBlank() ? null : name.strip();
        if (name != null && name.length() > MAX_NAME) {
            throw new IllegalArgumentException("Name must be at most " + MAX_NAME + " characters");
        }
    }

    /** A request with no name filter. */
    public GenerateRequest(int count, Region region, Long seed, boolean realCompanies) {
        this(count, region, seed, realCompanies, null);
    }

    /**
     * Reads a seed as typed in the window.
     *
     * @param text what was typed
     * @return the seed, or {@code null} when the text is blank
     * @throws IllegalArgumentException if the text isn't a whole number that fits in a {@code long}
     */
    public static Long parseSeed(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(text.strip());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(
                    "Seed must be a whole number from " + Long.MIN_VALUE + " to " + Long.MAX_VALUE, e);
        }
    }
}
