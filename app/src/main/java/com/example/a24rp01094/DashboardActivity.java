package com.example.a24rp01094;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

import com.example.a24rp01094.config.ApiConfig;
import com.example.a24rp01094.network.ApiClient;
import com.example.a24rp01094.session.SessionManager;
import com.example.a24rp01094.ui.UiHelper;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Single shared dashboard activity reached by both roles after login.
 * Dynamically reveals role-permitted actions and live job summary counters.
 */
public class DashboardActivity extends AppCompatActivity {

    private SessionManager session;
    private TextView tvUserFullName, tvRoleBadge, tvUsernameSub;
    private TextView tvCountPending, tvCountInProgress, tvCountReady;
    private TextView tvCancelledCardTitle, tvConnectionErrorMsg;
    private TextView tvDeskHighlightTitle, tvDeskHighlightBody;
    private MaterialCardView cardConnectionError, cardDeskHighlight;
    private ProgressBar pbDashboard;
    private LinearLayout layoutRequesterActions, layoutOperatorActions, layoutQueueDistributionBar;
    private View barDistPending, barDistProgress, barDistReady;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);

        session = new SessionManager(this);
        if (!session.isLoggedIn()) {
            redirectToLogin();
            return;
        }

        setContentView(R.layout.activity_dashboard);
        UiHelper.applyRootInsets(this, R.id.main);

        tvUserFullName = findViewById(R.id.tvUserFullName);
        tvRoleBadge = findViewById(R.id.tvRoleBadge);
        tvUsernameSub = findViewById(R.id.tvUsernameSub);
        tvCountPending = findViewById(R.id.tvCountPending);
        tvCountInProgress = findViewById(R.id.tvCountInProgress);
        tvCountReady = findViewById(R.id.tvCountReady);
        tvCancelledCardTitle = findViewById(R.id.tvCancelledCardTitle);
        tvConnectionErrorMsg = findViewById(R.id.tvConnectionErrorMsg);
        tvDeskHighlightTitle = findViewById(R.id.tvDeskHighlightTitle);
        tvDeskHighlightBody = findViewById(R.id.tvDeskHighlightBody);
        cardConnectionError = findViewById(R.id.cardConnectionError);
        cardDeskHighlight = findViewById(R.id.cardDeskHighlight);
        cardDeskHighlight.setOnClickListener(v ->
                startActivity(new Intent(this, JobListActivity.class)));
        pbDashboard = findViewById(R.id.pbDashboard);
        layoutRequesterActions = findViewById(R.id.layoutRequesterActions);
        layoutOperatorActions = findViewById(R.id.layoutOperatorActions);
        layoutQueueDistributionBar = findViewById(R.id.layoutQueueDistributionBar);
        barDistPending = findViewById(R.id.barDistPending);
        barDistProgress = findViewById(R.id.barDistProgress);
        barDistReady = findViewById(R.id.barDistReady);

        tvUserFullName.setText(session.getFullName());
        tvUsernameSub.setText("@" + session.getUsername());
        tvRoleBadge.setText(session.isOperator()
                ? getString(R.string.role_operator_label)
                : getString(R.string.role_requester_label));

        if (session.isOperator()) {
            layoutOperatorActions.setVisibility(View.VISIBLE);
            layoutRequesterActions.setVisibility(View.GONE);
        } else {
            layoutRequesterActions.setVisibility(View.VISIBLE);
            layoutOperatorActions.setVisibility(View.GONE);
        }

        findViewById(R.id.btnRefreshDashboard).setOnClickListener(v -> fetchSummary());
        findViewById(R.id.btnRetryDashboard).setOnClickListener(v -> fetchSummary());
        findViewById(R.id.btnLogout).setOnClickListener(v -> confirmLogout());

        // Staff requester cards
        findViewById(R.id.cardSubmitJob).setOnClickListener(v ->
                startActivity(new Intent(this, JobFormActivity.class)));
        findViewById(R.id.cardMyJobs).setOnClickListener(v ->
                startActivity(new Intent(this, JobListActivity.class)));

        // Print operator cards
        findViewById(R.id.cardOperatorQueue).setOnClickListener(v ->
                startActivity(new Intent(this, JobListActivity.class)));
        findViewById(R.id.cardCancelledHistory).setOnClickListener(v ->
                startActivity(new Intent(this, CancelledHistoryActivity.class)));
        findViewById(R.id.cardRegisterRequester).setOnClickListener(v ->
                startActivity(new Intent(this, RegisterRequesterActivity.class)));
        findViewById(R.id.cardChangePassword).setOnClickListener(v ->
                startActivity(new Intent(this, ChangePasswordActivity.class)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (session.isLoggedIn()) {
            fetchSummary();
        }
    }

    private void fetchSummary() {
        cardConnectionError.setVisibility(View.GONE);
        pbDashboard.setVisibility(View.VISIBLE);

        executor.execute(() -> {
            ApiClient.ApiResult result = ApiClient.getJson(
                    ApiConfig.DASHBOARD_SUMMARY,
                    session.getToken()
            );
            mainHandler.post(() -> handleSummaryResult(result));
        });
    }

    private void handleSummaryResult(ApiClient.ApiResult result) {
        pbDashboard.setVisibility(View.GONE);
        if (result.unauthorized) {
            Toast.makeText(this, "Session expired. Please sign in again.", Toast.LENGTH_LONG).show();
            session.clearSession();
            redirectToLogin();
            return;
        }
        if (!result.success || result.data == null) {
            tvConnectionErrorMsg.setText(result.message);
            cardConnectionError.setVisibility(View.VISIBLE);
            return;
        }

        JSONObject summary = result.data.optJSONObject("summary");
        if (summary != null) {
            int pending = summary.optInt("pending_count", 0);
            int inProgress = summary.optInt("in_progress_count", 0);
            int ready = summary.optInt("ready_count", 0);
            int active = summary.optInt("active_count", 0);
            int cancelled = summary.optInt("cancelled_count", 0);
            int requesters = summary.optInt("requester_count", 0);

            tvCountPending.setText(String.valueOf(pending));
            tvCountInProgress.setText(String.valueOf(inProgress));
            tvCountReady.setText(String.valueOf(ready));
            updateDistributionBar(pending, inProgress, ready);

            if (session.isOperator()) {
                tvCancelledCardTitle.setText("Cancelled Jobs History (" + cancelled + ")");
                cardDeskHighlight.setVisibility(View.VISIBLE);
                cardDeskHighlight.setCardBackgroundColor(getColor(R.color.print_cyan_soft));
                cardDeskHighlight.setStrokeColor(getColor(R.color.print_cyan));
                tvDeskHighlightTitle.setTextColor(getColor(R.color.print_cyan_dark));
                tvDeskHighlightTitle.setText("Print Desk Overview · " + active + " Active Job(s)");
                tvDeskHighlightBody.setText(
                        pending + " awaiting start · " + inProgress + " printing · "
                                + requesters + " registered staff requester(s)"
                );
            } else {
                updateRequesterHighlight(pending, inProgress, ready);
            }
        }
    }

    private void updateRequesterHighlight(int pending, int inProgress, int ready) {
        if (ready > 0) {
            cardDeskHighlight.setVisibility(View.VISIBLE);
            cardDeskHighlight.setCardBackgroundColor(getColor(R.color.status_ready_bg));
            cardDeskHighlight.setStrokeColor(getColor(R.color.status_ready_fg));
            tvDeskHighlightTitle.setTextColor(getColor(R.color.status_ready_fg));
            tvDeskHighlightTitle.setText("Ready for Pickup (" + ready + ") — Walk Saved!");
            tvDeskHighlightBody.setText("Your print job is waiting at the Campus Print Centre. Tap to view ticket.");
        } else if (inProgress > 0) {
            cardDeskHighlight.setVisibility(View.VISIBLE);
            cardDeskHighlight.setCardBackgroundColor(getColor(R.color.status_progress_bg));
            cardDeskHighlight.setStrokeColor(getColor(R.color.status_progress_fg));
            tvDeskHighlightTitle.setTextColor(getColor(R.color.status_progress_fg));
            tvDeskHighlightTitle.setText("Printing in Progress (" + inProgress + ")");
            tvDeskHighlightBody.setText("Stay at your desk — we will mark it Ready here as soon as printing finishes.");
        } else if (pending > 0) {
            cardDeskHighlight.setVisibility(View.VISIBLE);
            cardDeskHighlight.setCardBackgroundColor(getColor(R.color.status_pending_bg));
            cardDeskHighlight.setStrokeColor(getColor(R.color.status_pending_fg));
            tvDeskHighlightTitle.setTextColor(getColor(R.color.status_pending_fg));
            tvDeskHighlightTitle.setText("Queued at Print Centre (" + pending + " Pending)");
            tvDeskHighlightBody.setText("You can still edit or cancel pending jobs before the operator starts printing.");
        } else {
            cardDeskHighlight.setVisibility(View.GONE);
        }
    }

    private void updateDistributionBar(int pending, int inProgress, int ready) {
        int total = pending + inProgress + ready;
        if (total <= 0) {
            layoutQueueDistributionBar.setVisibility(View.GONE);
            return;
        }
        layoutQueueDistributionBar.setVisibility(View.VISIBLE);
        setBarWeight(barDistPending, pending);
        setBarWeight(barDistProgress, inProgress);
        setBarWeight(barDistReady, ready);
    }

    private void setBarWeight(View bar, int count) {
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) bar.getLayoutParams();
        lp.weight = Math.max(count, 0);
        bar.setVisibility(count > 0 ? View.VISIBLE : View.GONE);
        bar.setLayoutParams(lp);
    }

    private void confirmLogout() {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Sign Out")
                .setMessage("Sign out of " + session.getUsername() + "?")
                .setNegativeButton("Stay", null)
                .setPositiveButton("Sign Out", (d, w) -> {
                    session.clearSession();
                    redirectToLogin();
                })
                .show();
    }

    private void redirectToLogin() {
        Intent intent = new Intent(this, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
