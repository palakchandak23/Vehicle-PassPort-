package com.parallax.vehiclepassport.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/** One record of a vehicle's timeline, exactly the shape the React UI already expects. */
public record TimelineEntry(
        @JsonProperty("index") int index,
        @JsonProperty("km") long km,
        @JsonProperty("issuer") String issuer,
        @JsonProperty("issuerAddress") String issuerAddress,
        @JsonProperty("flagged") boolean flagged,
        @JsonProperty("isCorrection") boolean isCorrection,
        @JsonProperty("evidenceHash") String evidenceHash,
        @JsonProperty("timestamp") long timestamp,
        @JsonProperty("correctsIndex") int correctsIndex) {}
