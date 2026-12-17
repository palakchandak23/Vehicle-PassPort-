package com.parallax.vehiclepassport.service;

import com.parallax.vehiclepassport.crypto.Keccak256;
import com.parallax.vehiclepassport.model.AnalyzeResponse;
import com.parallax.vehiclepassport.model.AnalyzeRow;
import com.parallax.vehiclepassport.model.LedgerEntry;
import com.parallax.vehiclepassport.repository.IssuerRepository;
import com.parallax.vehiclepassport.rules.RuleEngine;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Rule engine first (decides the verdict), then the AI explanation (only explains it). */
@Service
public class AnalysisService {

    private static final Logger log = LoggerFactory.getLogger(AnalysisService.class);

    private final LedgerService ledgerService;
    private final IssuerRepository issuers;
    private final GeminiService gemini;

    public AnalysisService(LedgerService ledgerService, IssuerRepository issuers, GeminiService gemini) {
        this.ledgerService = ledgerService;
        this.issuers = issuers;
        this.gemini = gemini;
    }

    public AnalyzeResponse analyze(String vin) {
        String vinHash = Keccak256.hashUtf8ToHex(vin);
        Map<String, String> names = issuers.findAll();

        List<AnalyzeRow> rows = new ArrayList<>();
        for (LedgerEntry e : ledgerService.entries(vinHash)) {
            rows.add(new AnalyzeRow(e.idx(), e.km(), e.issuer(),
                    names.getOrDefault(e.issuer(), e.issuer()), e.flagged(), e.isCorrection()));
        }

        RuleEngine.Result result = RuleEngine.run(rows);
        GeminiService.Explanation ex = gemini.explain(result.status(), result.findings());
        log.info("EXPLAIN: {} {}", ex.source(), ex.debug());
        return new AnalyzeResponse(result.status(), result.findings(), ex.text(), ex.source(), ex.debug(), rows);
    }
}
