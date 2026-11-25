package com.it_goes.api.dto;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.List;

public record UpdateTripRequest(@NotBlank String title, @NotNull LocalDate dateOfTrip,
                                Long locationId, @Valid CreateTripRequest.NewLocation newLocation,
                                List<Long> participantIds, @NotNull JsonNode body,
                                JsonNode route, boolean removeRoute,
                                Long coverImageId, List<TripImageSelection> images) {
    public UpdateTripRequest(String title, LocalDate dateOfTrip, Long locationId,
                             CreateTripRequest.NewLocation newLocation, List<Long> participantIds,
                             JsonNode body, JsonNode route, boolean removeRoute) {
        this(title, dateOfTrip, locationId, newLocation, participantIds, body, route, removeRoute, null, null);
    }
}
