package com.example.privatelauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

final class PinStore {
    private static final String PREFS = "private_launcher";
    private static final String SALT = "pin_salt";
    private static final String HASH = "pin_hash";
    private static final String APP_LOCK_SALT = "app_lock_pin_salt";
    private static final String APP_LOCK_HASH = "app_lock_pin_hash";
    private static final int ITERATIONS = 120_000;

    private PinStore() {}

    static boolean hasPin(Context context) {
        return hasPin(context, SALT, HASH);
    }

    static void setPin(Context context, char[] pin) throws GeneralSecurityException {
        setPin(context, pin, SALT, HASH);
    }

    static boolean hasAppLockPin(Context context) {
        return hasPin(context, APP_LOCK_SALT, APP_LOCK_HASH);
    }

    static void setAppLockPin(Context context, char[] pin) throws GeneralSecurityException {
        setPin(context, pin, APP_LOCK_SALT, APP_LOCK_HASH);
    }

    static boolean verifyAppLockPin(Context context, char[] pin) throws GeneralSecurityException {
        return verify(context, pin, APP_LOCK_SALT, APP_LOCK_HASH);
    }

    private static boolean hasPin(Context context, String saltKey, String hashKey) {
        SharedPreferences preferences = preferences(context);
        return preferences.contains(saltKey) && preferences.contains(hashKey);
    }

    private static void setPin(Context context, char[] pin, String saltKey, String hashKey)
            throws GeneralSecurityException {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        byte[] hash = derive(pin, salt);
        preferences(context).edit()
                .putString(saltKey, Base64.encodeToString(salt, Base64.NO_WRAP))
                .putString(hashKey, Base64.encodeToString(hash, Base64.NO_WRAP))
                .apply();
    }

    static boolean verify(Context context, char[] pin) throws GeneralSecurityException {
        return verify(context, pin, SALT, HASH);
    }

    private static boolean verify(Context context, char[] pin, String saltKey, String hashKey)
            throws GeneralSecurityException {
        SharedPreferences preferences = preferences(context);
        String encodedSalt = preferences.getString(saltKey, null);
        String encodedHash = preferences.getString(hashKey, null);
        if (encodedSalt == null || encodedHash == null) {
            return false;
        }
        byte[] salt = Base64.decode(encodedSalt, Base64.NO_WRAP);
        byte[] expected = Base64.decode(encodedHash, Base64.NO_WRAP);
        return MessageDigest.isEqual(expected, derive(pin, salt));
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static byte[] derive(char[] pin, byte[] salt) throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(pin, salt, ITERATIONS, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec)
                    .getEncoded();
        } finally {
            spec.clearPassword();
        }
    }
}
