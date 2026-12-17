package com.parallax.vehiclepassport.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/** A timeline row as seen by the rule engine (also returned inside /api/analyze). */
public record AnalyzeRow(
        @JsonProperty("index") int index,
        @JsonProperty("km") long km,
        @JsonProperty("issuer") String issuer,
        @JsonProperty("issuerName") String issuerName,
        @JsonProperty("flagged") boolean flagged,
        @JsonProperty("isCorrection") boolean isCorrection) {}
