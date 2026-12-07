package com.example.a24rp01094;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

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
 * Allows a signed-in Print Operator to register/assign a new Staff Requester account.
 */
public class RegisterRequesterActivity extends AppCompatActivity {

    private TextInputLayout tilFullName, tilUsername, tilPassword, tilConfirmPassword;
    private TextInputEditText etFullName, etUsername, etPassword, etConfirmPassword;
    private TextView tvRegBanner;
    private ProgressBar pbRegister;
    private MaterialButton btnRegisterSubmit;

    private SessionManager session;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);

        session = new SessionManager(this);
        if (!session.isLoggedIn() || !session.isOperator()) {
            Toast.makeText(this, "Only print operators can register staff requesters.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        setContentView(R.layout.activity_register_requester);
        UiHelper.applyRootInsets(this, R.id.main);

        tilFullName = findViewById(R.id.tilRegFullName);
        tilUsername = findViewById(R.id.tilRegUsername);
        tilPassword = findViewById(R.id.tilRegPassword);
        tilConfirmPassword = findViewById(R.id.tilRegConfirmPassword);
        etFullName = findViewById(R.id.etRegFullName);
        etUsername = findViewById(R.id.etRegUsername);
        etPassword = findViewById(R.id.etRegPassword);
        etConfirmPassword = findViewById(R.id.etRegConfirmPassword);
        tvRegBanner = findViewById(R.id.tvRegBanner);
        pbRegister = findViewById(R.id.pbRegister);
        btnRegisterSubmit = findViewById(R.id.btnRegisterSubmit);

        findViewById(R.id.btnBackRegister).setOnClickListener(v -> finish());
        btnRegisterSubmit.setOnClickListener(v -> validateAndRegister());
    }

    private void validateAndRegister() {
        tilFullName.setError(null);
        tilUsername.setError(null);
        tilPassword.setError(null);
        tilConfirmPassword.setError(null);
        tvRegBanner.setVisibility(View.GONE);

        String fullName = etFullName.getText() != null ? etFullName.getText().toString().trim() : "";
        String username = etUsername.getText() != null ? etUsername.getText().toString().trim() : "";
        String password = etPassword.getText() != null ? etPassword.getText().toString() : "";
        String confirm = etConfirmPassword.getText() != null ? etConfirmPassword.getText().toString() : "";

        boolean valid = true;
        if (fullName.isEmpty()) {
            tilFullName.setError("Full name is required");
            valid = false;
        }
        if (!username.matches("^[a-zA-Z0-9_.\\-]{3,50}$")) {
            tilUsername.setError("3-50 chars: letters, numbers, '.', '_', '-'");
            valid = false;
        }
        if (!UiHelper.isValidPassword(password)) {
            tilPassword.setError(UiHelper.PASSWORD_ERROR);
            valid = false;
        }
        if (!password.equals(confirm)) {
            tilConfirmPassword.setError("Passwords do not match");
            valid = false;
        } else if (!UiHelper.isValidPassword(confirm)) {
            tilConfirmPassword.setError(UiHelper.PASSWORD_ERROR);
            valid = false;
        }
        if (!valid) return;

        UiHelper.hideKeyboard(this);
        btnRegisterSubmit.setEnabled(false);
        pbRegister.setVisibility(View.VISIBLE);

        executor.execute(() -> {
            try {
                JSONObject payload = new JSONObject();
                payload.put("full_name", fullName);
                payload.put("username", username);
                payload.put("password", password);

                ApiClient.ApiResult result = ApiClient.postJson(
                        ApiConfig.REGISTER_REQUESTER,
                        session.getToken(),
                        payload
                );
                mainHandler.post(() -> handleResult(result, fullName, username));
            } catch (Exception e) {
                mainHandler.post(() -> {
                    btnRegisterSubmit.setEnabled(true);
                    pbRegister.setVisibility(View.GONE);
                    showBanner(false, "Failed to send registration request.");
                });
            }
        });
    }

    private void handleResult(ApiClient.ApiResult result, String fullName, String username) {
        btnRegisterSubmit.setEnabled(true);
        pbRegister.setVisibility(View.GONE);

        if (!result.success) {
            showBanner(false, result.message);
            return;
        }

        showBanner(true, "Registered staff requester '" + fullName + "' (@" + username + "). They can now sign in from the login screen.");
        etFullName.setText("");
        etUsername.setText("");
        etPassword.setText("");
        etConfirmPassword.setText("");
        Toast.makeText(this, "Staff requester created!", Toast.LENGTH_SHORT).show();
    }

    private void showBanner(boolean success, String message) {
        tvRegBanner.setText(message);
        tvRegBanner.setBackgroundColor(ContextCompat.getColor(
                this, success ? R.color.success_banner_bg : R.color.error_banner_bg));
        tvRegBanner.setTextColor(ContextCompat.getColor(
                this, success ? R.color.status_ready_fg : R.color.status_cancelled_fg));
        tvRegBanner.setVisibility(View.VISIBLE);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
