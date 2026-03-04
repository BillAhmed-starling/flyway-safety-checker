package com.flywaysafetychecker.api;

import com.flywaysafetychecker.api.dto.AnalysisRequest;
import com.flywaysafetychecker.api.dto.AnalysisResponse;
import com.flywaysafetychecker.service.AnalysisService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/analysis")
public class AnalysisController {

    private final AnalysisService analysisService;

    public AnalysisController(AnalysisService analysisService) {
        this.analysisService = analysisService;
    }

    @PostMapping
    public ResponseEntity<AnalysisResponse> analyse(@Valid @RequestBody AnalysisRequest request) {
        return ResponseEntity.ok(analysisService.analyse(request));
    }
}
