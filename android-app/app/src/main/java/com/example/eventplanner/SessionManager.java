package com.example.eventplanner;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

final class SessionManager {

    private static final String PREFS = "event_session";
    private static final String KEY_TOKEN = "auth_token";

    private SessionManager() {
    }

    static void saveToken(Context context, String token) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_TOKEN, token).apply();
    }

    static String getToken(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return prefs.getString(KEY_TOKEN, "");
    }

    static void clearToken(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        prefs.edit().remove(KEY_TOKEN).apply();
    }

    static boolean hasToken(Context context) {
        return !TextUtils.isEmpty(getToken(context));
    }
}

