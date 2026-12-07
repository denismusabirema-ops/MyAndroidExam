package com.example.a24rp01094.session;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Persists authenticated user profile, role, and signed API token.
 */
public class SessionManager {
    private static final String PREF_NAME = "print_centre_24rp01094_session";
    private static final String KEY_TOKEN = "token";
    private static final String KEY_USER_ID = "user_id";
    private static final String KEY_FULL_NAME = "full_name";
    private static final String KEY_USERNAME = "username";
    private static final String KEY_ROLE = "role";

    public static final String ROLE_REQUESTER = "staff_requester";
    public static final String ROLE_OPERATOR = "print_operator";

    private final SharedPreferences prefs;

    public SessionManager(Context context) {
        this.prefs = context.getApplicationContext()
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public void saveSession(String token, int userId, String fullName, String username, String role) {
        prefs.edit()
                .putString(KEY_TOKEN, token)
                .putInt(KEY_USER_ID, userId)
                .putString(KEY_FULL_NAME, fullName)
                .putString(KEY_USERNAME, username)
                .putString(KEY_ROLE, role)
                .apply();
    }

    public boolean isLoggedIn() {
        String token = getToken();
        return token != null && !token.isEmpty() && getUserId() > 0;
    }

    public String getToken() {
        return prefs.getString(KEY_TOKEN, "");
    }

    public int getUserId() {
        return prefs.getInt(KEY_USER_ID, -1);
    }

    public String getFullName() {
        return prefs.getString(KEY_FULL_NAME, "");
    }

    public String getUsername() {
        return prefs.getString(KEY_USERNAME, "");
    }

    public String getRole() {
        return prefs.getString(KEY_ROLE, "");
    }

    public boolean isOperator() {
        return ROLE_OPERATOR.equals(getRole());
    }

    public boolean isRequester() {
        return ROLE_REQUESTER.equals(getRole());
    }

    public void clearSession() {
        prefs.edit().clear().apply();
    }
}
