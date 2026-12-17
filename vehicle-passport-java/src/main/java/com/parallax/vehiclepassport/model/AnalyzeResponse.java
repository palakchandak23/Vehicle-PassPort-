package com.parallax.vehiclepassport.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/** Response of GET /api/analyze/{vin} - same fields as the old Node server. */
public record AnalyzeResponse(
        @JsonProperty("status") String status,
        @JsonProperty("findings") List<String> findings,
        @JsonProperty("explanation") String explanation,
        @JsonProperty("source") String source,
        @JsonProperty("debug") String debug,
        @JsonProperty("rows") List<AnalyzeRow> rows) {}
