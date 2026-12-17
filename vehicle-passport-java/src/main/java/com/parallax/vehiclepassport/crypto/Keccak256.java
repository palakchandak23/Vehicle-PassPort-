package com.parallax.vehiclepassport.crypto;

import java.nio.charset.StandardCharsets;

/**
 * Keccak-256 - the hash function Ethereum uses (and the one ethers.js calls keccak256).
 *
 * NOTE: this is NOT the same as Java's built-in "SHA3-256". Both use the same
 * permutation, but Ethereum's Keccak uses a different padding byte (0x01 instead of 0x06),
 * so the outputs differ. That is why we need this small class.
 */
public final class Keccak256 {

    private Keccak256() {}

    private static final int RATE_BYTES = 136; // 1088 bits for a 256-bit output

    private static final long[] ROUND_CONSTANTS = {
        0x0000000000000001L, 0x0000000000008082L, 0x800000000000808aL, 0x8000000080008000L,
        0x000000000000808bL, 0x0000000080000001L, 0x8000000080008081L, 0x8000000000008009L,
        0x000000000000008aL, 0x0000000000000088L, 0x0000000080008009L, 0x000000008000000aL,
        0x000000008000808bL, 0x800000000000008bL, 0x8000000000008089L, 0x8000000000008003L,
        0x8000000000008002L, 0x8000000000000080L, 0x000000000000800aL, 0x800000008000000aL,
        0x8000000080008081L, 0x8000000000008080L, 0x0000000080000001L, 0x8000000080008008L
    };

    private static final int[] ROTATIONS = {
        1, 3, 6, 10, 15, 21, 28, 36, 45, 55, 2, 14, 27, 41, 56, 8, 25, 43, 62, 18, 39, 61, 20, 44
    };

    private static final int[] PI_LANES = {
        10, 7, 11, 17, 18, 3, 5, 16, 8, 21, 24, 4, 15, 23, 19, 13, 12, 2, 20, 14, 22, 9, 6, 1
    };

    /** Hash raw bytes. Returns 32 bytes. */
    public static byte[] hash(byte[] input) {
        // 1) pad: append 0x01, zeros, and 0x80 at the end of the last block
        int padded = ((input.length / RATE_BYTES) + 1) * RATE_BYTES;
        byte[] data = new byte[padded];
        System.arraycopy(input, 0, data, 0, input.length);
        data[input.length] ^= 0x01;
        data[padded - 1] ^= (byte) 0x80;

        // 2) absorb block by block
        long[] state = new long[25];
        for (int offset = 0; offset < padded; offset += RATE_BYTES) {
            for (int lane = 0; lane < RATE_BYTES / 8; lane++) {
                long v = 0;
                for (int b = 7; b >= 0; b--) {
                    v = (v << 8) | (data[offset + lane * 8 + b] & 0xffL);
                }
                state[lane] ^= v;
            }
            permute(state);
        }

        // 3) squeeze the first 32 bytes
        byte[] out = new byte[32];
        for (int i = 0; i < 32; i++) {
            out[i] = (byte) (state[i / 8] >>> (8 * (i % 8)));
        }
        return out;
    }

    /** Hash a text (UTF-8) and return it as "0x" + 64 lowercase hex characters, like ethers.js does. */
    public static String hashUtf8ToHex(String text) {
        return Hex.toHex(hash(text.getBytes(StandardCharsets.UTF_8)));
    }

    private static void permute(long[] st) {
        long[] bc = new long[5];
        for (int round = 0; round < 24; round++) {
            // theta
            for (int i = 0; i < 5; i++) {
                bc[i] = st[i] ^ st[i + 5] ^ st[i + 10] ^ st[i + 15] ^ st[i + 20];
            }
            for (int i = 0; i < 5; i++) {
                long t = bc[(i + 4) % 5] ^ Long.rotateLeft(bc[(i + 1) % 5], 1);
                for (int j = 0; j < 25; j += 5) {
                    st[j + i] ^= t;
                }
            }
            // rho + pi
            long t = st[1];
            for (int i = 0; i < 24; i++) {
                int j = PI_LANES[i];
                long tmp = st[j];
                st[j] = Long.rotateLeft(t, ROTATIONS[i]);
                t = tmp;
            }
            // chi
            for (int j = 0; j < 25; j += 5) {
                for (int i = 0; i < 5; i++) {
                    bc[i] = st[j + i];
                }
                for (int i = 0; i < 5; i++) {
                    st[j + i] ^= (~bc[(i + 1) % 5]) & bc[(i + 2) % 5];
                }
            }
            // iota
            st[0] ^= ROUND_CONSTANTS[round];
        }
    }
}
