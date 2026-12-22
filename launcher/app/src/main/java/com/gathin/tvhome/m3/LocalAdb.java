package com.gathin.tvhome.m3;

import android.content.Context;
import android.util.Base64;

import java.io.Closeable;
import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAKeyGenParameterSpec;
import java.security.spec.X509EncodedKeySpec;

/**
 * A minimal ADB client for the TV's own debugging port (127.0.0.1:5555), for the setup wizard's Home option B: the
 * launcher asks the TV, through ADB, for what an app can't do itself (be set as Home, Now Playing access). The TV shows
 * its own "Allow debugging?" prompt for this app's key the first time, and the wizard turns debugging off afterwards.
 *
 * Plain ADB over TCP only ("Network debugging", or USB debugging on TVs that also open port 5555). Android 11's
 * Wireless debugging needs TLS pairing with a code, which this doesn't do: connect() then says so (STLS).
 * The key is this app's own, kept in its private files; nothing leaves the TV.
 */
final class LocalAdb implements Closeable {
    private static final int CNXN = 0x4e584e43, AUTH = 0x48545541, OPEN = 0x4e45504f, OKAY = 0x59414b4f,
            CLSE = 0x45534c43, WRTE = 0x45545257, STLS = 0x534c5453;
    private static final int TOKEN = 1, SIGNATURE = 2, RSAPUBLICKEY = 3;
    /** ASN.1 DigestInfo prefix for SHA-1: adbd treats the 20-byte token as a SHA-1 digest. */
    private static final byte[] SHA1_INFO = {0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14};

    /** The TV refused plain ADB and asked for TLS: only Wireless debugging (with pairing) is on. */
    static final class TlsOnly extends IOException {
        TlsOnly() { super("TLS required"); }
    }

    private final Socket socket = new Socket();
    private DataInputStream in;
    private OutputStream out;
    private int nextId = 1;

    private static final class Msg {
        int cmd, arg0, arg1;
        byte[] data;
    }

    /**
     * Connects and authenticates. onPrompt runs (on this thread) when the TV is about to show its "Allow debugging?"
     * prompt, which is then waited for up to two minutes.
     */
    void connect(Context c, int port, Runnable onPrompt) throws IOException, GeneralSecurityException {
        KeyPair key = key(c);
        socket.connect(new InetSocketAddress("127.0.0.1", port), 3000);
        socket.setSoTimeout(10_000);
        in = new DataInputStream(socket.getInputStream());
        out = socket.getOutputStream();
        send(CNXN, 0x01000001, 256 * 1024, "host::\0".getBytes(StandardCharsets.US_ASCII));
        boolean signed = false, offered = false;
        while (true) {
            Msg m = read();
            if (m.cmd == CNXN) return;
            if (m.cmd == STLS) throw new TlsOnly();
            if (m.cmd != AUTH || m.arg0 != TOKEN) continue;
            if (!signed) {
                Signature s = Signature.getInstance("NONEwithRSA");
                s.initSign(key.getPrivate());
                s.update(SHA1_INFO);
                s.update(m.data);
                send(AUTH, SIGNATURE, 0, s.sign());
                signed = true;
            } else if (!offered) {                    // our key isn't known yet: offer it, the TV asks the person
                send(AUTH, RSAPUBLICKEY, 0, publicKey((RSAPublicKey) key.getPublic()));
                offered = true;
                if (onPrompt != null) onPrompt.run();
                socket.setSoTimeout(120_000);
            } else {
                throw new IOException("Debugging wasn't allowed");
            }
        }
    }

    /** Runs a shell command and returns what it printed. */
    String shell(String command) throws IOException {
        int local = nextId++, remote = 0;
        send(OPEN, local, 0, ("shell:" + command + "\0").getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        socket.setSoTimeout(30_000);
        while (true) {
            Msg m = read();
            if (m.arg1 != local) continue;
            if (m.cmd == OKAY) {
                remote = m.arg0;
            } else if (m.cmd == WRTE) {
                sb.append(new String(m.data, StandardCharsets.UTF_8));
                send(OKAY, local, m.arg0, new byte[0]);
            } else if (m.cmd == CLSE) {
                if (remote != 0) send(CLSE, local, remote, new byte[0]);
                return sb.toString();
            }
        }
    }

    @Override
    public void close() {
        try { socket.close(); } catch (IOException ignored) { }
    }

    private void send(int cmd, int arg0, int arg1, byte[] data) throws IOException {
        ByteBuffer b = ByteBuffer.allocate(24 + data.length).order(ByteOrder.LITTLE_ENDIAN);
        int sum = 0;
        for (byte x : data) sum += x & 0xff;
        b.putInt(cmd).putInt(arg0).putInt(arg1).putInt(data.length).putInt(sum).putInt(~cmd).put(data);
        out.write(b.array());
        out.flush();
    }

    private Msg read() throws IOException {
        byte[] h = new byte[24];
        in.readFully(h);
        ByteBuffer b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
        Msg m = new Msg();
        m.cmd = b.getInt();
        m.arg0 = b.getInt();
        m.arg1 = b.getInt();
        int len = b.getInt();
        if (len < 0 || len > 1024 * 1024) throw new IOException("Bad ADB message");
        m.data = new byte[len];
        in.readFully(m.data);
        return m;
    }

    /** This app's ADB key, made once (RSA 2048, as adb's own), in its private files. */
    private static KeyPair key(Context c) throws IOException, GeneralSecurityException {
        File priv = new File(c.getFilesDir(), "adbkey"), pub = new File(c.getFilesDir(), "adbkey.pub.der");
        KeyFactory kf = KeyFactory.getInstance("RSA");
        if (priv.exists() && pub.exists()) {
            PrivateKey p = kf.generatePrivate(new PKCS8EncodedKeySpec(Files.readAllBytes(priv.toPath())));
            return new KeyPair(kf.generatePublic(new X509EncodedKeySpec(Files.readAllBytes(pub.toPath()))), p);
        }
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
        g.initialize(new RSAKeyGenParameterSpec(2048, RSAKeyGenParameterSpec.F4));
        KeyPair k = g.generateKeyPair();
        Files.write(priv.toPath(), k.getPrivate().getEncoded());
        Files.write(pub.toPath(), k.getPublic().getEncoded());
        return k;
    }

    /** The public key in adbd's format: Android's RSAPublicKey struct, base64, then a name. */
    private static byte[] publicKey(RSAPublicKey k) {
        BigInteger n = k.getModulus(), w = BigInteger.ONE.shiftLeft(32);
        ByteBuffer b = ByteBuffer.allocate(4 + 4 + 256 + 256 + 4).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(64);
        b.putInt(w.subtract(n.mod(w).modInverse(w)).intValue());          // -1 / n[0] mod 2^32
        for (int i = 0; i < 64; i++) b.putInt(n.shiftRight(32 * i).mod(w).intValue());
        BigInteger rr = BigInteger.ONE.shiftLeft(4096).mod(n);              // (2^2048)^2 mod n
        for (int i = 0; i < 64; i++) b.putInt(rr.shiftRight(32 * i).mod(w).intValue());
        b.putInt(k.getPublicExponent().intValue());
        String s = Base64.encodeToString(b.array(), Base64.NO_WRAP) + " M3Home@tv\0";
        return s.getBytes(StandardCharsets.US_ASCII);
    }
}
