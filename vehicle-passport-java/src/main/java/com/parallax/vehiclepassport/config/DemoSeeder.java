package com.parallax.vehiclepassport.config;

import com.parallax.vehiclepassport.service.GeminiService;
import com.parallax.vehiclepassport.service.LedgerService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Runs once at startup, after the tables exist: loads approved issuers and the 3 demo cars. */
@Component
public class DemoSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoSeeder.class);

    private final LedgerService ledgerService;
    private final GeminiService gemini;

    public DemoSeeder(LedgerService ledgerService, GeminiService gemini) {
        this.ledgerService = ledgerService;
        this.gemini = gemini;
    }

    @Override
    public void run(ApplicationArguments args) {
        ledgerService.ensureIssuers();
        boolean seeded = ledgerService.seedDemoDataIfEmpty();
        log.info(seeded ? "Demo data loaded (3 demo cars)." : "Ledger already has data - demo data not loaded again.");
        log.info("Gemini key loaded: {} | model: {}", gemini.hasKey(), gemini.firstModel());
        log.info("Vehicle Passport is running on http://localhost:8080");
    }
}
