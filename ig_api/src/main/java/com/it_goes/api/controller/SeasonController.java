package com.it_goes.api.controller;

import com.it_goes.api.dto.SeasonDto;
import com.it_goes.api.jpa.repo.SeasonRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class SeasonController {

    private final SeasonRepository seasonRepository;

    public SeasonController(SeasonRepository seasonRepository) {
        this.seasonRepository = seasonRepository;
    }

    @GetMapping("seasons")
    public ResponseEntity<List<SeasonDto>> getSeasons() {
        List<SeasonDto> seasons = seasonRepository.findAllByOrderByStartDateDesc()
                .stream()
                .map(s -> {
                    int startYear = s.getStartDate().getYear();
                    String label = startYear + "–" + String.format("%02d", (startYear + 1) % 100);
                    return new SeasonDto(s.getId(), s.getStartDate(), s.getEndDate(), label);
                })
                .toList();
        return ResponseEntity.ok(seasons);
    }
}
