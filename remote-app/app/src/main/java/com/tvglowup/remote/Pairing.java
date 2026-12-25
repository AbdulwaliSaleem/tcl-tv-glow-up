package com.tvglowup.remote;

import java.io.Closeable;
import java.io.IOException;
import java.math.BigInteger;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;

import javax.net.ssl.SSLSocket;

/**
 * Pairs this phone with a TV: the TV shows a 6-character code, and typing it here proves that the phone and the TV
 * see each other's real certificates. Every method waits for the network, so call them off the main thread.
 */
final class Pairing implements Closeable {
    static final int PORT = 6467;
    static final int CODE_LENGTH = 6;
    private static final int OK = 200, BAD_SECRET = 402, HEX = 3, ROLE_INPUT = 1;

    static final class WrongCode extends IOException {
        WrongCode() { super("wrong code"); }
    }

    private final SSLSocket socket;
    private final Identity me;
    private final X509Certificate tv;

    /** Connects and asks the TV to show its code. Returns once the code is on the screen. */
    Pairing(TvLink.Dialer dialer, String host, int port, Identity me, String phoneName) throws IOException, GeneralSecurityException {
        this.me = me;
        socket = TvLink.connect(dialer, me.sockets(null), host, port, 10000);
        try {
            tv = (X509Certificate) socket.getSession().getPeerCertificates()[0];
            send(step().msg(10, new Wire.Out().text(1, "atvremote").text(2, phoneName)));
            expect(11);
            Wire.Out sixHexDigits = new Wire.Out().num(1, HEX).num(2, CODE_LENGTH);
            send(step().msg(20, new Wire.Out().msg(1, sixHexDigits).num(3, ROLE_INPUT)));
            expect(20);
            send(step().msg(30, new Wire.Out().msg(1, sixHexDigits).num(2, ROLE_INPUT)));
            expect(31);
            socket.setSoTimeout(10000);
        } catch (IOException | RuntimeException e) {
            close();
            throw e;
        }
    }

    /** Sends the code shown on the TV. After a {@link WrongCode} that did not reach the TV, it can be tried again. */
    void finish(String code) throws IOException, GeneralSecurityException {
        byte[] secret = secret(me.cert, tv, code);
        if (secret == null) throw new WrongCode();
        send(step().msg(40, new Wire.Out().bytes(1, secret)));
        expect(41);
    }

    /** The proof for a code, or null when the code cannot be right (its first two characters are a checksum). */
    static byte[] secret(X509Certificate phone, X509Certificate tv, String code) throws GeneralSecurityException {
        if (!code.matches("[0-9A-Fa-f]{6}")) return null;
        MessageDigest h = MessageDigest.getInstance("SHA-256");
        for (X509Certificate c : new X509Certificate[]{phone, tv}) {
            RSAPublicKey k = (RSAPublicKey) c.getPublicKey();
            h.update(plain(k.getModulus()));
            h.update(plain(k.getPublicExponent()));
        }
        h.update((byte) Integer.parseInt(code.substring(2, 4), 16));
        h.update((byte) Integer.parseInt(code.substring(4, 6), 16));
        byte[] r = h.digest();
        return (r[0] & 0xff) == Integer.parseInt(code.substring(0, 2), 16) ? r : null;
    }

    /** The number's bytes without the extra zero Java puts in front of some. */
    private static byte[] plain(BigInteger n) {
        byte[] b = n.toByteArray();
        if (b[0] != 0 || b.length == 1) return b;
        byte[] r = new byte[b.length - 1];
        System.arraycopy(b, 1, r, 0, r.length);
        return r;
    }

    X509Certificate tvCertificate() { return tv; }

    /** Every pairing message starts with the protocol version and a status. */
    private static Wire.Out step() { return new Wire.Out().num(1, 2).num(2, OK); }

    private void send(Wire.Out m) throws IOException {
        socket.getOutputStream().write(m.framed());
        socket.getOutputStream().flush();
    }

    private void expect(int field) throws IOException {
        Wire.In m = Wire.read(socket.getInputStream());
        if (m.num(2) == BAD_SECRET) throw new WrongCode();
        if (m.num(2) != OK) throw new IOException("the TV refused to pair (status " + m.num(2) + ")");
        if (!m.has(field)) throw new IOException("unexpected answer from the TV");
    }

    @Override public void close() {
        try { socket.close(); } catch (IOException ignored) { }
    }
}
