package org.tauasa.faux.app;

/** What a tab generates. */
public enum Kind {
    NAMES("Names", "name", "names"),
    COMPANIES("Companies", "company", "companies"),
    VENUES("Venues", "venue", "venues"),
    PEOPLE("People", "person", "people");

    private final String title;
    private final String singular;
    private final String plural;

    Kind(String title, String singular, String plural) {
        this.title = title;
        this.singular = singular;
        this.plural = plural;
    }

    /**
     * Whether the tab lists every row faux-person has, shuffled by the seed and
     * filtered by name, with no count or region: Companies and Venues.
     */
    public boolean listsAll() {
        return this == COMPANIES || this == VENUES;
    }

    /** The tab's title. */
    public String title() {
        return title;
    }

    /** "Name", "Company", "Venue", "Person": one of these, for a dialog title. */
    public String singularTitle() {
        return Character.toUpperCase(singular.charAt(0)) + singular.substring(1);
    }

    /** "1 name", "2 names", "4,000 companies". */
    public String count(int n) {
        return CountChoices.label(n) + " " + (n == 1 ? singular : plural);
    }
}
