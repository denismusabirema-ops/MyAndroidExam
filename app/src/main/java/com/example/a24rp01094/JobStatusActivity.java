package com.example.a24rp01094;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.a24rp01094.config.ApiConfig;
import com.example.a24rp01094.model.PrintJob;
import com.example.a24rp01094.network.ApiClient;
import com.example.a24rp01094.session.SessionManager;
import com.example.a24rp01094.ui.PdfPrintHelper;
import com.example.a24rp01094.ui.TicketBarcodeGenerator;
import com.example.a24rp01094.ui.UiHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Displays a print job's detailed metadata and 3-stage workflow timeline.
 */
public class JobStatusActivity extends AppCompatActivity {

    public static final String EXTRA_JOB = "extra_job";

    private SessionManager session;
    private PrintJob job;

    private TextView tvTicketCode, tvStatusBadgeDetail, tvDetailTitle, tvDetailRequester, tvDetailSpecs;
    private ImageView ivTicketBarcode;
    private TextView dotStep1, dotStep2, dotStep3;
    private MaterialButton btnDetailAdvance;
    private LinearLayout layoutDetailRequesterBtns;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private final ActivityResultLauncher<Intent> editLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), res -> {
                if (res.getResultCode() == RESULT_OK) {
                    setResult(RESULT_OK);
                    finish();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);

        session = new SessionManager(this);
        job = (PrintJob) getIntent().getSerializableExtra(EXTRA_JOB);
        if (!session.isLoggedIn() || job == null) {
            finish();
            return;
        }

        setContentView(R.layout.activity_job_status);
        UiHelper.applyRootInsets(this, R.id.main);

        tvTicketCode = findViewById(R.id.tvTicketCode);
        ivTicketBarcode = findViewById(R.id.ivTicketBarcode);
        tvStatusBadgeDetail = findViewById(R.id.tvStatusBadgeDetail);
        tvDetailTitle = findViewById(R.id.tvDetailTitle);
        tvDetailRequester = findViewById(R.id.tvDetailRequester);
        tvDetailSpecs = findViewById(R.id.tvDetailSpecs);
        dotStep1 = findViewById(R.id.dotStep1);
        dotStep2 = findViewById(R.id.dotStep2);
        dotStep3 = findViewById(R.id.dotStep3);
        btnDetailAdvance = findViewById(R.id.btnDetailAdvance);
        layoutDetailRequesterBtns = findViewById(R.id.layoutDetailRequesterBtns);

        findViewById(R.id.btnBackStatus).setOnClickListener(v -> finish());
        findViewById(R.id.btnDetailOpenPdf).setOnClickListener(v -> {
            Intent intent = new Intent(this, PdfViewerActivity.class);
            intent.putExtra(PdfViewerActivity.EXTRA_REQUEST_ID, job.requestId);
            intent.putExtra(PdfViewerActivity.EXTRA_TITLE, job.documentTitle);
            intent.putExtra(PdfViewerActivity.EXTRA_PRINT_MODE, job.printMode);
            startActivity(intent);
        });
        findViewById(R.id.btnCopyTicketSlip).setOnClickListener(v -> copyTicketSlip());

        bindJob();
    }

    private void bindJob() {
        tvTicketCode.setText(String.format("TICKET #24RP-%04d", job.requestId));
        ivTicketBarcode.setImageBitmap(
                TicketBarcodeGenerator.generateForJob(job.requestId, job.requesterId, job.status)
        );
        UiHelper.styleStatusBadge(this, tvStatusBadgeDetail, job);
        tvDetailTitle.setText(job.documentTitle);
        tvDetailRequester.setText("Requested by: " + job.requesterName + " (@" + job.requesterUsername + ")");
        tvDetailSpecs.setText(
                "Request ID: #" + job.requestId + "\n"
                        + "Pages: " + job.pageCount + "   |   Copies: " + job.copies
                        + "   |   Total Sheets: " + job.totalSheets + "\n"
                        + "Print Mode: " + job.getPrintModeLabel() + "\n"
                        + "Uploaded PDF: " + job.fileName + "\n"
                        + "Submitted: " + job.createdAt
        );

        int activeBg = ContextCompat.getColor(this,
                job.isReady() ? R.color.status_ready_fg : R.color.print_cyan);
        int mutedBg = ContextCompat.getColor(this, R.color.paper_subtle);
        int white = ContextCompat.getColor(this, R.color.paper_surface);
        int slate = ContextCompat.getColor(this, R.color.ink_slate);

        dotStep1.setBackgroundTintList(ColorStateList.valueOf(activeBg));
        dotStep1.setTextColor(white);

        boolean step2Done = job.isInProgress() || job.isReady();
        dotStep2.setBackgroundTintList(ColorStateList.valueOf(step2Done ? activeBg : mutedBg));
        dotStep2.setTextColor(step2Done ? white : slate);

        boolean step3Done = job.isReady();
        dotStep3.setBackgroundTintList(ColorStateList.valueOf(step3Done ? activeBg : mutedBg));
        dotStep3.setTextColor(step3Done ? white : slate);

        if (session.isOperator()) {
            layoutDetailRequesterBtns.setVisibility(View.GONE);
            if (job.isPending()) {
                btnDetailAdvance.setVisibility(View.VISIBLE);
                btnDetailAdvance.setText("Start Printing (Move to In Progress)");
                btnDetailAdvance.setOnClickListener(v -> advanceStatus("in_progress"));
            } else if (job.isInProgress()) {
                btnDetailAdvance.setVisibility(View.VISIBLE);
                btnDetailAdvance.setText("Mark Job as Ready");
                btnDetailAdvance.setOnClickListener(v -> advanceStatus("ready"));
            } else {
                btnDetailAdvance.setVisibility(View.GONE);
            }
        } else {
            btnDetailAdvance.setVisibility(View.GONE);
            if (job.isPending()) {
                layoutDetailRequesterBtns.setVisibility(View.VISIBLE);
                findViewById(R.id.btnDetailEdit).setOnClickListener(v -> {
                    Intent intent = new Intent(this, JobFormActivity.class);
                    intent.putExtra(JobFormActivity.EXTRA_EDIT_JOB, job);
                    editLauncher.launch(intent);
                });
                findViewById(R.id.btnDetailCancel).setOnClickListener(v -> confirmCancel());
            } else {
                layoutDetailRequesterBtns.setVisibility(View.GONE);
            }
        }
    }

    private void advanceStatus(String nextStatus) {
        btnDetailAdvance.setEnabled(false);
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
                    btnDetailAdvance.setEnabled(true);
                    Toast.makeText(this, result.message, Toast.LENGTH_SHORT).show();
                    if (result.success && result.data != null) {
                        JSONObject updated = result.data.optJSONObject("job");
                        if (updated != null) {
                            job = PrintJob.fromJson(updated);
                            bindJob();
                            setResult(RESULT_OK);
                        }
                        if ("in_progress".equals(nextStatus)) {
                            PdfPrintHelper.printJobPdf(this, job, session.getToken());
                        }
                    }
                });
            } catch (Exception e) {
                mainHandler.post(() -> btnDetailAdvance.setEnabled(true));
            }
        });
    }

    private void confirmCancel() {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Confirm Job Cancellation")
                .setMessage("Cancel \"" + job.documentTitle + "\"? It will be hidden from active lists and kept as Cancelled in operator history.")
                .setNegativeButton("Keep Job", null)
                .setPositiveButton("Cancel Job", (d, w) -> {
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
                                Toast.makeText(this, result.message, Toast.LENGTH_LONG).show();
                                if (result.success) {
                                    setResult(RESULT_OK);
                                    finish();
                                }
                            });
                        } catch (Exception ignored) {
                        }
                    });
                })
                .show();
    }

    private void copyTicketSlip() {
        String slip = String.format(
                "InkFlow Campus Print Ticket #24RP-%04d\nDocument: %s\nRequester: %s\nSpecs: %d pages x %d copies (%d sheets) · %s\nStatus: %s",
                job.requestId, job.documentTitle, job.requesterName,
                job.pageCount, job.copies, job.totalSheets,
                job.getPrintModeLabel(), job.getStatusLabel()
        );
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("Print Ticket", slip));
            Toast.makeText(this, "Print Ticket Slip copied to clipboard.", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
