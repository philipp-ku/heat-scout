package de.heatscout.usecases.importing;

/** Kind of the data date of a data version, i.e. what the date stands for (US-105). */
public enum DataDateKind {

    /** The date on which the data was imported; set by every import run. */
    IMPORT_DATE,

    /**
     * The revision date from the ISO metadata of the source. Reserved: no import sets it yet; reading it
     * from the metadata needs its own ADR.
     */
    REVISION_DATE
}
