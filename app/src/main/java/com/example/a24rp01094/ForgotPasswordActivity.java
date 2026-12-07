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
import com.example.a24rp01094.ui.UiHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Allows a user who forgot their password to verify their username and registered full name
 * and set a new password.
 */
public class ForgotPasswordActivity extends AppCompatActivity {

    private TextInputLayout tilUsername, tilFullName, tilNewPassword, tilConfirmPassword;
    private TextInputEditText etUsername, etFullName, etNewPassword, etConfirmPassword;
    private TextView tvBanner;
    private ProgressBar pbForgot;
    private MaterialButton btnSubmit;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_forgot_password);
        UiHelper.applyRootInsets(this, R.id.main);

        tilUsername = findViewById(R.id.tilForgotUsername);
        tilFullName = findViewById(R.id.tilForgotFullName);
        tilNewPassword = findViewById(R.id.tilForgotNewPassword);
        tilConfirmPassword = findViewById(R.id.tilForgotConfirmPassword);
        etUsername = findViewById(R.id.etForgotUsername);
        etFullName = findViewById(R.id.etForgotFullName);
        etNewPassword = findViewById(R.id.etForgotNewPassword);
        etConfirmPassword = findViewById(R.id.etForgotConfirmPassword);
        tvBanner = findViewById(R.id.tvForgotBanner);
        pbForgot = findViewById(R.id.pbForgot);
        btnSubmit = findViewById(R.id.btnForgotSubmit);

        findViewById(R.id.btnBackForgot).setOnClickListener(v -> finish());
        btnSubmit.setOnClickListener(v -> validateAndReset());
    }

    private void validateAndReset() {
        tilUsername.setError(null);
        tilFullName.setError(null);
        tilNewPassword.setError(null);
        tilConfirmPassword.setError(null);
        tvBanner.setVisibility(View.GONE);

        String username = etUsername.getText() != null ? etUsername.getText().toString().trim() : "";
        String fullName = etFullName.getText() != null ? etFullName.getText().toString().trim() : "";
        String newPassword = etNewPassword.getText() != null ? etNewPassword.getText().toString() : "";
        String confirm = etConfirmPassword.getText() != null ? etConfirmPassword.getText().toString() : "";

        boolean valid = true;
        if (username.isEmpty()) {
            tilUsername.setError("Username is required");
            valid = false;
        }
        if (fullName.isEmpty()) {
            tilFullName.setError("Registered full name is required");
            valid = false;
        }
        if (!UiHelper.isValidPassword(newPassword)) {
            tilNewPassword.setError(UiHelper.PASSWORD_ERROR);
            valid = false;
        }
        if (!newPassword.equals(confirm)) {
            tilConfirmPassword.setError("Passwords do not match");
            valid = false;
        } else if (!UiHelper.isValidPassword(confirm)) {
            tilConfirmPassword.setError(UiHelper.PASSWORD_ERROR);
            valid = false;
        }
        if (!valid) return;

        UiHelper.hideKeyboard(this);
        btnSubmit.setEnabled(false);
        pbForgot.setVisibility(View.VISIBLE);

        executor.execute(() -> {
            try {
                JSONObject payload = new JSONObject();
                payload.put("username", username);
                payload.put("full_name", fullName);
                payload.put("new_password", newPassword);

                ApiClient.ApiResult result = ApiClient.postJson(
                        ApiConfig.FORGOT_PASSWORD,
                        null,
                        payload
                );
                mainHandler.post(() -> {
                    btnSubmit.setEnabled(true);
                    pbForgot.setVisibility(View.GONE);
                    if (!result.success) {
                        showBanner(false, result.message);
                        return;
                    }
                    Toast.makeText(this, result.message, Toast.LENGTH_LONG).show();
                    finish();
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    btnSubmit.setEnabled(true);
                    pbForgot.setVisibility(View.GONE);
                    showBanner(false, "Failed to send password reset request.");
                });
            }
        });
    }

    private void showBanner(boolean success, String message) {
        tvBanner.setText(message);
        tvBanner.setBackgroundColor(ContextCompat.getColor(
                this, success ? R.color.success_banner_bg : R.color.error_banner_bg));
        tvBanner.setTextColor(ContextCompat.getColor(
                this, success ? R.color.status_ready_fg : R.color.status_cancelled_fg));
        tvBanner.setVisibility(View.VISIBLE);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
