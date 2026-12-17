package com.parallax.vehiclepassport.model;

/** Body of POST /api/records. */
public record ReadingRequest(String vinHash, Long km, String evidenceHash, Long issuedAt, String signature) {}
