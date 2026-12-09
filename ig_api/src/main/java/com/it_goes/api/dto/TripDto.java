package com.it_goes.api.dto;

import com.fasterxml.jackson.databind.JsonNode;
import org.locationtech.jts.geom.Point;

import java.time.LocalDate;

public record TripDto(Long id, String title, String desc,
                      String locationName, String stateCountry, 
                      LocalDate dateOfTrip, LocalDate datePosted, LocalDate dateUpdated,
                      String authorUsername, String[] peopleInvolved, JsonNode route, double[] location,
                      String imageURL, String authorName, String[] companionNames, JsonNode body,
                      Long locationId, Long[] participantIds, RouteStats routeStats) {
    /**
     * Totals for the trip's route, in the units shown on the site: distance in miles, climb and descent
     * in feet. Climb and descent are null when the route has no elevation.
     */
    public record RouteStats(Double distance, Double climb, Double descent) {}

    public TripDto(Long id, String title, String desc, String locationName, String stateCountry,
                   LocalDate dateOfTrip, LocalDate datePosted, LocalDate dateUpdated,
                   String authorUsername, String[] peopleInvolved, JsonNode route, double[] location,
                   String imageURL, String authorName, String[] companionNames) {
        this(id, title, desc, locationName, stateCountry, dateOfTrip, datePosted, dateUpdated,
                authorUsername, peopleInvolved, route, location, imageURL, authorName, companionNames, null, null, null, null);
    }

    public TripDto(Long id, String title, String desc, String locationName, String stateCountry,
                   LocalDate dateOfTrip, LocalDate datePosted, LocalDate dateUpdated,
                   String authorUsername, String[] peopleInvolved, JsonNode route, double[] location,
                   String imageURL, String authorName, String[] companionNames, JsonNode body) {
        this(id, title, desc, locationName, stateCountry, dateOfTrip, datePosted, dateUpdated,
                authorUsername, peopleInvolved, route, location, imageURL, authorName, companionNames, body, null, null, null);
    }
}
