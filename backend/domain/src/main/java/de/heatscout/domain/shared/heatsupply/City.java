package de.heatscout.domain.shared.heatsupply;

/** City whose municipal heat plan describes a heat supply area. */
public enum City {
    BERLIN("Berlin"),
    HAMBURG("Hamburg");

    private final String displayName;

    City(String displayName) {
        this.displayName = displayName;
    }

    /** Returns the name of the city as shown to users and used in the search text of its addresses. */
    public String displayName() {
        return displayName;
    }
}
