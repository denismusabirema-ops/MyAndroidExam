package com.example.a24rp01094;

import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.example.a24rp01094.config.ApiConfig;
import com.example.a24rp01094.model.PrintJob;
import com.example.a24rp01094.network.ApiClient;
import com.example.a24rp01094.session.SessionManager;
import com.example.a24rp01094.ui.UiHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Allows a Staff Requester to submit a new print job with one PDF,
 * or edit an existing Pending job.
 */
public class JobFormActivity extends AppCompatActivity {

    public static final String EXTRA_EDIT_JOB = "extra_edit_job";

    private TextInputLayout tilDocTitle, tilPageCount, tilCopies;
    private TextInputEditText etDocTitle, etPageCount, etCopies;
    private RadioButton rbBlackAndWhite, rbColour;
    private TextView tvFormHeaderTitle, tvFormBanner, tvSheetPreview;
    private TextView tvSelectedPdfName, tvSelectedPdfMeta;
    private TextView tvPdfDetectedPages;
    private LinearLayout boxPdfPreview;
    private ImageView ivPdfThumb;
    private ProgressBar pbFormSubmit;
    private MaterialButton btnSubmitJobForm;

    private SessionManager session;
    private PrintJob editingJob;
    private Uri selectedPdfUri;
    private String selectedPdfName;
    private long selectedPdfSize = -1;
    private Bitmap rawPdfThumbBitmap;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private final ActivityResultLauncher<String[]> pdfPickerLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) {
                    handleSelectedPdf(uri);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);

        session = new SessionManager(this);
        if (!session.isLoggedIn() || !session.isRequester()) {
            Toast.makeText(this, "Only staff requesters can submit or edit jobs.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        setContentView(R.layout.activity_job_form);
        UiHelper.applyRootInsets(this, R.id.main);

        tilDocTitle = findViewById(R.id.tilDocTitle);
        tilPageCount = findViewById(R.id.tilPageCount);
        tilCopies = findViewById(R.id.tilCopies);
        etDocTitle = findViewById(R.id.etDocTitle);
        etPageCount = findViewById(R.id.etPageCount);
        etCopies = findViewById(R.id.etCopies);
        rbBlackAndWhite = findViewById(R.id.rbBlackAndWhite);
        rbColour = findViewById(R.id.rbColour);
        tvFormHeaderTitle = findViewById(R.id.tvFormHeaderTitle);
        tvFormBanner = findViewById(R.id.tvFormBanner);
        tvSheetPreview = findViewById(R.id.tvSheetPreview);
        tvSelectedPdfName = findViewById(R.id.tvSelectedPdfName);
        tvSelectedPdfMeta = findViewById(R.id.tvSelectedPdfMeta);
        tvPdfDetectedPages = findViewById(R.id.tvPdfDetectedPages);
        boxPdfPreview = findViewById(R.id.boxPdfPreview);
        ivPdfThumb = findViewById(R.id.ivPdfThumb);
        pbFormSubmit = findViewById(R.id.pbFormSubmit);
        btnSubmitJobForm = findViewById(R.id.btnSubmitJobForm);

        editingJob = (PrintJob) getIntent().getSerializableExtra(EXTRA_EDIT_JOB);
        if (editingJob != null) {
            tvFormHeaderTitle.setText("Edit Pending Job #" + editingJob.requestId);
            btnSubmitJobForm.setText("Save Changes");
            etDocTitle.setText(editingJob.documentTitle);
            etPageCount.setText(String.valueOf(editingJob.pageCount));
            etCopies.setText(String.valueOf(editingJob.copies));
            if ("colour".equals(editingJob.printMode)) {
                rbColour.setChecked(true);
            } else {
                rbBlackAndWhite.setChecked(true);
            }
            tvSelectedPdfName.setText("Current PDF: " + editingJob.fileName);
            tvSelectedPdfMeta.setText("Optional: tap to replace with a different PDF");
        }

        TextWatcher previewWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                updateSheetPreview();
            }
            @Override public void afterTextChanged(Editable s) {}
        };
        etPageCount.addTextChangedListener(previewWatcher);
        etCopies.addTextChangedListener(previewWatcher);
        rbBlackAndWhite.setOnCheckedChangeListener((b, checked) -> {
            updateSheetPreview();
            applyThumbnailPrintMode();
        });
        rbColour.setOnCheckedChangeListener((b, checked) -> {
            updateSheetPreview();
            applyThumbnailPrintMode();
        });
        updateSheetPreview();

        findViewById(R.id.btnBackForm).setOnClickListener(v -> finish());
        findViewById(R.id.boxPickPdf).setOnClickListener(v -> {
            UiHelper.hideKeyboard(this);
            pdfPickerLauncher.launch(new String[]{"application/pdf"});
        });
        btnSubmitJobForm.setOnClickListener(v -> validateAndSubmit());
    }

    private void handleSelectedPdf(Uri uri) {
        try {
            getContentResolver().takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException ignored) {
        }

        String displayName = "selected.pdf";
        long size = -1;
        try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                int sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (nameIdx >= 0) displayName = cursor.getString(nameIdx);
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx);
            }
        }

        if (size > ApiConfig.MAX_PDF_BYTES) {
            showBanner("Selected PDF exceeds the 10 MB upload limit.");
            return;
        }

        selectedPdfUri = uri;
        selectedPdfName = displayName;
        selectedPdfSize = size;

        tvFormBanner.setVisibility(View.GONE);
        tvSelectedPdfName.setText(displayName);
        String sizeLabel = size > 0 ? String.format("%.1f KB", size / 1024.0) : "Ready";
        tvSelectedPdfMeta.setText("PDF attached · " + sizeLabel + " · Tap to change");
        inspectLocalPdf(uri);
    }

    private void inspectLocalPdf(Uri uri) {
        executor.execute(() -> {
            try (ParcelFileDescriptor pfd = getContentResolver().openFileDescriptor(uri, "r")) {
                if (pfd == null) return;
                try (PdfRenderer renderer = new PdfRenderer(pfd)) {
                    int pageCount = renderer.getPageCount();
                    Bitmap thumb = null;
                    if (pageCount > 0) {
                        try (PdfRenderer.Page page = renderer.openPage(0)) {
                            int w = 180;
                            int h = Math.max(120, (int) ((float) w * page.getHeight() / Math.max(page.getWidth(), 1)));
                            thumb = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                            thumb.eraseColor(Color.WHITE);
                            page.render(thumb, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                        }
                    }
                    Bitmap finalThumb = thumb;
                    mainHandler.post(() -> {
                        if (pageCount > 0) {
                            tvPdfDetectedPages.setText("Detected " + pageCount + " page(s) in PDF");
                            if (etPageCount.getText() == null || etPageCount.getText().toString().trim().isEmpty()) {
                                etPageCount.setText(String.valueOf(pageCount));
                            }
                            rawPdfThumbBitmap = finalThumb;
                            applyThumbnailPrintMode();
                            boxPdfPreview.setVisibility(View.VISIBLE);
                        }
                    });
                }
            } catch (Exception ignored) {
                mainHandler.post(() -> boxPdfPreview.setVisibility(View.GONE));
            }
        });
    }

    private void applyThumbnailPrintMode() {
        if (rawPdfThumbBitmap == null) return;
        if (rbBlackAndWhite.isChecked()) {
            ivPdfThumb.setImageBitmap(UiHelper.toGrayscale(rawPdfThumbBitmap));
        } else {
            ivPdfThumb.setImageBitmap(rawPdfThumbBitmap);
        }
    }

    private void updateSheetPreview() {
        String pStr = etPageCount.getText() != null ? etPageCount.getText().toString().trim() : "";
        String cStr = etCopies.getText() != null ? etCopies.getText().toString().trim() : "";
        try {
            int pages = Integer.parseInt(pStr);
            int copies = Integer.parseInt(cStr);
            if (pages > 0 && copies > 0) {
                String mode = rbColour.isChecked() ? "Colour" : "Black & White";
                tvSheetPreview.setText("Total print output: " + (pages * copies) + " sheets (" + mode + ")");
                return;
            }
        } catch (NumberFormatException ignored) {
        }
        tvSheetPreview.setText("Total impressions preview: enter pages & copies");
    }

    private void validateAndSubmit() {
        tilDocTitle.setError(null);
        tilPageCount.setError(null);
        tilCopies.setError(null);
        tvFormBanner.setVisibility(View.GONE);

        String title = etDocTitle.getText() != null ? etDocTitle.getText().toString().trim() : "";
        String pagesStr = etPageCount.getText() != null ? etPageCount.getText().toString().trim() : "";
        String copiesStr = etCopies.getText() != null ? etCopies.getText().toString().trim() : "";

        boolean valid = true;
        if (title.isEmpty()) {
            tilDocTitle.setError("Document title is required");
            valid = false;
        }

        int pages = 0;
        try {
            pages = Integer.parseInt(pagesStr);
            if (pages < 1) {
                tilPageCount.setError("At least 1 page");
                valid = false;
            }
        } catch (NumberFormatException e) {
            tilPageCount.setError("Enter valid page count");
            valid = false;
        }

        int copies = 0;
        try {
            copies = Integer.parseInt(copiesStr);
            if (copies < 1) {
                tilCopies.setError("At least 1 copy");
                valid = false;
            }
        } catch (NumberFormatException e) {
            tilCopies.setError("Enter valid copies");
            valid = false;
        }

        if (editingJob == null && selectedPdfUri == null) {
            showBanner("Please select one PDF document before submitting.");
            valid = false;
        }

        if (!valid) return;

        UiHelper.hideKeyboard(this);
        String printMode = rbColour.isChecked() ? "colour" : "black_and_white";
        Map<String, String> fields = new HashMap<>();
        fields.put("document_title", title);
        fields.put("page_count", String.valueOf(pages));
        fields.put("copies", String.valueOf(copies));
        fields.put("print_mode", printMode);

        String endpoint;
        if (editingJob != null) {
            fields.put("request_id", String.valueOf(editingJob.requestId));
            endpoint = ApiConfig.JOB_EDIT;
        } else {
            endpoint = ApiConfig.JOB_SUBMIT;
        }

        setLoading(true);
        executor.execute(() -> {
            ApiClient.ApiResult result = ApiClient.postMultipartPdf(
                    endpoint,
                    session.getToken(),
                    fields,
                    getContentResolver(),
                    selectedPdfUri,
                    selectedPdfName
            );
            mainHandler.post(() -> handleSubmitResult(result));
        });
    }

    private void handleSubmitResult(ApiClient.ApiResult result) {
        setLoading(false);
        if (!result.success) {
            showBanner(result.message);
            return;
        }
        Toast.makeText(this, result.message, Toast.LENGTH_LONG).show();
        setResult(RESULT_OK);
        finish();
    }

    private void setLoading(boolean loading) {
        btnSubmitJobForm.setEnabled(!loading);
        pbFormSubmit.setVisibility(loading ? View.VISIBLE : View.GONE);
    }

    private void showBanner(String message) {
        tvFormBanner.setText(message);
        tvFormBanner.setVisibility(View.VISIBLE);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
