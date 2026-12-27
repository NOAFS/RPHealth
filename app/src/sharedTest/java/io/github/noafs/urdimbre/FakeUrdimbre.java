package io.github.noafs.urdimbre;

import android.content.ContentProvider;
import android.content.ContentProviderClient;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Una Urdimbre de mentira escrita solo a partir de su contrato, docs/game.md. En los teléfonos virtuales es otra app,
 * con su propio proceso, y por eso está en Java: allí no tiene la biblioteca de Kotlin.
 * Los métodos que empiezan por «test_» hacen lo que en la app de verdad hace la persona.
 */
public class FakeUrdimbre extends ContentProvider {
    /** Si no es null, se contesta siempre con este error. */
    public String failure;
    public String days = "{}";
    private boolean isWaiting;
    private String paired;
    private String caller;
    private KeyPair pair;
    private byte[] nonce;
    private byte[] commitment;
    private byte[] toGame;
    private byte[] toUrdimbre;
    private String code;

    @Override public boolean onCreate() { return true; }

    @Override public Bundle call(String method, String arg, Bundle extras) {
        try {
            switch (method) {
                case "test_start": isWaiting = true; paired = null; code = null; return new Bundle();
                case "test_code": return text("code", code);
                case "test_accept": paired = caller; isWaiting = false; return new Bundle();
                case "test_days": days = arg; return new Bundle();
                case "test_forget": paired = null; return new Bundle();
                case "test_state": return text("state", readState(arg));
                default: return answer(method, extras);
            }
        } catch (Exception e) {
            return error("failed");
        }
    }

    private Bundle answer(String method, Bundle extras) throws Exception {
        if (failure != null) return error(failure);
        if (extras.getInt("version") != 1) return error("bad_request");
        String name = getCallingPackage();
        switch (method) {
            case "pair_start": {
                if (!isWaiting) return error("not_pairing");
                commitment = extras.getByteArray("commitment");
                if (commitment == null || commitment.length != 32) return error("bad_request");
                caller = name;
                KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
                generator.initialize(new ECGenParameterSpec("secp256r1"));
                pair = generator.generateKeyPair();
                nonce = random(16);
                Bundle answer = ok();
                answer.putByteArray("key", pair.getPublic().getEncoded());
                answer.putByteArray("nonce", nonce);
                return answer;
            }
            case "pair_finish": {
                if (!isWaiting || !same(name, caller)) return error("not_pairing");
                byte[] key = extras.getByteArray("key");
                byte[] theirs = extras.getByteArray("nonce");
                if (!Arrays.equals(commitment, sha256(utf8("urdimbre game 1 commitment"), key, theirs))) return error("bad_request");
                KeyAgreement agreement = KeyAgreement.getInstance("ECDH");
                agreement.init(pair.getPrivate());
                agreement.doPhase(KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(key)), true);
                byte[] transcript = sha256(commitment, key, theirs, pair.getPublic().getEncoded(), nonce);
                byte[] secret = hmac(transcript, agreement.generateSecret());
                toGame = hmac(secret, join(utf8("urdimbre game 1 to game"), new byte[] {1}));
                toUrdimbre = hmac(secret, join(utf8("urdimbre game 1 to urdimbre"), new byte[] {1}));
                BigInteger number = new BigInteger(1, Arrays.copyOf(sha256(utf8("urdimbre game 1 code"), transcript), 8));
                code = String.format("%06d", number.mod(BigInteger.valueOf(1_000_000)).intValue());
                return stateOf("waiting");
            }
            case "pair_status":
                if (same(name, paired)) return stateOf("accepted");
                return isWaiting && code != null ? stateOf("waiting") : error("not_pairing");
            case "days": {
                if (!same(name, paired)) return error("not_paired");
                byte[] iv = random(12);
                Bundle answer = ok();
                answer.putByteArray("data", join(iv, cipher(Cipher.ENCRYPT_MODE, toGame, iv, "days", extras.getByteArray("request")).doFinal(utf8(days))));
                return answer;
            }
            default:
                return error("not_paired");
        }
    }

    /** Pregunta al juego [game] cómo va. Devuelve su mensaje descifrado o su error. */
    private String readState(String game) throws Exception {
        byte[] request = random(16);
        Bundle extras = ok();
        extras.putByteArray("request", request);
        ContentProviderClient client = getContext().getContentResolver().acquireUnstableContentProviderClient(Uri.parse("content://" + game + ".urdimbre"));
        if (client == null) return "no client";
        Bundle answer = client.call("state", null, extras);
        client.close();
        if (answer.getString("error") != null) return answer.getString("error");
        byte[] data = answer.getByteArray("data");
        byte[] iv = Arrays.copyOf(data, 12);
        return new String(cipher(Cipher.DECRYPT_MODE, toUrdimbre, iv, "state", request).doFinal(data, 12, data.length - 12), StandardCharsets.UTF_8);
    }

    private static boolean same(String a, String b) { return a != null && a.equals(b); }
    private static Bundle ok() { Bundle b = new Bundle(); b.putInt("version", 1); return b; }
    private static Bundle error(String code) { Bundle b = ok(); b.putString("error", code); return b; }
    private static Bundle stateOf(String state) { Bundle b = ok(); b.putString("state", state); return b; }
    private static Bundle text(String key, String value) { Bundle b = new Bundle(); b.putString(key, value); return b; }
    private static byte[] utf8(String text) { return text.getBytes(StandardCharsets.UTF_8); }
    private static byte[] random(int size) { byte[] b = new byte[size]; new SecureRandom().nextBytes(b); return b; }

    private static byte[] join(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) out.write(part, 0, part.length);
        return out.toByteArray();
    }

    private static byte[] sha256(byte[]... parts) throws Exception { return MessageDigest.getInstance("SHA-256").digest(join(parts)); }

    private static byte[] hmac(byte[] key, byte[] data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data);
    }

    private static Cipher cipher(int mode, byte[] key, byte[] iv, String method, byte[] request) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        cipher.updateAAD(join(utf8("urdimbre game 1 " + method), request));
        return cipher;
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) { return null; }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { return 0; }
}
