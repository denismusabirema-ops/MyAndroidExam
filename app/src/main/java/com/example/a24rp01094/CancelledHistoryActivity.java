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
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.a24rp01094.config.ApiConfig;
import com.example.a24rp01094.model.PrintJob;
import com.example.a24rp01094.network.ApiClient;
import com.example.a24rp01094.session.SessionManager;
import com.example.a24rp01094.ui.UiHelper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Separate history screen for Print Operators showing soft-deleted (Cancelled) jobs.
 */
public class CancelledHistoryActivity extends AppCompatActivity {

    private SessionManager session;
    private CancelledJobAdapter adapter;
    private ProgressBar pbHistory;
    private LinearLayout boxHistoryError;
    private TextView tvHistoryError, tvEmptyHistory;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);

        session = new SessionManager(this);
        if (!session.isLoggedIn() || !session.isOperator()) {
            Toast.makeText(this, "Only print operators can view cancelled history.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        setContentView(R.layout.activity_cancelled_history);
        UiHelper.applyRootInsets(this, R.id.main);

        pbHistory = findViewById(R.id.pbHistory);
        boxHistoryError = findViewById(R.id.boxHistoryError);
        tvHistoryError = findViewById(R.id.tvHistoryError);
        tvEmptyHistory = findViewById(R.id.tvEmptyHistory);

        RecyclerView rv = findViewById(R.id.rvCancelledJobs);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new CancelledJobAdapter(job -> {
            Intent intent = new Intent(this, PdfViewerActivity.class);
            intent.putExtra(PdfViewerActivity.EXTRA_REQUEST_ID, job.requestId);
            intent.putExtra(PdfViewerActivity.EXTRA_TITLE, job.documentTitle + " (Cancelled)");
            intent.putExtra(PdfViewerActivity.EXTRA_PRINT_MODE, job.printMode);
            startActivity(intent);
        });
        rv.setAdapter(adapter);

        findViewById(R.id.btnBackHistory).setOnClickListener(v -> finish());
        findViewById(R.id.btnRefreshHistory).setOnClickListener(v -> loadCancelledJobs());
        findViewById(R.id.btnRetryHistory).setOnClickListener(v -> loadCancelledJobs());

        loadCancelledJobs();
    }

    private void loadCancelledJobs() {
        boxHistoryError.setVisibility(View.GONE);
        pbHistory.setVisibility(View.VISIBLE);

        executor.execute(() -> {
            ApiClient.ApiResult result = ApiClient.getJson(
                    ApiConfig.JOBS_LIST + "?filter=cancelled",
                    session.getToken()
            );
            mainHandler.post(() -> {
                pbHistory.setVisibility(View.GONE);
                if (!result.success || result.data == null) {
                    tvHistoryError.setText(result.message);
                    boxHistoryError.setVisibility(View.VISIBLE);
                    return;
                }
                List<PrintJob> items = new ArrayList<>();
                JSONArray arr = result.data.optJSONArray("jobs");
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject obj = arr.optJSONObject(i);
                        if (obj != null) items.add(PrintJob.fromJson(obj));
                    }
                }
                adapter.setJobs(items);
                tvEmptyHistory.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
            });
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
