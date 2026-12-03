package br.com.apexgestor.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Map;
import java.util.regex.Pattern;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

@CapacitorPlugin(name = "ApexSecureStorage")
public class ApexSecureStoragePlugin extends Plugin {

    private static final String ANDROID_KEYSTORE = "AndroidKeyStore";
    private static final String KEY_ALIAS = "br.com.apexgestor.app.secure_storage.aes_gcm_v1";
    private static final String PREFS_NAME = "apex_secure_storage_v1";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_TAG_LENGTH_BITS = 128;
    private static final Pattern VALID_KEY_PATTERN = Pattern.compile("^apex\\.[a-zA-Z0-9._-]{1,64}$");

    private SharedPreferences getPrefs() {
        return getContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private String requireValidKey(PluginCall call) {
        String key = call.getString("key");
        if (key == null || !VALID_KEY_PATTERN.matcher(key).matches()) {
            call.reject("Chave de armazenamento invalida.");
            return null;
        }
        return key;
    }

    private synchronized SecretKey getOrCreateSecretKey() throws Exception {
        KeyStore keyStore = KeyStore.getInstance(ANDROID_KEYSTORE);
        keyStore.load(null);

        if (keyStore.containsAlias(KEY_ALIAS)) {
            KeyStore.Entry entry = keyStore.getEntry(KEY_ALIAS, null);
            if (entry instanceof KeyStore.SecretKeyEntry) {
                return ((KeyStore.SecretKeyEntry) entry).getSecretKey();
            }
        }

        KeyGenerator keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE);
        KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build();
        keyGenerator.init(spec);
        return keyGenerator.generateKey();
    }

    private String encrypt(String plaintext) throws Exception {
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey());
        byte[] iv = cipher.getIV();
        byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

        ByteBuffer buffer = ByteBuffer.allocate(4 + iv.length + ciphertext.length);
        buffer.putInt(iv.length);
        buffer.put(iv);
        buffer.put(ciphertext);
        return Base64.encodeToString(buffer.array(), Base64.NO_WRAP);
    }

    private String decrypt(String encoded) throws Exception {
        byte[] raw = Base64.decode(encoded, Base64.NO_WRAP);
        ByteBuffer buffer = ByteBuffer.wrap(raw);
        if (buffer.remaining() < 4) {
            throw new IllegalArgumentException("Payload criptografado invalido.");
        }
        int ivLength = buffer.getInt();
        if (ivLength < 12 || ivLength > 32 || buffer.remaining() <= ivLength) {
            throw new IllegalArgumentException("IV invalido no payload criptografado.");
        }
        byte[] iv = new byte[ivLength];
        buffer.get(iv);
        byte[] ciphertext = new byte[buffer.remaining()];
        buffer.get(ciphertext);

        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
        byte[] plaintext = cipher.doFinal(ciphertext);
        return new String(plaintext, StandardCharsets.UTF_8);
    }

    @PluginMethod
    public void isAvailable(PluginCall call) {
        try {
            getOrCreateSecretKey();
            JSObject result = new JSObject();
            result.put("available", true);
            call.resolve(result);
        } catch (Exception ex) {
            JSObject result = new JSObject();
            result.put("available", false);
            result.put("reason", ex.getMessage());
            call.resolve(result);
        }
    }

    @PluginMethod
    public void getItem(PluginCall call) {
        String key = requireValidKey(call);
        if (key == null) {
            return;
        }
        try {
            String encoded = getPrefs().getString(key, null);
            JSObject result = new JSObject();
            if (encoded == null) {
                result.put("value", null);
                call.resolve(result);
                return;
            }
            result.put("value", decrypt(encoded));
            call.resolve(result);
        } catch (Exception ex) {
            call.reject("Falha ao descriptografar chave no Android Keystore: " + ex.getMessage(), ex);
        }
    }

    @PluginMethod
    public void setItem(PluginCall call) {
        String key = requireValidKey(call);
        if (key == null) {
            return;
        }
        String value = call.getString("value", "");
        try {
            String encoded = encrypt(value == null ? "" : value);
            boolean committed = getPrefs().edit().putString(key, encoded).commit();
            if (!committed) {
                call.reject("Falha ao persistir chave segura.");
                return;
            }
            JSObject result = new JSObject();
            result.put("ok", true);
            call.resolve(result);
        } catch (Exception ex) {
            call.reject("Falha ao criptografar chave no Android Keystore: " + ex.getMessage(), ex);
        }
    }

    @PluginMethod
    public void removeItem(PluginCall call) {
        String key = requireValidKey(call);
        if (key == null) {
            return;
        }
        getPrefs().edit().remove(key).commit();
        JSObject result = new JSObject();
        result.put("ok", true);
        call.resolve(result);
    }

    @PluginMethod
    public void clear(PluginCall call) {
        SharedPreferences prefs = getPrefs();
        SharedPreferences.Editor editor = prefs.edit();
        for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            if (entry.getKey().startsWith("apex.")) {
                editor.remove(entry.getKey());
            }
        }
        editor.commit();
        JSObject result = new JSObject();
        result.put("ok", true);
        call.resolve(result);
    }
}
