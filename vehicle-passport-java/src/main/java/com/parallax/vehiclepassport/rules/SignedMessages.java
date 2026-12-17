package com.parallax.vehiclepassport.rules;

/**
 * The exact text an issuer signs in MetaMask.
 * frontend/src/chain.ts builds the SAME text - if you change one, change the other.
 */
public final class SignedMessages {

    private SignedMessages() {}

    public static String reading(String vinHash, long km, String evidenceHash, long issuedAt) {
        return String.join("\n",
                "Vehicle Passport: add reading",
                "vinHash: " + vinHash,
                "km: " + km,
                "evidenceHash: " + evidenceHash,
                "issuedAt: " + issuedAt);
    }

    public static String correction(String vinHash, int originalIndex, long km, String evidenceHash, long issuedAt) {
        return String.join("\n",
                "Vehicle Passport: add correction",
                "vinHash: " + vinHash,
                "originalIndex: " + originalIndex,
                "km: " + km,
                "evidenceHash: " + evidenceHash,
                "issuedAt: " + issuedAt);
    }
}
