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
 * Allows a signed-in user (Staff Requester or Print Operator) to change their password.
 */
public class ChangePasswordActivity extends AppCompatActivity {

    private TextInputLayout tilCurrent, tilNew, tilConfirm;
    private TextInputEditText etCurrent, etNew, etConfirm;
    private TextView tvBanner;
    private ProgressBar pbChangePw;
    private MaterialButton btnSubmit;

    private SessionManager session;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);

        session = new SessionManager(this);
        if (!session.isLoggedIn()) {
            finish();
            return;
        }

        setContentView(R.layout.activity_change_password);
        UiHelper.applyRootInsets(this, R.id.main);

        TextView tvAccount = findViewById(R.id.tvChangePwAccount);
        tvAccount.setText(session.getFullName() + " (@" + session.getUsername() + ")");

        tilCurrent = findViewById(R.id.tilCurrentPassword);
        tilNew = findViewById(R.id.tilNewPassword);
        tilConfirm = findViewById(R.id.tilConfirmNewPassword);
        etCurrent = findViewById(R.id.etCurrentPassword);
        etNew = findViewById(R.id.etNewPassword);
        etConfirm = findViewById(R.id.etConfirmNewPassword);
        tvBanner = findViewById(R.id.tvChangePwBanner);
        pbChangePw = findViewById(R.id.pbChangePw);
        btnSubmit = findViewById(R.id.btnChangePwSubmit);

        findViewById(R.id.btnBackChangePw).setOnClickListener(v -> finish());
        btnSubmit.setOnClickListener(v -> validateAndChange());
    }

    private void validateAndChange() {
        tilCurrent.setError(null);
        tilNew.setError(null);
        tilConfirm.setError(null);
        tvBanner.setVisibility(View.GONE);

        String currentPw = etCurrent.getText() != null ? etCurrent.getText().toString() : "";
        String newPw = etNew.getText() != null ? etNew.getText().toString() : "";
        String confirmPw = etConfirm.getText() != null ? etConfirm.getText().toString() : "";

        boolean valid = true;
        if (currentPw.isEmpty()) {
            tilCurrent.setError("Current password is required");
            valid = false;
        } else if (!UiHelper.isValidPassword(currentPw)) {
            tilCurrent.setError(UiHelper.PASSWORD_ERROR);
            valid = false;
        }
        if (!UiHelper.isValidPassword(newPw)) {
            tilNew.setError(UiHelper.PASSWORD_ERROR);
            valid = false;
        } else if (newPw.equals(currentPw)) {
            tilNew.setError("New password must differ from current password");
            valid = false;
        }
        if (!newPw.equals(confirmPw)) {
            tilConfirm.setError("Passwords do not match");
            valid = false;
        } else if (!UiHelper.isValidPassword(confirmPw)) {
            tilConfirm.setError(UiHelper.PASSWORD_ERROR);
            valid = false;
        }
        if (!valid) return;

        UiHelper.hideKeyboard(this);
        btnSubmit.setEnabled(false);
        pbChangePw.setVisibility(View.VISIBLE);

        executor.execute(() -> {
            try {
                JSONObject payload = new JSONObject();
                payload.put("current_password", currentPw);
                payload.put("new_password", newPw);

                ApiClient.ApiResult result = ApiClient.postJson(
                        ApiConfig.CHANGE_PASSWORD,
                        session.getToken(),
                        payload
                );
                mainHandler.post(() -> {
                    btnSubmit.setEnabled(true);
                    pbChangePw.setVisibility(View.GONE);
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
                    pbChangePw.setVisibility(View.GONE);
                    showBanner(false, "Failed to update password.");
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
