package de.myheatplan.usecases.search;

import java.util.Set;

/** Port: knows the postcodes of the active address index. */
public interface CoveredPostcodes {

    /** Returns the given postcodes that no address of the active address index has. */
    Set<String> uncovered(Set<String> postcodes);
}
