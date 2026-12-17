package com.parallax.vehiclepassport.rules;

import com.parallax.vehiclepassport.crypto.Keccak256;
import com.parallax.vehiclepassport.model.LedgerEntry;

/**
 * Computes an entry's hash from ALL its fields plus the previous entry's hash.
 * Change any field of any old row and its hash no longer matches - that is what makes
 * the ledger tamper-evident.
 */
public final class LedgerHasher {

    private LedgerHasher() {}

    public static String compute(LedgerEntry e) {
        String canonical = String.join("|",
                e.prevHash(),
                String.valueOf(e.id()),
                e.vinHash(),
                String.valueOf(e.idx()),
                String.valueOf(e.km()),
                e.issuer(),
                e.evidenceHash(),
                String.valueOf(e.flagged()),
                String.valueOf(e.isCorrection()),
                String.valueOf(e.correctsIndex()),
                String.valueOf(e.createdAt()),
                String.valueOf(e.issuedAt()),
                e.signature());
        return Keccak256.hashUtf8ToHex(canonical);
    }
}
