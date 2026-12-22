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
    private static final int ITERATIONS = 120_000;

    private PinStore() {}

    static boolean hasPin(Context context) {
        return preferences(context).contains(HASH);
    }

    static void setPin(Context context, char[] pin) throws GeneralSecurityException {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        byte[] hash = derive(pin, salt);
        preferences(context).edit()
                .putString(SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
                .putString(HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
                .apply();
    }

    static boolean verify(Context context, char[] pin) throws GeneralSecurityException {
        SharedPreferences preferences = preferences(context);
        String encodedSalt = preferences.getString(SALT, null);
        String encodedHash = preferences.getString(HASH, null);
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
