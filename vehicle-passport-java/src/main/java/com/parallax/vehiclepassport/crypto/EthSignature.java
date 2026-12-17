package com.parallax.vehiclepassport.crypto;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Works out WHO signed a message with MetaMask (personal_sign / ethers signMessage).
 *
 * MetaMask signs   keccak256("\x19Ethereum Signed Message:\n" + length + message)
 * with the account's secp256k1 private key. From the signature (r, s, v) we can
 * mathematically recover the signer's public key, and from that the 20-byte address.
 * We only VERIFY here (no private keys are involved), so plain BigInteger maths is fine.
 */
public final class EthSignature {

    private EthSignature() {}

    // secp256k1 curve: y^2 = x^3 + 7 (mod P)
    private static final BigInteger P =
        new BigInteger("FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEFFFFFC2F", 16);
    private static final BigInteger N =
        new BigInteger("FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEBAAEDCE6AF48A03BBFD25E8CD0364141", 16);
    private static final BigInteger[] G = {
        new BigInteger("79BE667EF9DCBBAC55A06295CE870B07029BFCDB2DCE28D959F2815B16F81798", 16),
        new BigInteger("483ADA7726A3C4655DA4FBFC0E1108A8FD17B448A68554199C47D08FFB10D4B8", 16)
    };

    /**
     * @param message      the exact text that was signed
     * @param signatureHex "0x" + 130 hex chars (r || s || v)
     * @return the signer's address, lowercase, "0x" + 40 hex chars
     * @throws IllegalArgumentException if the signature is malformed or invalid
     */
    public static String recoverAddress(String message, String signatureHex) {
        byte[] sig;
        try {
            sig = Hex.fromHex(signatureHex);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Invalid signature");
        }
        if (sig.length != 65) {
            throw new IllegalArgumentException("Invalid signature");
        }

        BigInteger r = new BigInteger(1, Arrays.copyOfRange(sig, 0, 32));
        BigInteger s = new BigInteger(1, Arrays.copyOfRange(sig, 32, 64));
        int v = sig[64] & 0xff;
        int recId = v >= 27 ? v - 27 : v;
        if (recId != 0 && recId != 1) {
            throw new IllegalArgumentException("Invalid signature");
        }

        byte[] msgBytes = message.getBytes(StandardCharsets.UTF_8);
        byte[] prefix = ("\u0019Ethereum Signed Message:\n" + msgBytes.length).getBytes(StandardCharsets.UTF_8);
        byte[] full = new byte[prefix.length + msgBytes.length];
        System.arraycopy(prefix, 0, full, 0, prefix.length);
        System.arraycopy(msgBytes, 0, full, prefix.length, msgBytes.length);
        BigInteger e = new BigInteger(1, Keccak256.hash(full));

        BigInteger[] pub = recoverPublicKey(e, r, s, recId);

        byte[] xy = new byte[64];
        copyFixed(pub[0], xy, 0);
        copyFixed(pub[1], xy, 32);
        byte[] hash = Keccak256.hash(xy);
        return Hex.toHex(Arrays.copyOfRange(hash, 12, 32));
    }

    // ---- public key recovery -------------------------------------------------

    private static BigInteger[] recoverPublicKey(BigInteger e, BigInteger r, BigInteger s, int recId) {
        if (r.signum() <= 0 || r.compareTo(N) >= 0 || s.signum() <= 0 || s.compareTo(N) >= 0) {
            throw new IllegalArgumentException("Invalid signature");
        }
        // Rebuild the curve point R from r and the parity of its y.
        BigInteger alpha = r.pow(3).add(BigInteger.valueOf(7)).mod(P);
        BigInteger beta = alpha.modPow(P.add(BigInteger.ONE).shiftRight(2), P); // square root (P % 4 == 3)
        if (!beta.multiply(beta).mod(P).equals(alpha)) {
            throw new IllegalArgumentException("Invalid signature");
        }
        BigInteger y = (beta.testBit(0) == (recId == 1)) ? beta : P.subtract(beta);
        BigInteger[] bigR = {r, y};

        // Q = r^-1 * (s*R - e*G)
        BigInteger rInv = r.modInverse(N);
        BigInteger u1 = N.subtract(e.multiply(rInv).mod(N)).mod(N); // -e/r
        BigInteger u2 = s.multiply(rInv).mod(N);                     //  s/r
        BigInteger[] q = add(multiply(G, u1), multiply(bigR, u2));
        if (q == null) {
            throw new IllegalArgumentException("Invalid signature");
        }
        return q;
    }

    // ---- elliptic-curve arithmetic (affine coordinates, null = point at infinity) ----

    private static BigInteger[] add(BigInteger[] a, BigInteger[] b) {
        if (a == null) return b;
        if (b == null) return a;
        BigInteger lambda;
        if (a[0].equals(b[0])) {
            if (!a[1].equals(b[1]) || a[1].signum() == 0) {
                return null; // a + (-a) = infinity
            }
            // doubling
            lambda = a[0].pow(2).multiply(BigInteger.valueOf(3))
                .multiply(a[1].shiftLeft(1).modInverse(P)).mod(P);
        } else {
            lambda = b[1].subtract(a[1]).multiply(b[0].subtract(a[0]).modInverse(P)).mod(P);
        }
        BigInteger x = lambda.pow(2).subtract(a[0]).subtract(b[0]).mod(P);
        BigInteger y = lambda.multiply(a[0].subtract(x)).subtract(a[1]).mod(P);
        return new BigInteger[] {x, y};
    }

    private static BigInteger[] multiply(BigInteger[] point, BigInteger k) {
        BigInteger[] result = null;
        BigInteger[] addend = point;
        for (int i = 0; i < k.bitLength(); i++) {
            if (k.testBit(i)) {
                result = add(result, addend);
            }
            addend = add(addend, addend);
        }
        return result;
    }

    private static void copyFixed(BigInteger value, byte[] dest, int offset) {
        byte[] b = value.toByteArray();
        int start = Math.max(0, b.length - 32);
        int len = b.length - start;
        System.arraycopy(b, start, dest, offset + 32 - len, len);
    }
}
