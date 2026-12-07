package com.example.a24rp01094;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

import com.example.a24rp01094.config.ApiConfig;
import com.example.a24rp01094.network.ApiClient;
import com.example.a24rp01094.session.SessionManager;
import com.example.a24rp01094.ui.UiHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Shared sign-in activity for both Staff Requesters and Print Operators.
 */
public class LoginActivity extends AppCompatActivity {

    private TextInputLayout tilUsername, tilPassword;
    private TextInputEditText etUsername, etPassword;
    private TextView tvLoginError, tvEndpointInfo;
    private MaterialButton btnSignIn;
    private ProgressBar pbLogin;

    private SessionManager session;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);

        session = new SessionManager(this);
        if (session.isLoggedIn()) {
            navigateToDashboard();
            return;
        }

        setContentView(R.layout.activity_login);
        UiHelper.applyRootInsets(this, R.id.main);

        tilUsername = findViewById(R.id.tilUsername);
        tilPassword = findViewById(R.id.tilPassword);
        etUsername = findViewById(R.id.etUsername);
        etPassword = findViewById(R.id.etPassword);
        tvLoginError = findViewById(R.id.tvLoginError);
        tvEndpointInfo = findViewById(R.id.tvEndpointInfo);
        btnSignIn = findViewById(R.id.btnSignIn);
        pbLogin = findViewById(R.id.pbLogin);

        tvEndpointInfo.setText(R.string.brand_subtitle);

        btnSignIn.setOnClickListener(v -> attemptLogin());
        findViewById(R.id.btnForgotPassword).setOnClickListener(v ->
                startActivity(new Intent(this, ForgotPasswordActivity.class)));
    }

    private void attemptLogin() {
        tilUsername.setError(null);
        tilPassword.setError(null);
        tvLoginError.setVisibility(View.GONE);

        String username = etUsername.getText() != null ? etUsername.getText().toString().trim() : "";
        String password = etPassword.getText() != null ? etPassword.getText().toString() : "";

        boolean valid = true;
        if (username.isEmpty()) {
            tilUsername.setError("Please enter your username");
            valid = false;
        }
        if (password.isEmpty()) {
            tilPassword.setError("Please enter your password");
            valid = false;
        } else if (!UiHelper.isValidPassword(password)) {
            tilPassword.setError(UiHelper.PASSWORD_ERROR);
            valid = false;
        }
        if (!valid) return;

        UiHelper.hideKeyboard(this);
        setLoading(true);
        executor.execute(() -> {
            try {
                JSONObject payload = new JSONObject();
                payload.put("username", username);
                payload.put("password", password);

                ApiClient.ApiResult result = ApiClient.postJson(ApiConfig.LOGIN, null, payload);
                mainHandler.post(() -> handleLoginResult(result));
            } catch (Exception e) {
                mainHandler.post(() -> {
                    setLoading(false);
                    showError("Failed to prepare login request.");
                });
            }
        });
    }

    private void handleLoginResult(ApiClient.ApiResult result) {
        setLoading(false);
        if (!result.success || result.data == null) {
            showError(result.message);
            return;
        }

        JSONObject userObj = result.data.optJSONObject("user");
        String token = result.data.optString("token", "");
        if (userObj == null || token.isEmpty()) {
            showError("Incomplete login response from server.");
            return;
        }

        session.saveSession(
                token,
                userObj.optInt("user_id", -1),
                userObj.optString("full_name", ""),
                userObj.optString("username", ""),
                userObj.optString("role", "")
        );

        Toast.makeText(this, "Welcome, " + session.getFullName(), Toast.LENGTH_SHORT).show();
        navigateToDashboard();
    }

    private void navigateToDashboard() {
        Intent intent = new Intent(this, DashboardActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void setLoading(boolean loading) {
        btnSignIn.setEnabled(!loading);
        pbLogin.setVisibility(loading ? View.VISIBLE : View.GONE);
    }

    private void showError(String message) {
        tvLoginError.setText(message);
        tvLoginError.setVisibility(View.VISIBLE);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
