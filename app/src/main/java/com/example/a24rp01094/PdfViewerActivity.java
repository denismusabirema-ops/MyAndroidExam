package com.example.a24rp01094;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfDocument;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;

import com.example.a24rp01094.config.ApiConfig;
import com.example.a24rp01094.network.ApiClient;
import com.example.a24rp01094.session.SessionManager;
import com.example.a24rp01094.ui.PdfPrintHelper;
import com.example.a24rp01094.ui.UiHelper;
import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Fetches an authenticated PDF from the hosted API and renders pages natively
 * using Android's PdfRenderer (converting to true Black & White when print_mode is black_and_white),
 * with an optional External PDF App launcher.
 */
public class PdfViewerActivity extends AppCompatActivity {

    public static final String EXTRA_REQUEST_ID = "extra_request_id";
    public static final String EXTRA_TITLE = "extra_title";
    public static final String EXTRA_PRINT_MODE = "extra_print_mode";

    private SessionManager session;
    private int requestId;
    private String docTitle;
    private boolean isBlackAndWhite;
    private File cachedPdfFile;

    private TextView tvPdfPageIndicator, tvPdfError;
    private ProgressBar pbPdfLoad;
    private ImageView ivPdfPage;
    private LinearLayout layoutPdfNav;
    private MaterialButton btnPrevPage, btnNextPage, btnOpenExternalPdf, btnPrintPdfNow;

    private ParcelFileDescriptor fileDescriptor;
    private PdfRenderer pdfRenderer;
    private PdfRenderer.Page currentPage;
    private int currentPageIndex = 0;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);

        session = new SessionManager(this);
        requestId = getIntent().getIntExtra(EXTRA_REQUEST_ID, -1);
        docTitle = getIntent().getStringExtra(EXTRA_TITLE);
        String printMode = getIntent().getStringExtra(EXTRA_PRINT_MODE);
        isBlackAndWhite = "black_and_white".equals(printMode);

        if (!session.isLoggedIn() || requestId <= 0) {
            finish();
            return;
        }

        setContentView(R.layout.activity_pdf_viewer);
        UiHelper.applyRootInsets(this, R.id.main);

        TextView tvPdfTitle = findViewById(R.id.tvPdfTitle);
        tvPdfTitle.setText(docTitle != null && !docTitle.isEmpty() ? docTitle : "Job #" + requestId + " PDF");

        tvPdfPageIndicator = findViewById(R.id.tvPdfPageIndicator);
        tvPdfError = findViewById(R.id.tvPdfError);
        pbPdfLoad = findViewById(R.id.pbPdfLoad);
        ivPdfPage = findViewById(R.id.ivPdfPage);
        layoutPdfNav = findViewById(R.id.layoutPdfNav);
        btnPrevPage = findViewById(R.id.btnPrevPage);
        btnNextPage = findViewById(R.id.btnNextPage);
        btnOpenExternalPdf = findViewById(R.id.btnOpenExternalPdf);
        btnPrintPdfNow = findViewById(R.id.btnPrintPdfNow);

        findViewById(R.id.btnBackPdf).setOnClickListener(v -> finish());
        btnPrevPage.setOnClickListener(v -> showPage(currentPageIndex - 1));
        btnNextPage.setOnClickListener(v -> showPage(currentPageIndex + 1));
        btnOpenExternalPdf.setOnClickListener(v -> openExternally());
        btnPrintPdfNow.setOnClickListener(v ->
                PdfPrintHelper.startSystemPrint(this, cachedPdfFile, docTitle, isBlackAndWhite));

        downloadAndOpenPdf();
    }

    private void downloadAndOpenPdf() {
        pbPdfLoad.setVisibility(View.VISIBLE);
        tvPdfError.setVisibility(View.GONE);

        File pdfDir = new File(getCacheDir(), "pdfs");
        cachedPdfFile = new File(pdfDir, "job_" + requestId + ".pdf");
        String url = ApiConfig.JOB_PDF + "?request_id=" + requestId;

        executor.execute(() -> {
            ApiClient.ApiResult result = ApiClient.downloadPdfToFile(
                    url,
                    session.getToken(),
                    cachedPdfFile
            );
            mainHandler.post(() -> {
                pbPdfLoad.setVisibility(View.GONE);
                if (!result.success) {
                    tvPdfPageIndicator.setText("Unavailable");
                    tvPdfError.setText(result.message);
                    tvPdfError.setVisibility(View.VISIBLE);
                    return;
                }
                openRenderer();
            });
        });
    }

    private void openRenderer() {
        try {
            fileDescriptor = ParcelFileDescriptor.open(cachedPdfFile, ParcelFileDescriptor.MODE_READ_ONLY);
            pdfRenderer = new PdfRenderer(fileDescriptor);
            if (pdfRenderer.getPageCount() == 0) {
                tvPdfError.setText("PDF has 0 pages.");
                tvPdfError.setVisibility(View.VISIBLE);
                return;
            }
            btnPrintPdfNow.setVisibility(View.VISIBLE);
            btnOpenExternalPdf.setVisibility(View.VISIBLE);
            layoutPdfNav.setVisibility(pdfRenderer.getPageCount() > 1 ? View.VISIBLE : View.GONE);
            showPage(0);
        } catch (IOException | SecurityException e) {
            tvPdfPageIndicator.setText("Cannot render");
            tvPdfError.setText("Unable to render PDF inside app: " + e.getMessage());
            tvPdfError.setVisibility(View.VISIBLE);
        }
    }

    private void showPage(int index) {
        if (pdfRenderer == null || index < 0 || index >= pdfRenderer.getPageCount()) return;
        if (currentPage != null) {
            currentPage.close();
        }
        currentPageIndex = index;
        currentPage = pdfRenderer.openPage(index);

        int targetWidth = Math.max(getResources().getDisplayMetrics().widthPixels - 48, 800);
        int targetHeight = (int) ((float) targetWidth * currentPage.getHeight() / Math.max(currentPage.getWidth(), 1));

        Bitmap bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(Color.WHITE);
        currentPage.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);

        if (isBlackAndWhite) {
            Bitmap bwBitmap = UiHelper.toGrayscale(bitmap);
            bitmap.recycle();
            ivPdfPage.setImageBitmap(bwBitmap);
        } else {
            ivPdfPage.setImageBitmap(bitmap);
        }

        int total = pdfRenderer.getPageCount();
        String modeLabel = isBlackAndWhite ? "Black & White" : "Colour";
        tvPdfPageIndicator.setText("Page " + (index + 1) + " of " + total + " · " + modeLabel);
        btnPrevPage.setEnabled(index > 0);
        btnNextPage.setEnabled(index + 1 < total);
    }

    private void openExternally() {
        if (cachedPdfFile == null || !cachedPdfFile.exists()) return;
        if (!isBlackAndWhite) {
            launchExternalPdfIntent(cachedPdfFile);
            return;
        }

        pbPdfLoad.setVisibility(View.VISIBLE);
        btnOpenExternalPdf.setEnabled(false);
        executor.execute(() -> {
            File bwFile = buildGrayscalePdfCopy();
            mainHandler.post(() -> {
                pbPdfLoad.setVisibility(View.GONE);
                btnOpenExternalPdf.setEnabled(true);
                launchExternalPdfIntent(bwFile != null ? bwFile : cachedPdfFile);
            });
        });
    }

    private File buildGrayscalePdfCopy() {
        File outFile = new File(cachedPdfFile.getParentFile(), "job_" + requestId + "_bw.pdf");
        PdfDocument outDoc = new PdfDocument();
        try (ParcelFileDescriptor pfd = ParcelFileDescriptor.open(cachedPdfFile, ParcelFileDescriptor.MODE_READ_ONLY);
             PdfRenderer renderer = new PdfRenderer(pfd)) {
            int count = renderer.getPageCount();
            for (int i = 0; i < count; i++) {
                try (PdfRenderer.Page srcPage = renderer.openPage(i)) {
                    int w = Math.max(srcPage.getWidth() * 2, 1000);
                    int h = Math.max(srcPage.getHeight() * 2, 1400);
                    Bitmap colorBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    colorBmp.eraseColor(Color.WHITE);
                    srcPage.render(colorBmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
                    Bitmap bwBmp = UiHelper.toGrayscale(colorBmp);
                    colorBmp.recycle();

                    PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(
                            srcPage.getWidth(), srcPage.getHeight(), i + 1).create();
                    PdfDocument.Page outPage = outDoc.startPage(info);
                    outPage.getCanvas().drawBitmap(
                            bwBmp,
                            null,
                            new android.graphics.Rect(0, 0, srcPage.getWidth(), srcPage.getHeight()),
                            null
                    );
                    bwBmp.recycle();
                    outDoc.finishPage(outPage);
                }
            }
            try (FileOutputStream fos = new FileOutputStream(outFile)) {
                outDoc.writeTo(fos);
            }
            return outFile;
        } catch (Exception e) {
            return null;
        } finally {
            outDoc.close();
        }
    }

    private void launchExternalPdfIntent(File fileToOpen) {
        try {
            Uri uri = FileProvider.getUriForFile(
                    this,
                    getPackageName() + ".fileprovider",
                    fileToOpen
            );
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "application/pdf");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, "Open PDF with"));
        } catch (Exception e) {
            Toast.makeText(this, "No external PDF viewer app installed.", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
        try {
            if (currentPage != null) currentPage.close();
            if (pdfRenderer != null) pdfRenderer.close();
            if (fileDescriptor != null) fileDescriptor.close();
        } catch (IOException ignored) {
        }
    }
}
