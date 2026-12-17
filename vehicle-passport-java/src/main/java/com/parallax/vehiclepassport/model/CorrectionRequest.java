package com.parallax.vehiclepassport.model;

/** Body of POST /api/corrections. */
public record CorrectionRequest(
        String vinHash, Integer originalIndex, Long km, String evidenceHash, Long issuedAt, String signature) {}
