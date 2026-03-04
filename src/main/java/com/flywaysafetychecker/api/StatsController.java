package com.flywaysafetychecker.api;

import com.flywaysafetychecker.api.dto.TableStatDto;
import com.flywaysafetychecker.service.StatisticsInjectionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/stats")
public class StatsController {

    private final StatisticsInjectionService statisticsInjectionService;

    public StatsController(StatisticsInjectionService statisticsInjectionService) {
        this.statisticsInjectionService = statisticsInjectionService;
    }

    public record UploadStatsRequest(List<TableStatDto> tableStats) {}

    @PostMapping
    public ResponseEntity<Void> uploadStats(@RequestBody UploadStatsRequest body) {
        statisticsInjectionService.storeStats(body.tableStats());
        return ResponseEntity.noContent().build();
    }

    @GetMapping
    public ResponseEntity<List<TableStatDto>> getStats() {
        return ResponseEntity.ok(statisticsInjectionService.getStoredStats());
    }
}
