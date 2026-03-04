package com.flywaysafetychecker;

import com.flywaysafetychecker.service.DatabaseContainerService;
import com.flywaysafetychecker.service.MigrationService;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class ContainerInitializer {

    private static final Logger log = LoggerFactory.getLogger(ContainerInitializer.class);

    private final DatabaseContainerService containerService;
    private final MigrationService migrationService;

    public ContainerInitializer(DatabaseContainerService containerService, MigrationService migrationService) {
        this.containerService = containerService;
        this.migrationService = migrationService;
    }

    @PostConstruct
    public void init() {
        containerService.start();
        migrationService.applyMigrations();
        log.info("Flyway Safety Checker is ready.");
    }
}
