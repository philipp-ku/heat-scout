package de.myheatplan.usecases.importing;

import java.util.Arrays;
import java.util.Objects;

/** Geometry of an imported area as WKB in the coordinate reference system of the source. */
public record AreaGeometry(byte[] wkb, int srid) {

    public AreaGeometry {
        Objects.requireNonNull(wkb, "wkb must not be null");
        if (wkb.length == 0) {
            throw new IllegalArgumentException("wkb must not be empty");
        }
        if (srid <= 0) {
            throw new IllegalArgumentException("srid must be positive but was " + srid);
        }
        wkb = wkb.clone();
    }

    /** Returns a copy of the WKB bytes. */
    @Override
    public byte[] wkb() {
        return wkb.clone();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof AreaGeometry that && srid == that.srid && Arrays.equals(wkb, that.wkb);
    }

    @Override
    public int hashCode() {
        return 31 * Arrays.hashCode(wkb) + srid;
    }

    @Override
    public String toString() {
        return "AreaGeometry[srid=" + srid + ", wkb=" + wkb.length + " bytes]";
    }
}
