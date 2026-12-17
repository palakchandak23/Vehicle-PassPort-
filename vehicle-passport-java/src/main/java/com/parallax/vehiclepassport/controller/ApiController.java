package com.parallax.vehiclepassport.controller;

import com.parallax.vehiclepassport.model.AnalyzeResponse;
import com.parallax.vehiclepassport.model.AppendResult;
import com.parallax.vehiclepassport.model.CorrectionRequest;
import com.parallax.vehiclepassport.model.ReadingRequest;
import com.parallax.vehiclepassport.model.TimelineEntry;
import com.parallax.vehiclepassport.model.VerifyReport;
import com.parallax.vehiclepassport.repository.IssuerRepository;
import com.parallax.vehiclepassport.service.AnalysisService;
import com.parallax.vehiclepassport.service.ApiException;
import com.parallax.vehiclepassport.service.LedgerService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** All REST endpoints. The React UI calls these (see frontend/src/chain.ts). */
@RestController
@RequestMapping("/api")
public class ApiController {

    private final LedgerService ledgerService;
    private final AnalysisService analysisService;
    private final IssuerRepository issuers;

    public ApiController(LedgerService ledgerService, AnalysisService analysisService, IssuerRepository issuers) {
        this.ledgerService = ledgerService;
        this.analysisService = analysisService;
        this.issuers = issuers;
    }

    /** Approved issuers: { "0xaddress": "Issuer name", ... } */
    @GetMapping("/issuers")
    public Map<String, String> issuers() {
        return issuers.findAll();
    }

    /** A vehicle's timeline, looked up by keccak256(VIN). */
    @GetMapping("/timeline/{vinHash}")
    public List<TimelineEntry> timeline(@PathVariable("vinHash") String vinHash) {
        return ledgerService.timeline(vinHash);
    }

    /** An issuer adds a mileage reading (signed in MetaMask). */
    @PostMapping("/records")
    public AppendResult addReading(@RequestBody ReadingRequest body) {
        return ledgerService.addReading(body);
    }

    /** An issuer adds a correction that points at an earlier entry. */
    @PostMapping("/corrections")
    public AppendResult addCorrection(@RequestBody CorrectionRequest body) {
        return ledgerService.addCorrection(body);
    }

    /** Rule engine verdict + AI explanation for a VIN. */
    @GetMapping("/analyze/{vin}")
    public AnalyzeResponse analyze(@PathVariable("vin") String vin) {
        return analysisService.analyze(vin);
    }

    /** Tamper check: replays the whole ledger and reports any problem. */
    @GetMapping("/ledger/verify")
    public VerifyReport verify() {
        return ledgerService.verifyLedger();
    }

    /** Demo reset (old `npm run reset`). Only works from the machine running the server. */
    @PostMapping("/admin/reset")
    public Map<String, Object> reset(HttpServletRequest request) {
        String from = request.getRemoteAddr();
        boolean local = "127.0.0.1".equals(from) || "0:0:0:0:0:0:0:1".equals(from) || "::1".equals(from);
        if (!local) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Reset is only allowed from the machine running the server");
        }
        ledgerService.resetDemo();
        return Map.of("reset", true);
    }
}
