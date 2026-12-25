package com.tvglowup.remote;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.security.GeneralSecurityException;
import java.security.cert.X509Certificate;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/** Keeps a connection to a paired TV open and sends it button presses. Events arrive on background threads. */
final class TvLink {
    static final int PORT = 6466;

    enum Status { CONNECTING, READY, OFFLINE, UNPAIRED, CHANGED }

    interface Events {
        void onStatus(Status state);
        void onPower(boolean on);
        void onVolume(int level, int max, boolean muted);
        void onApp(String packageName);
        void onTextField(String label);
        /** First good connection after pairing: remember this TV. */
        void onTv(X509Certificate cert);
    }

    /** Opens a plain, unconnected socket, on the Wi-Fi network when the phone has more than one. */
    interface Dialer { Socket open() throws IOException; }

    /** Something is there and answers, but it broke off while the two sides were introducing themselves. */
    static final class Refused extends IOException {
        Refused(Throwable cause) { super("the TV refused the connection", cause); }
    }

    // What this app can do, in the TV's numbering: ping, keys, typing, power state, volume state, opening apps.
    private static final long FEATURES = 1 | 2 | 4 | 32 | 64 | 512;
    private static final int START_LONG = 1, END_LONG = 2, SHORT = 3;
    /** The TV pings every 5 seconds, so 16 quiet seconds mean it is gone. */
    private static final int QUIET_MS = 16000;
    /** A press that waited longer than this (a Wi-Fi hiccup) is dropped, or ten volume steps would land at once. */
    private static final long STALE_NS = 1_500_000_000L;

    private final Dialer dialer;
    private final Identity me;
    private final Events events;
    private final int port;
    private final ExecutorService writer = Executors.newSingleThreadExecutor();
    private volatile Session session;

    TvLink(Dialer dialer, Identity me, int port, Events events) {
        this.dialer = dialer; this.me = me; this.port = port; this.events = events;
    }

    void start(String host, byte[] pin) {
        stop();
        session = new Session(host, pin);
        session.start();
    }

    void stop() {
        Session s = session;
        session = null;
        if (s != null) s.end();
    }

    void shutdown() { stop(); writer.shutdown(); }

    boolean ready() { Session s = session; return s != null && s.ready; }

    /** The TV answered at this address (it may have moved): use it and stop waiting. */
    void foundAt(String host) {
        Session s = session;
        if (s != null && !s.ready) s.retryAt(host);
    }

    void press(int key) { key(key, SHORT); }
    void holdStart(int key) { key(key, START_LONG); }
    void holdEnd(int key) { key(key, END_LONG); }

    private void key(int key, int how) {
        send(new Wire.Out().msg(10, new Wire.Out().num(1, key).num(2, how)), how == END_LONG);
    }

    /** Opens an app by its package name, or a link. */
    void open(String app) {
        String link = app.contains("://") ? app : "market://launch?id=" + app;
        send(new Wire.Out().msg(90, new Wire.Out().text(1, link)), false);
    }

    /** Types into the text box selected on the TV. */
    void type(String text) {
        Session s = session;
        if (s == null || text.isEmpty()) return;
        Wire.Out value = new Wire.Out().num(1, text.length()).num(2, text.length()).text(3, text);
        send(new Wire.Out().msg(21, new Wire.Out().num(1, s.imeCounter).num(2, s.fieldCounter)
                .msg(3, new Wire.Out().num(1, 1).msg(2, value))), false);
    }

    private void send(Wire.Out m, boolean always) {
        Session s = session;
        if (s != null && s.ready) s.write(m, always);
    }

    /** A TLS connection; the plain socket is closed if anything goes wrong on the way. */
    static SSLSocket connect(Dialer dialer, SSLSocketFactory tls, String host, int port, int quietMs) throws IOException {
        Socket plain = dialer.open();
        boolean answered = false;
        try {
            plain.setTcpNoDelay(true);
            plain.connect(new InetSocketAddress(host, port), 4000);
            answered = true;
            plain.setSoTimeout(quietMs);
            SSLSocket s = (SSLSocket) tls.createSocket(plain, host, port, true);
            s.setUseClientMode(true);
            s.startHandshake();
            return s;
        } catch (IOException | RuntimeException e) {
            plain.close();
            if (answered && e instanceof IOException && !(e instanceof SocketTimeoutException)) throw new Refused(e);
            throw e;
        }
    }

    private final class Session extends Thread {
        private final byte[] pin;
        private final Object nap = new Object();
        private String host;
        private boolean retry;
        private volatile SSLSocket socket;
        private volatile boolean ended;
        volatile boolean ready;
        volatile long imeCounter, fieldCounter;
        private Status told;

        Session(String host, byte[] pin) { super("tv-link"); this.host = host; this.pin = pin; }

        void end() {
            ended = true;
            ready = false;
            interrupt();
            // Closing a TLS socket can write to the network, which Android forbids on the main thread.
            final Socket s = socket;
            if (s != null) new Thread(() -> closeQuietly(s), "tv-close").start();
        }

        void retryAt(String h) {
            synchronized (nap) {
                if (h.equals(host) && told != Status.OFFLINE) return;
                host = h; retry = true; nap.notifyAll();
            }
        }

        @Override public void run() {
            int fails = 0, refusals = 0;
            tell(Status.CONNECTING);
            while (!ended) {
                Status why = Status.OFFLINE;
                boolean reached = false, greeted = false;
                String h;
                synchronized (nap) { h = host; retry = false; }
                try {
                    SSLSocket s = connect(dialer, me.sockets(pin), h, port, QUIET_MS);
                    socket = s;
                    reached = true;
                    if (ended) break;
                    while (!ended) {
                        boolean started = handle(Wire.read(s.getInputStream()), s);
                        greeted = true;
                        if (started) { fails = refusals = 0; ready = true; tell(Status.READY); }
                    }
                } catch (SocketTimeoutException e) {
                    // Went quiet: keep trying below.
                } catch (IOException e) {
                    // A TV that answers but hangs up before saying hello does not know this phone (any more).
                    // Anything else means it is off, asleep or on another network: keep trying below.
                    if (causedByChangedTv(e)) why = Status.CHANGED;
                    else if (e instanceof Refused || reached && !greeted) why = Status.UNPAIRED;
                } catch (GeneralSecurityException | RuntimeException e) {
                    // Keep trying below.
                } finally {
                    ready = false;
                    closeQuietly(socket);
                    socket = null;
                }
                if (ended) break;
                // A TV that is still starting up can cut a connection short, so believe a refusal only the third time.
                if (why != Status.OFFLINE && ++refusals > 2) { tell(why); break; }
                if (++fails > 1 && why == Status.OFFLINE) tell(Status.OFFLINE); else tell(Status.CONNECTING);   // one quick, quiet second try
                synchronized (nap) {
                    try { if (!retry) nap.wait(fails == 1 ? 300 : Math.min(1000L * fails, 5000)); } catch (InterruptedException e) { break; }
                }
            }
        }

        private void tell(Status s) {
            if (ended || told == s) return;
            told = s;
            events.onStatus(s);
        }

        /** @return true once the TV says it is ready for button presses. */
        private boolean handle(Wire.In m, SSLSocket s) throws IOException {
            if (m.has(1)) {                                   // hello: agree on features
                long agreed = FEATURES & m.msg(1).num(1);
                write(new Wire.Out().msg(1, new Wire.Out().num(1, agreed).msg(2, new Wire.Out()
                        .num(3, 1).text(4, "1").text(5, "atvremote").text(6, "1.0.0"))), true);
                events.onTv((X509Certificate) s.getSession().getPeerCertificates()[0]);
            } else if (m.has(2)) {
                write(new Wire.Out().msg(2, new Wire.Out().num(1, FEATURES)), true);
            } else if (m.has(8)) {
                write(new Wire.Out().msg(9, new Wire.Out().num(1, m.msg(8).num(1))), true);
            } else if (m.has(20)) {                           // another app or text box is in front
                Wire.In app = m.msg(20).msg(1), field = m.msg(20).msg(2);
                imeCounter = app.num(1);
                fieldCounter = field.num(1);
                if (!app.text(12).isEmpty()) events.onApp(app.text(12));
            } else if (m.has(21)) {
                if (imeCounter == 0) imeCounter = m.msg(21).num(1);
                if (fieldCounter == 0) fieldCounter = m.msg(21).num(2);
            } else if (m.has(22)) {                           // the TV wants typing
                Wire.In field = m.msg(22).msg(2);
                fieldCounter = field.num(1);
                events.onTextField(field.text(6));
            } else if (m.has(40)) {
                events.onPower(m.msg(40).num(1) != 0);
                return true;
            } else if (m.has(50)) {
                Wire.In v = m.msg(50);
                events.onVolume((int) v.num(7), (int) v.num(6), v.num(8) != 0);
            }
            return false;
        }

        void write(Wire.Out m, final boolean always) {
            final byte[] data = m.framed();
            final long asked = System.nanoTime();
            final SSLSocket s = socket;
            if (s == null) return;
            writer.execute(() -> {
                if (!always && System.nanoTime() - asked > STALE_NS) return;
                try {
                    s.getOutputStream().write(data);
                    s.getOutputStream().flush();
                } catch (IOException e) { closeQuietly(s); }   // the reading side notices and reconnects
            });
        }
    }

    private static boolean causedByChangedTv(Throwable e) {
        for (int i = 0; e != null && i < 8; e = e.getCause(), i++) if (e instanceof Identity.ChangedTv) return true;
        return false;
    }

    private static void closeQuietly(Socket s) {
        if (s != null) try { s.close(); } catch (IOException | RuntimeException ignored) { }
    }
}
