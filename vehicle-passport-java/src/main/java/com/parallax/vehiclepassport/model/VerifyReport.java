package com.parallax.vehiclepassport.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/** Result of GET /api/ledger/verify - the tamper check. */
public record VerifyReport(
        @JsonProperty("ok") boolean ok,
        @JsonProperty("totalEntries") int totalEntries,
        @JsonProperty("hashChainOk") boolean hashChainOk,
        @JsonProperty("rulesOk") boolean rulesOk,
        @JsonProperty("signaturesChecked") int signaturesChecked,
        @JsonProperty("signaturesOk") int signaturesOk,
        @JsonProperty("unsignedSeedEntries") int unsignedSeedEntries,
        @JsonProperty("problems") List<String> problems) {}
