package com.parallax.vehiclepassport.rules;

import com.parallax.vehiclepassport.model.AnalyzeRow;
import java.util.ArrayList;
import java.util.List;

/**
 * The deterministic rule engine. THE RULES DECIDE THE VERDICT - the AI only explains it.
 * This is a line-by-line port of runRules() from the old server/index.js.
 */
public final class RuleEngine {

    private RuleEngine() {}

    public record Result(String status, List<String> findings) {}

    public static Result run(List<AnalyzeRow> rows) {
        List<String> findings = new ArrayList<>();
        long issuerCount = rows.stream().map(AnalyzeRow::issuer).distinct().count();
        String status = "Verified";

        // Rule 1: a flagged (lower-than-before) reading means the history is Suspicious.
        for (AnalyzeRow r : rows) {
            if (!r.flagged()) {
                continue;
            }
            long prior = 0;
            for (AnalyzeRow x : rows) {
                if (x.index() < r.index() && !x.flagged()) {
                    prior = Math.max(prior, x.km());
                }
            }
            findings.add("Reading " + r.km() + " km by " + r.issuerName()
                    + " is lower than earlier verified reading " + prior + " km.");
            status = "Suspicious";
        }

        // Rule 2: too little history (fewer than 3 readings or fewer than 3 issuers).
        if (!status.equals("Suspicious") && (rows.size() < 3 || issuerCount < 3)) {
            findings.add("Only " + rows.size() + " readings from " + issuerCount + " issuer(s).");
            status = "Partially Verified";
        }

        if (findings.isEmpty()) {
            findings.add(rows.size() + " readings from " + issuerCount + " issuers rise consistently.");
        }
        return new Result(status, findings);
    }
}
