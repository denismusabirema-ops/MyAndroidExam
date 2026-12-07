package com.example.a24rp01094;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.a24rp01094.config.ApiConfig;
import com.example.a24rp01094.model.PrintJob;
import com.example.a24rp01094.network.ApiClient;
import com.example.a24rp01094.session.SessionManager;
import com.example.a24rp01094.ui.PdfPrintHelper;
import com.example.a24rp01094.ui.UiHelper;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.textfield.TextInputEditText;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Displays active print jobs for Staff Requesters (own jobs) and Print Operators (all active jobs).
 */
public class JobListActivity extends AppCompatActivity implements PrintJobAdapter.JobActionListener {

    private SessionManager session;
    private PrintJobAdapter adapter;
    private ProgressBar pbJobList;
    private LinearLayout boxListError;
    private TextView tvListError, tvEmptyList;
    private RecyclerView rvJobs;
    private Chip chipAll, chipPending, chipInProgress, chipReady;
    private final List<PrintJob> allActiveJobs = new ArrayList<>();
    private String currentFilter = "all";
    private String searchQuery = "";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private final ActivityResultLauncher<Intent> refreshOnReturnLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), res -> {
                if (res.getResultCode() == RESULT_OK) {
                    loadJobs();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);

        session = new SessionManager(this);
        if (!session.isLoggedIn()) {
            finish();
            return;
        }

        setContentView(R.layout.activity_job_list);
        UiHelper.applyRootInsets(this, R.id.main);

        TextView tvListTitle = findViewById(R.id.tvListTitle);
        TextView tvListSubtitle = findViewById(R.id.tvListSubtitle);
        pbJobList = findViewById(R.id.pbJobList);
        boxListError = findViewById(R.id.boxListError);
        tvListError = findViewById(R.id.tvListError);
        tvEmptyList = findViewById(R.id.tvEmptyList);
        rvJobs = findViewById(R.id.rvJobs);
        chipAll = findViewById(R.id.chipFilterAll);
        chipPending = findViewById(R.id.chipFilterPending);
        chipInProgress = findViewById(R.id.chipFilterInProgress);
        chipReady = findViewById(R.id.chipFilterReady);
        TextInputEditText etSearchJobs = findViewById(R.id.etSearchJobs);
        etSearchJobs.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString().trim().toLowerCase() : "";
                applyFilter();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        ChipGroup chipGroup = findViewById(R.id.chipGroupFilter);
        chipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.contains(R.id.chipFilterPending)) {
                currentFilter = "pending";
            } else if (checkedIds.contains(R.id.chipFilterInProgress)) {
                currentFilter = "in_progress";
            } else if (checkedIds.contains(R.id.chipFilterReady)) {
                currentFilter = "ready";
            } else {
                currentFilter = "all";
            }
            applyFilter();
        });
        ExtendedFloatingActionButton fabNewJob = findViewById(R.id.fabNewJob);

        if (session.isOperator()) {
            tvListTitle.setText("Active Print Queue");
            tvListSubtitle.setText("Tap Open PDF or move jobs Pending → In Progress → Ready");
            fabNewJob.setVisibility(View.GONE);
        } else {
            tvListTitle.setText("My Print Jobs");
            tvListSubtitle.setText("Tap a job for timeline · Pending jobs can be edited or cancelled");
            fabNewJob.setVisibility(View.VISIBLE);
            fabNewJob.setOnClickListener(v ->
                    refreshOnReturnLauncher.launch(new Intent(this, JobFormActivity.class)));
        }

        adapter = new PrintJobAdapter(session.isOperator(), this);
        rvJobs.setLayoutManager(new LinearLayoutManager(this));
        rvJobs.setAdapter(adapter);

        findViewById(R.id.btnBackList).setOnClickListener(v -> finish());
        findViewById(R.id.btnRefreshList).setOnClickListener(v -> loadJobs());
        findViewById(R.id.btnRetryList).setOnClickListener(v -> loadJobs());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (session.isLoggedIn()) {
            loadJobs();
        }
    }

    private void loadJobs() {
        boxListError.setVisibility(View.GONE);
        pbJobList.setVisibility(View.VISIBLE);

        executor.execute(() -> {
            ApiClient.ApiResult result = ApiClient.getJson(
                    ApiConfig.JOBS_LIST + "?filter=active",
                    session.getToken()
            );
            mainHandler.post(() -> handleJobsResult(result));
        });
    }

    private void handleJobsResult(ApiClient.ApiResult result) {
        pbJobList.setVisibility(View.GONE);
        if (!result.success || result.data == null) {
            tvListError.setText(result.message);
            boxListError.setVisibility(View.VISIBLE);
            return;
        }

        List<PrintJob> parsed = new ArrayList<>();
        JSONArray arr = result.data.optJSONArray("jobs");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.optJSONObject(i);
                if (obj != null) parsed.add(PrintJob.fromJson(obj));
            }
        }
        allActiveJobs.clear();
        allActiveJobs.addAll(parsed);
        updateFilterChipCounts();
        applyFilter();
    }

    private void updateFilterChipCounts() {
        int cPending = 0, cProgress = 0, cReady = 0;
        for (PrintJob j : allActiveJobs) {
            if (j.isPending()) cPending++;
            else if (j.isInProgress()) cProgress++;
            else if (j.isReady()) cReady++;
        }
        chipAll.setText("All (" + allActiveJobs.size() + ")");
        chipPending.setText("Pending (" + cPending + ")");
        chipInProgress.setText("In Progress (" + cProgress + ")");
        chipReady.setText("Ready (" + cReady + ")");
    }

    private void applyFilter() {
        List<PrintJob> filtered = new ArrayList<>();
        for (PrintJob j : allActiveJobs) {
            boolean matchesStatus = "all".equals(currentFilter) || currentFilter.equals(j.status);
            boolean matchesQuery = searchQuery.isEmpty()
                    || j.documentTitle.toLowerCase().contains(searchQuery)
                    || j.requesterName.toLowerCase().contains(searchQuery)
                    || j.requesterUsername.toLowerCase().contains(searchQuery)
                    || String.valueOf(j.requestId).contains(searchQuery);
            if (matchesStatus && matchesQuery) {
                filtered.add(j);
            }
        }
        adapter.setJobs(filtered);
        tvEmptyList.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onJobClicked(PrintJob job) {
        UiHelper.hideKeyboard(this);
        Intent intent = new Intent(this, JobStatusActivity.class);
        intent.putExtra(JobStatusActivity.EXTRA_JOB, job);
        refreshOnReturnLauncher.launch(intent);
    }

    @Override
    public void onOpenPdf(PrintJob job) {
        UiHelper.hideKeyboard(this);
        Intent intent = new Intent(this, PdfViewerActivity.class);
        intent.putExtra(PdfViewerActivity.EXTRA_REQUEST_ID, job.requestId);
        intent.putExtra(PdfViewerActivity.EXTRA_TITLE, job.documentTitle);
        intent.putExtra(PdfViewerActivity.EXTRA_PRINT_MODE, job.printMode);
        startActivity(intent);
    }

    @Override
    public void onEditJob(PrintJob job) {
        Intent intent = new Intent(this, JobFormActivity.class);
        intent.putExtra(JobFormActivity.EXTRA_EDIT_JOB, job);
        refreshOnReturnLauncher.launch(intent);
    }

    @Override
    public void onCancelJob(PrintJob job) {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Confirm Job Cancellation")
                .setMessage("Cancel \"" + job.documentTitle + "\"?\n\nThis removes it from active print lists and records it as Cancelled in operator history.")
                .setNegativeButton("Keep Job", null)
                .setPositiveButton("Yes, Cancel Job", (dialog, which) -> executeCancel(job))
                .show();
    }

    private void executeCancel(PrintJob job) {
        pbJobList.setVisibility(View.VISIBLE);
        executor.execute(() -> {
            try {
                JSONObject payload = new JSONObject();
                payload.put("request_id", job.requestId);
                ApiClient.ApiResult result = ApiClient.postJson(
                        ApiConfig.JOB_CANCEL,
                        session.getToken(),
                        payload
                );
                mainHandler.post(() -> {
                    pbJobList.setVisibility(View.GONE);
                    Toast.makeText(this, result.message, Toast.LENGTH_LONG).show();
                    if (result.success) {
                        loadJobs();
                    }
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    pbJobList.setVisibility(View.GONE);
                    Toast.makeText(this, "Failed to cancel job.", Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    @Override
    public void onAdvanceStatus(PrintJob job, String nextStatus) {
        UiHelper.hideKeyboard(this);
        pbJobList.setVisibility(View.VISIBLE);
        executor.execute(() -> {
            try {
                JSONObject payload = new JSONObject();
                payload.put("request_id", job.requestId);
                payload.put("status", nextStatus);
                ApiClient.ApiResult result = ApiClient.postJson(
                        ApiConfig.JOB_STATUS,
                        session.getToken(),
                        payload
                );
                mainHandler.post(() -> {
                    pbJobList.setVisibility(View.GONE);
                    Toast.makeText(this, result.message, Toast.LENGTH_SHORT).show();
                    if (result.success) {
                        loadJobs();
                        if ("in_progress".equals(nextStatus)) {
                            PdfPrintHelper.printJobPdf(this, job, session.getToken());
                        }
                    }
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    pbJobList.setVisibility(View.GONE);
                    Toast.makeText(this, "Failed to update status.", Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
