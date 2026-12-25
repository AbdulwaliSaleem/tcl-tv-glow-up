package com.tvglowup.remote;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.Socket;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import javax.net.ssl.*;

/** A pretend TV for testing on a PC: pairs, takes button presses and answers like Android TV's remote service. */
final class FakeTv {
    final List<String> log = new CopyOnWriteArrayList<>();
    final Set<String> phones = ConcurrentHashMap.newKeySet();
    private final Set<SSLSocket> open = ConcurrentHashMap.newKeySet();
    final Identity me; final SSLServerSocket pairing, remote;
    volatile String code = ""; volatile int volume = 23; volatile boolean muted, on = true, pings = true; volatile String app = "com.gathin.tvhome";
    volatile int imeCounter = 5, fieldCounter = 9; Consumer<String> echo = s -> {};

    FakeTv(File key, int remotePort, int pairPort) throws Exception {
        me = Identity.loadOrCreate(key, "atvremote/C06_2K_GB/C06/Smart TV/AA:BB:CC:DD:EE:0F");
        pairing = server(pairPort, false); remote = server(remotePort, true);
        serve(pairing, this::pair); serve(remote, this::control);
    }

    interface Job { void run(SSLSocket s) throws Exception; }

    private void serve(SSLServerSocket ss, Job job) {
        Thread t = new Thread(() -> { while (!ss.isClosed()) try {
            SSLSocket s = (SSLSocket) ss.accept(); open.add(s);
            Thread c = new Thread(() -> { try (s) { job.run(s); } catch (Exception e) { say("closed: " + e); } finally { open.remove(s); } }); c.setDaemon(true); c.start();
        } catch (IOException e) { return; } }); t.setDaemon(true); t.start();
    }

    void say(String s) { log.add(s); echo.accept(s); }
    void dropAll() { for (SSLSocket s : open) try { s.close(); } catch (IOException e) { } }
    void off() throws IOException { remote.close(); pairing.close(); dropAll(); }

    private SSLServerSocket server(int port, boolean onlyPaired) throws Exception {
        KeyStore ks = KeyStore.getInstance("PKCS12"); ks.load(null); ks.setKeyEntry("tv", me.key, new char[0], new X509Certificate[]{me.cert});
        KeyManagerFactory k = KeyManagerFactory.getInstance("SunX509"); k.init(ks, new char[0]);
        X509ExtendedTrustManager t = new X509ExtendedTrustManager() {
            void check(X509Certificate[] c) throws CertificateException { if (onlyPaired && !phones.contains(Arrays.toString(Identity.fingerprint(c[0])))) throw new CertificateException("unknown phone"); }
            public void checkClientTrusted(X509Certificate[] c, String a) throws CertificateException { check(c); }
            public void checkClientTrusted(X509Certificate[] c, String a, Socket s) throws CertificateException { check(c); }
            public void checkClientTrusted(X509Certificate[] c, String a, SSLEngine s) throws CertificateException { check(c); }
            public void checkServerTrusted(X509Certificate[] c, String a) { } public void checkServerTrusted(X509Certificate[] c, String a, Socket s) { } public void checkServerTrusted(X509Certificate[] c, String a, SSLEngine s) { }
            public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[]{me.cert}; }   // like a TV that lists issuers the phone does not have
        };
        SSLContext x = SSLContext.getInstance("TLS"); x.init(k.getKeyManagers(), new TrustManager[]{t}, null);
        SSLServerSocket s = (SSLServerSocket) x.getServerSocketFactory().createServerSocket(port); s.setNeedClientAuth(true); return s;
    }

    private static void send(SSLSocket s, Wire.Out m) throws IOException { synchronized (s) { s.getOutputStream().write(m.framed()); s.getOutputStream().flush(); } }
    private static Wire.Out ok() { return new Wire.Out().num(1, 2).num(2, 200); }

    private void pair(SSLSocket s) throws Exception {
        InputStream in = s.getInputStream(); s.startHandshake();
        X509Certificate phone = (X509Certificate) s.getSession().getPeerCertificates()[0]; phone.checkValidity(); phone.verify(phone.getPublicKey());
        Wire.In m = Wire.read(in); check(m.num(1) == 2 && m.num(2) == 200 && m.msg(10).text(1).equals("atvremote"), "request"); say("pairing with " + m.msg(10).text(2));
        send(s, ok().msg(11, new Wire.Out().text(1, "C06")));
        m = Wire.read(in); check(m.msg(20).num(3) == 1 && m.msg(20).msg(1).num(1) == 3 && m.msg(20).msg(1).num(2) == 6, "options");
        send(s, ok().msg(20, new Wire.Out().msg(2, new Wire.Out().num(1, 3).num(2, 6)).num(3, 2)));
        m = Wire.read(in); check(m.msg(30).num(2) == 1 && m.msg(30).msg(1).num(1) == 3 && m.msg(30).msg(1).num(2) == 6, "configuration");
        byte[] nonce = new byte[2]; new SecureRandom().nextBytes(nonce); String tail = String.format("%02X%02X", nonce[0], nonce[1]); String c = null;
        for (int i = 0; i < 256; i++) if (Pairing.secret(phone, me.cert, String.format("%02X", i) + tail) != null) c = String.format("%02X", i) + tail;
        code = c; say("CODE " + c);
        send(s, ok().msg(31, new Wire.Out()));
        m = Wire.read(in); byte[] want = Pairing.secret(phone, me.cert, c);
        if (!MessageDigest.isEqual(want, m.msg(40).bytes(1))) { send(s, new Wire.Out().num(1, 2).num(2, 402)); say("bad secret"); return; }
        phones.add(Arrays.toString(Identity.fingerprint(phone))); say("paired"); send(s, ok().msg(41, new Wire.Out().bytes(1, want)));
    }
    private static void check(boolean b, String what) throws IOException { if (!b) throw new IOException("bad " + what); }

    private void sendApp(SSLSocket s) throws IOException { send(s, new Wire.Out().msg(20, new Wire.Out().msg(1, new Wire.Out().num(1, imeCounter).text(12, app)).msg(2, new Wire.Out().num(1, fieldCounter)))); }
    private void sendVolume(SSLSocket s) throws IOException { send(s, new Wire.Out().msg(50, new Wire.Out().text(3, "C06").num(6, 100).num(7, volume).num(8, muted ? 1 : 0))); }

    private void control(SSLSocket s) throws Exception {
        s.startHandshake(); say("connected");
        send(s, new Wire.Out().msg(1, new Wire.Out().num(1, 639).msg(2, new Wire.Out().text(1, "C06").text(2, "TCL").num(3, 1).text(4, "11").text(5, "com.google.android.tv.remote.service").text(6, "5.2"))));
        Thread ping = new Thread(() -> { try { for (int i = 1; ; i++) { Thread.sleep(5000); if (pings) send(s, new Wire.Out().msg(8, new Wire.Out().num(1, i))); } } catch (Exception e) { } }); ping.setDaemon(true); ping.start();
        while (true) {
            Wire.In m = Wire.read(s.getInputStream());
            if (m.has(1)) { say("features " + m.msg(1).num(1)); send(s, new Wire.Out().msg(2, new Wire.Out())); }
            else if (m.has(2)) { send(s, new Wire.Out().msg(40, new Wire.Out().num(1, on ? 1 : 0))); sendVolume(s); sendApp(s); }
            else if (m.has(9)) say("pong " + m.msg(9).num(1));
            else if (m.has(10)) { long k = m.msg(10).num(1), d = m.msg(10).num(2); say("key " + k + (d == 3 ? "" : d == 1 ? " hold" : " release"));
                if (d == 3 && (k == 24 || k == 25)) { volume = Math.max(0, Math.min(100, volume + (k == 24 ? 1 : -1))); muted = false; sendVolume(s); }
                if (d == 3 && k == 164) { muted = !muted; sendVolume(s); }
                if (d == 3 && k == 26) { on = !on; send(s, new Wire.Out().msg(40, new Wire.Out().num(1, on ? 1 : 0))); }
                if (d == 3 && k == 3) { app = "com.gathin.tvhome"; sendApp(s); }
            } else if (m.has(90)) { String l = m.msg(90).text(1); say("open " + l); if (l.startsWith("market://launch?id=")) { app = l.substring(19); sendApp(s); }
                if (app.contains("youtube")) { fieldCounter++; send(s, new Wire.Out().msg(22, new Wire.Out().msg(2, new Wire.Out().num(1, fieldCounter).text(6, "Search YouTube")))); }
            } else if (m.has(21)) { Wire.In e = m.msg(21), v = e.msg(3).msg(2); say("text " + v.text(3) + " @" + v.num(1) + "," + v.num(2) + " ime " + e.num(1) + "/" + e.num(2)); }
        }
    }

    public static void main(String[] a) throws Exception {
        FakeTv tv = new FakeTv(new File(a[0]), 6466, 6467); tv.echo = s -> { System.out.println(s); System.out.flush(); };
        System.out.println("FAKE TV READY"); Thread.sleep(Long.MAX_VALUE);
    }
}
