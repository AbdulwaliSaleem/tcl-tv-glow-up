package com.tvglowup.remote;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.Principal;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

import javax.net.ssl.KeyManager;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509ExtendedKeyManager;
import javax.net.ssl.X509TrustManager;

/**
 * This phone's own key and certificate. The TV remembers the certificate when the phone is paired and only
 * accepts button presses from phones it remembers. It is made on the phone and never leaves it.
 */
final class Identity {
    /** The TV on the other end is not the one this phone was paired with. */
    static final class ChangedTv extends CertificateException {
        ChangedTv() { super("this TV's certificate is not the paired one"); }
    }

    final PrivateKey key;
    final X509Certificate cert;

    private Identity(byte[] pkcs8, byte[] der) throws GeneralSecurityException {
        key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(pkcs8));
        cert = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(der));
    }

    static Identity loadOrCreate(File file, String name) throws IOException, GeneralSecurityException {
        if (file.exists()) {
            try (DataInputStream in = new DataInputStream(new FileInputStream(file))) {
                byte[] k = new byte[in.readInt()]; in.readFully(k);
                byte[] c = new byte[in.readInt()]; in.readFully(c);
                return new Identity(k, c);
            } catch (IOException | GeneralSecurityException | RuntimeException damaged) {
                // Fall through and make a new one; the phone then needs pairing again.
            }
        }
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
        g.initialize(2048);
        KeyPair pair = g.generateKeyPair();
        byte[] k = pair.getPrivate().getEncoded(), c = selfSigned(pair, name);
        Identity made = new Identity(k, c);
        File tmp = new File(file.getPath() + ".new");
        try (DataOutputStream out = new DataOutputStream(new FileOutputStream(tmp))) {
            out.writeInt(k.length); out.write(k);
            out.writeInt(c.length); out.write(c);
        }
        if (!tmp.renameTo(file) && !(file.delete() && tmp.renameTo(file))) throw new IOException("could not save the phone's key");
        return made;
    }

    /** @param pin fingerprint of the paired TV's key, or null while no TV is remembered yet. */
    SSLSocketFactory sockets(final byte[] pin) throws GeneralSecurityException {
        X509TrustManager trust = new X509TrustManager() {
            @Override public void checkClientTrusted(X509Certificate[] c, String type) throws CertificateException { throw new CertificateException(); }
            // TVs sign their own certificates, so there is no authority to ask. What protects the link is the pairing
            // code (it covers both certificates) and, from then on, this check that the TV is still the same one.
            @Override public void checkServerTrusted(X509Certificate[] c, String type) throws CertificateException {
                if (pin != null && !MessageDigest.isEqual(pin, fingerprint(c[0]))) throw new ChangedTv();
            }
            @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
        };
        SSLContext tls = SSLContext.getInstance("TLS");
        tls.init(new KeyManager[]{new OwnKey()}, new TrustManager[]{trust}, null);
        return tls.getSocketFactory();
    }

    static byte[] fingerprint(X509Certificate c) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(c.getPublicKey().getEncoded());
        } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }

    /** Always offers this phone's certificate, whatever issuers the TV says it wants. */
    private final class OwnKey extends X509ExtendedKeyManager {
        @Override public String[] getClientAliases(String type, Principal[] issuers) { return new String[]{"phone"}; }
        @Override public String chooseClientAlias(String[] types, Principal[] issuers, Socket s) { return "phone"; }
        @Override public String chooseEngineClientAlias(String[] types, Principal[] issuers, SSLEngine e) { return "phone"; }
        @Override public String[] getServerAliases(String type, Principal[] issuers) { return new String[]{"phone"}; }
        @Override public String chooseServerAlias(String type, Principal[] issuers, Socket s) { return "phone"; }
        @Override public String chooseEngineServerAlias(String type, Principal[] issuers, SSLEngine e) { return "phone"; }
        @Override public X509Certificate[] getCertificateChain(String alias) { return new X509Certificate[]{cert}; }
        @Override public PrivateKey getPrivateKey(String alias) { return key; }
    }

    // --- A minimal self-signed X.509 certificate (Android has no public class for making one from a plain key) ---

    private static byte[] selfSigned(KeyPair pair, String name) throws GeneralSecurityException {
        byte[] sha256Rsa = seq(tlv(0x06, new byte[]{0x2a, (byte) 0x86, 0x48, (byte) 0x86, (byte) 0xf7, 0x0d, 1, 1, 11}), tlv(0x05));
        byte[] who = seq(tlv(0x31, seq(tlv(0x06, new byte[]{0x55, 4, 3}), tlv(0x0c, name.getBytes(StandardCharsets.UTF_8)))));
        long now = System.currentTimeMillis(), day = 86400000L;
        byte[] ca = seq(tlv(0x06, new byte[]{0x55, 0x1d, 0x13}), tlv(0x01, new byte[]{-1}), tlv(0x04, seq(tlv(0x01, new byte[]{-1}), tlv(0x02, new byte[]{0}))));
        byte[] body = seq(
                tlv(0xa0, tlv(0x02, new byte[]{2})),
                tlv(0x02, new BigInteger(63, new SecureRandom()).add(BigInteger.ONE).toByteArray()),
                sha256Rsa, who,
                seq(time(now - 2 * day), time(now + 20 * 365 * day)),
                who, pair.getPublic().getEncoded(),
                tlv(0xa3, seq(ca)));
        Signature s = Signature.getInstance("SHA256withRSA");
        s.initSign(pair.getPrivate());
        s.update(body);
        return seq(body, sha256Rsa, tlv(0x03, new byte[]{0}, s.sign()));
    }

    private static byte[] time(long at) {
        SimpleDateFormat f = new SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return tlv(0x17, f.format(new Date(at)).getBytes(StandardCharsets.US_ASCII));
    }

    private static byte[] seq(byte[]... parts) { return tlv(0x30, parts); }

    private static byte[] tlv(int tag, byte[]... parts) {
        int n = 0;
        for (byte[] p : parts) n += p.length;
        ByteArrayOutputStream b = new ByteArrayOutputStream(n + 5);
        b.write(tag);
        if (n < 128) b.write(n);
        else if (n < 256) { b.write(0x81); b.write(n); }
        else { b.write(0x82); b.write(n >> 8); b.write(n); }
        for (byte[] p : parts) b.write(p, 0, p.length);
        return b.toByteArray();
    }
}
