package com.parallax.vehiclepassport.crypto;

/** Tiny helpers to convert between byte[] and "0x..." hex strings. */
public final class Hex {

    private Hex() {}

    private static final char[] DIGITS = "0123456789abcdef".toCharArray();

    public static String toHex(byte[] bytes) {
        char[] out = new char[2 + bytes.length * 2];
        out[0] = '0';
        out[1] = 'x';
        for (int i = 0; i < bytes.length; i++) {
            out[2 + i * 2] = DIGITS[(bytes[i] >> 4) & 0xf];
            out[3 + i * 2] = DIGITS[bytes[i] & 0xf];
        }
        return new String(out);
    }

    public static byte[] fromHex(String hex) {
        String h = hex.startsWith("0x") || hex.startsWith("0X") ? hex.substring(2) : hex;
        if (h.length() % 2 != 0) {
            throw new IllegalArgumentException("odd-length hex");
        }
        byte[] out = new byte[h.length() / 2];
        for (int i = 0; i < out.length; i++) {
            int hi = Character.digit(h.charAt(i * 2), 16);
            int lo = Character.digit(h.charAt(i * 2 + 1), 16);
            if (hi < 0 || lo < 0) {
                throw new IllegalArgumentException("not hex");
            }
            out[i] = (byte) ((hi << 4) | lo);
        }
        return out;
    }
}
