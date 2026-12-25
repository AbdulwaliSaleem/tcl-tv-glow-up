package com.tvglowup.remote;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.net.Socket;
import java.nio.file.Files;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

/** Runs the app's own connection code against the pretend TV. */
final class LinkTest {
    static int passed, failed;
    static void ok(boolean b, String what) { if (b) passed++; else failed++; System.out.println((b ? "  pass  " : "  FAIL  ") + what); }
    static boolean wait(BooleanSupplier c, int ms) throws InterruptedException { for (int i = 0; i < ms / 10; i++) { if (c.getAsBoolean()) return true; Thread.sleep(10); } return c.getAsBoolean(); }
    static String hex(byte[] b) { StringBuilder s = new StringBuilder(); for (byte x : b) s.append(String.format("%02x", x)); return s.toString(); }

    static final class Seen implements TvLink.Events {
        final List<String> all = new CopyOnWriteArrayList<>(); volatile byte[] pin;
        public void onStatus(TvLink.Status s) { all.add(s.name()); } public void onPower(boolean on) { all.add("power " + on); }
        public void onVolume(int l, int m, boolean q) { all.add("volume " + l + "/" + m + (q ? " muted" : "")); } public void onApp(String p) { all.add("app " + p); }
        public void onTextField(String l) { all.add("field " + l); } public void onTv(X509Certificate c) { pin = Identity.fingerprint(c); }
        boolean has(String s) { return all.contains(s); }
    }

    public static void main(String[] args) throws Exception {
        if (args[0].equals("silent")) silent(); else if (args[0].equals("pings")) pings(); else main();
        System.out.println(args[0] + ": " + passed + " passed, " + failed + " failed"); System.exit(failed == 0 ? 0 : 1);
    }

    static File dir() throws IOException { return Files.createTempDirectory("link").toFile(); }
    static void known(FakeTv tv, Identity phone) { tv.phones.add(java.util.Arrays.toString(Identity.fingerprint(phone.cert))); }

    static void silent() throws Exception {
        File dir = dir(); Identity phone = Identity.loadOrCreate(new File(dir, "phone"), "phone"); Seen e = new Seen();
        FakeTv late = new FakeTv(new File(dir, "tv"), 0, 0); known(late, phone); late.pings = false;
        TvLink l4 = new TvLink(Socket::new, phone, late.remote.getLocalPort(), e); l4.start("127.0.0.1", null); ok(wait(() -> e.has("READY"), 6000), "connects");
        ok(wait(() -> e.all.lastIndexOf("CONNECTING") > e.all.indexOf("READY"), 18000), "notices a TV that went silent"); l4.shutdown();
    }

    static void pings() throws Exception {
        File dir = dir(); Identity phone = Identity.loadOrCreate(new File(dir, "phone"), "phone"); Seen e = new Seen(), m = new Seen();
        FakeTv tv = new FakeTv(new File(dir, "tv"), 0, 0); known(tv, phone);
        TvLink l = new TvLink(Socket::new, phone, tv.remote.getLocalPort(), e); l.start("127.0.0.1", null);
        TvLink moved = new TvLink(Socket::new, phone, tv.remote.getLocalPort(), m); moved.start("127.0.0.2", null); tv.say("x");
        ok(wait(() -> e.has("READY"), 6000), "connects"); moved.foundAt("127.0.0.1"); ok(wait(() -> m.has("READY"), 9000), "follows the TV to a new address: " + m.all);
        ok(wait(() -> tv.log.stream().filter(x -> x.startsWith("pong")).count() >= 6, 17000), "answers the TV's pings"); Thread.sleep(3000);
        ok(!e.all.subList(e.all.indexOf("READY"), e.all.size()).contains("CONNECTING"), "stays connected for longer than the quiet limit: " + e.all); l.shutdown(); moved.shutdown();
    }

    static void main() throws Exception {
        // Bytes worked out by hand from the protobuf rules, so this does not only check the code against itself.
        ok(hex(new Wire.Out().msg(10, new Wire.Out().num(1, 24).num(2, 3)).framed()).equals("0652040818" + "1003"), "volume-up press has the right bytes");
        ok(hex(new Wire.Out().num(1, 2).num(2, 200).msg(10, new Wire.Out().text(1, "atvremote").text(2, "x")).framed()).equals("15080210c801520e0a0961747672656d6f7465120178"), "pairing request has the right bytes");
        ok(hex(new Wire.Out().msg(90, new Wire.Out().text(1, "a://")).framed()).equals("09d205060a04613a2f2f"), "open-app message has the right bytes");
        byte[] longText = new byte[300]; ok(Wire.read(new ByteArrayInputStream(new Wire.Out().bytes(1, longText).framed())).bytes(1).length == 300, "long message survives a round trip");
        try { Wire.read(new ByteArrayInputStream(new byte[]{5, 0x0a, 0x7f, 1, 2, 3})); ok(false, "damaged message rejected"); } catch (IOException e) { ok(true, "damaged message rejected"); }

        File dir = dir(); File idFile = new File(dir, "phone");
        Identity phone = Identity.loadOrCreate(idFile, "phone"); ok(Identity.loadOrCreate(idFile, "phone").cert.equals(phone.cert), "phone key is saved and reused");
        FakeTv tv = new FakeTv(new File(dir, "tv"), 0, 0); int rp = tv.remote.getLocalPort(), pp = tv.pairing.getLocalPort(); TvLink.Dialer d = Socket::new;

        Seen a = new Seen(); TvLink link = new TvLink(d, phone, rp, a); link.start("127.0.0.1", null);
        ok(wait(() -> a.has("UNPAIRED"), 5000) && !a.has("READY"), "TV refuses a phone that is not paired: " + a.all);

        Pairing p = new Pairing(d, "127.0.0.1", pp, phone, "My phone"); String good = tv.code;
        String bad = (good.charAt(0) == 'A' ? "B" : "A") + good.substring(1);
        try { p.finish(bad); ok(false, "wrong code noticed"); } catch (Pairing.WrongCode e) { ok(true, "wrong code noticed on the phone"); }
        p.finish(good.toLowerCase()); p.close(); ok(tv.log.contains("paired"), "right code pairs, after a wrong one");

        link.start("127.0.0.1", null); ok(wait(() -> a.has("READY") && a.has("volume 23/100") && a.has("app com.gathin.tvhome"), 5000), "connects and learns volume and app: " + a.all);
        ok(tv.log.contains("features 615"), "agrees on features");
        link.press(24); link.press(19); link.holdStart(23); link.holdEnd(23);
        ok(wait(() -> tv.log.contains("key 23 release"), 2000) && tv.log.indexOf("key 24") < tv.log.indexOf("key 19") && tv.log.indexOf("key 19") < tv.log.indexOf("key 23 hold"), "presses and holds arrive in order");
        ok(wait(() -> a.has("volume 24/100"), 2000), "new volume comes back");
        link.open("com.google.android.youtube.tv"); ok(wait(() -> a.has("field Search YouTube") && a.has("app com.google.android.youtube.tv"), 2000) && tv.log.contains("open market://launch?id=com.google.android.youtube.tv"), "opens an app and notices its search box");
        link.type("Salah goals é"); ok(wait(() -> tv.log.contains("text Salah goals é @13,13 ime 5/10"), 2000), "types text into the right box");
        link.press(26); ok(wait(() -> a.has("power false"), 2000), "power state comes back");
        long t = System.nanoTime(); int n = 200; for (int i = 0; i < n; i++) link.press(20); long at = tv.log.stream().filter("key 20"::equals).count();
        ok(wait(() -> tv.log.stream().filter("key 20"::equals).count() == n, 3000), "200 fast presses all arrive (" + (System.nanoTime() - t) / 1000000 + " ms)");

        int before = a.all.size(); tv.dropAll(); ok(wait(() -> a.all.subList(before, a.all.size()).contains("READY"), 5000), "reconnects by itself: " + a.all.subList(before, a.all.size()));
        ok(!a.all.subList(before, a.all.size()).contains("OFFLINE"), "a short drop is not shown as 'TV off'");

        byte[] pin = a.pin; link.stop(); FakeTv other = new FakeTv(new File(dir, "tv2"), 0, 0); Seen b = new Seen(); other.phones.addAll(tv.phones);
        TvLink l2 = new TvLink(d, phone, other.remote.getLocalPort(), b); l2.start("127.0.0.1", pin); ok(wait(() -> b.has("CHANGED"), 5000) && !b.has("READY"), "refuses a different TV pretending to be yours: " + b.all); l2.shutdown();
        Seen c = new Seen(); TvLink l3 = new TvLink(d, phone, rp, c); l3.start("127.0.0.1", pin); ok(wait(() -> c.has("READY"), 5000), "accepts the paired TV again");
        tv.off(); ok(wait(() -> c.has("OFFLINE"), 8000), "TV switched off is noticed: " + c.all); l3.press(24); l3.shutdown(); link.shutdown();
    }
}
