package ru.nekovia.tv;

import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

final class Secrets {
    private static final String ALIAS = "familynet_ha_token_v1";
    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore"); ks.load(null);
        if (!ks.containsAlias(ALIAS)) {
            KeyGenerator gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            gen.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            gen.generateKey();
        }
        return (SecretKey)ks.getKey(ALIAS, null);
    }
    static String read(SharedPreferences prefs) { return read(prefs, "token_encrypted"); }
    static String read(SharedPreferences prefs, String entry) {
        try {
            String data = prefs.getString(entry, "");
            if (data.isEmpty()) return "";
            String[] parts = data.split(":", 2);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)));
            return new String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) { return ""; }
    }
    static boolean commitHa(SharedPreferences.Editor editor, String credential) {
        try {
            if(credential.isEmpty())editor.remove(HaCredentials.ENTRY);
            else {
                Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key());
                byte[] encrypted=cipher.doFinal(credential.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                editor.putString(HaCredentials.ENTRY,Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP)+":"+Base64.encodeToString(encrypted,Base64.NO_WRAP));
            }
            return editor.remove("token_encrypted").remove("ha_refresh_encrypted").commit();
        }catch(Exception e){return false;}
    }
    static boolean write(SharedPreferences prefs, String token) { return write(prefs, "token_encrypted", token); }
    static boolean write(SharedPreferences prefs, String entry, String token) {
        if (token.isEmpty()) { prefs.edit().remove(entry).apply(); return true; }
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding"); cipher.init(Cipher.ENCRYPT_MODE, key());
            byte[] encrypted = cipher.doFinal(token.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            prefs.edit().putString(entry, Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP)+":"+Base64.encodeToString(encrypted, Base64.NO_WRAP)).apply();
            return true;
        } catch (Exception e) { return false; }
    }
}
