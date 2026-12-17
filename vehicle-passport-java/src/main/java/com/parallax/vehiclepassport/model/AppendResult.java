package com.parallax.vehiclepassport.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Returned after a record is added. txHash is the new ledger entry's hash. */
public record AppendResult(
        @JsonProperty("txHash") String txHash,
        @JsonProperty("index") int index,
        @JsonProperty("flagged") boolean flagged) {}
