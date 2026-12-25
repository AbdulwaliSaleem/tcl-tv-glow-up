package com.tvglowup.remote;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** The small part of Google's "protobuf" format that the TV's remote service uses. */
final class Wire {
    private static final int MAX_MESSAGE = 1 << 20;

    private Wire() {}

    static final class Out {
        private final ByteArrayOutputStream b = new ByteArrayOutputStream();

        Out num(int field, long value) {
            varint(b, (long) field << 3);
            varint(b, value);
            return this;
        }

        Out bytes(int field, byte[] value) {
            varint(b, (long) field << 3 | 2);
            varint(b, value.length);
            b.write(value, 0, value.length);
            return this;
        }

        Out text(int field, String value) { return bytes(field, value.getBytes(StandardCharsets.UTF_8)); }

        Out msg(int field, Out value) { return bytes(field, value.toBytes()); }

        byte[] toBytes() { return b.toByteArray(); }

        /** The message with its length in front, as sent to the TV. */
        byte[] framed() {
            ByteArrayOutputStream f = new ByteArrayOutputStream();
            varint(f, b.size());
            f.write(b.toByteArray(), 0, b.size());
            return f.toByteArray();
        }
    }

    /** A received message. Only the last value of a repeated field is kept, which is all this app needs. */
    static final class In {
        private final Map<Integer, Object> fields = new HashMap<>();

        In(byte[] d) throws IOException {
            int[] at = {0};
            while (at[0] < d.length) {
                long tag = varint(d, at);
                int field = (int) (tag >>> 3);
                switch ((int) (tag & 7)) {
                    case 0: fields.put(field, varint(d, at)); break;
                    case 1: skip(d, at, 8); break;
                    case 2: {
                        long n = varint(d, at);
                        if (n < 0 || n > d.length - at[0]) throw new IOException("cut-off message");
                        byte[] v = new byte[(int) n];
                        System.arraycopy(d, at[0], v, 0, v.length);
                        at[0] += v.length;
                        fields.put(field, v);
                        break;
                    }
                    case 5: skip(d, at, 4); break;
                    default: throw new IOException("unknown field type");
                }
            }
        }

        boolean has(int field) { return fields.containsKey(field); }

        long num(int field) { Object v = fields.get(field); return v instanceof Long ? (Long) v : 0; }

        byte[] bytes(int field) { Object v = fields.get(field); return v instanceof byte[] ? (byte[]) v : new byte[0]; }

        String text(int field) { return new String(bytes(field), StandardCharsets.UTF_8); }

        In msg(int field) throws IOException { return new In(bytes(field)); }
    }

    /** Reads one length-prefixed message, waiting for all of it. */
    static In read(InputStream in) throws IOException {
        long n = 0;
        for (int shift = 0; ; shift += 7) {
            int c = in.read();
            if (c < 0) throw new EOFException("the TV closed the connection");
            n |= (long) (c & 0x7f) << shift;
            if (c < 0x80) break;
            if (shift > 28) throw new IOException("bad message length");
        }
        if (n > MAX_MESSAGE) throw new IOException("message too long");
        byte[] d = new byte[(int) n];
        for (int at = 0; at < d.length; ) {
            int got = in.read(d, at, d.length - at);
            if (got < 0) throw new EOFException("the TV closed the connection");
            at += got;
        }
        return new In(d);
    }

    private static void varint(ByteArrayOutputStream b, long v) {
        while ((v & ~0x7fL) != 0) { b.write((int) (v & 0x7f | 0x80)); v >>>= 7; }
        b.write((int) v);
    }

    private static long varint(byte[] d, int[] at) throws IOException {
        long v = 0;
        for (int shift = 0; shift < 64; shift += 7) {
            if (at[0] >= d.length) throw new IOException("cut-off number");
            byte c = d[at[0]++];
            v |= (long) (c & 0x7f) << shift;
            if (c >= 0) return v;
        }
        throw new IOException("number too long");
    }

    private static void skip(byte[] d, int[] at, int n) throws IOException {
        if (d.length - at[0] < n) throw new IOException("cut-off message");
        at[0] += n;
    }
}
