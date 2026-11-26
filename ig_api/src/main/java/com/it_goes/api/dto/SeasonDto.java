package com.it_goes.api.dto;

import java.time.LocalDate;

public record SeasonDto(Long id, LocalDate startDate, LocalDate endDate, String label) {
}
