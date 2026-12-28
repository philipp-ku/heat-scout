package de.myheatplan.usecases.shared;

import java.util.Arrays;

/**
 * Location of a lookup as WKB in EPSG:4326 (ADR-0005). Geometry-neutral, so a building footprint can replace the
 * point later (R-005). The location is personal data: {@link #toString()} shows only the size (NFR-001, NFR-002).
 */
public final class LookupLocation {

    private final byte[] wkb;

    /**
     * Creates the location from a defensive copy of the given WKB.
     *
     * @throws IllegalArgumentException if the WKB is empty
     */
    public LookupLocation(byte[] wkb) {
        if (wkb.length == 0) {
            throw new IllegalArgumentException("wkb must not be empty");
        }
        this.wkb = wkb.clone();
    }

    /** Returns a copy of the WKB. */
    public byte[] wkb() {
        return wkb.clone();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof LookupLocation location && Arrays.equals(wkb, location.wkb);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(wkb);
    }

    @Override
    public String toString() {
        return "LookupLocation[" + wkb.length + " bytes]";
    }
}
