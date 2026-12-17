package com.parallax.vehiclepassport.model;

/** One row of the ledger_entries table (internal; the API uses TimelineEntry instead). */
public record LedgerEntry(
        long id,
        String vinHash,
        int idx,
        long km,
        String issuer,
        String evidenceHash,
        boolean flagged,
        boolean isCorrection,
        int correctsIndex,
        long createdAt,
        long issuedAt,
        String signature,
        String prevHash,
        String entryHash) {

    /** Same entry, but with its hash filled in. */
    public LedgerEntry withEntryHash(String hash) {
        return new LedgerEntry(id, vinHash, idx, km, issuer, evidenceHash, flagged, isCorrection,
                correctsIndex, createdAt, issuedAt, signature, prevHash, hash);
    }
}
