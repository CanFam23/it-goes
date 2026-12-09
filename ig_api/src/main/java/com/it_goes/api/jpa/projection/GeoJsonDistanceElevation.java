package com.it_goes.api.jpa.projection;

/** One trip's overview route and precomputed numbers, for the all-trips map. */
public interface GeoJsonDistanceElevation {
    long getTripId();

    /** GeoJSON MultiLineString, simplified and 2D. */
    String getGeojson();

    Double getDistanceM();

    /** Null when the route has no elevation. */
    Double getClimbM();

    /** Null when the route has no elevation. */
    Double getDescentM();
}
