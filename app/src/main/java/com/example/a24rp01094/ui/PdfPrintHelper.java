package com.example.a24rp01094.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.pdf.PdfDocument;
import android.graphics.pdf.PdfRenderer;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.print.PageRange;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintDocumentInfo;
import android.print.PrintManager;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.a24rp01094.config.ApiConfig;
import com.example.a24rp01094.model.PrintJob;
import com.example.a24rp01094.network.ApiClient;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Downloads a print job's PDF and opens Android's native Print Settings & Printer dialog
 * via PrintManager so a Print Operator can configure settings and print to a connected printer.
 */
public final class PdfPrintHelper {
    private PdfPrintHelper() {}

    public static void printJobPdf(AppCompatActivity activity, PrintJob job, String token) {
        if (activity == null || job == null) return;

        File pdfDir = new File(activity.getCacheDir(), "pdfs");
        File destFile = new File(pdfDir, "job_" + job.requestId + ".pdf");
        String url = ApiConfig.JOB_PDF + "?request_id=" + job.requestId;

        Toast.makeText(activity, "Opening print settings for \"" + job.documentTitle + "\"...", Toast.LENGTH_SHORT).show();

        ExecutorService executor = Executors.newSingleThreadExecutor();
        Handler mainHandler = new Handler(Looper.getMainLooper());
        executor.execute(() -> {
            ApiClient.ApiResult result = ApiClient.downloadPdfToFile(url, token, destFile);
            mainHandler.post(() -> {
                executor.shutdown();
                if (activity.isFinishing() || activity.isDestroyed()) return;
                if (!result.success || !destFile.exists()) {
                    Toast.makeText(activity,
                            "Unable to load PDF for printing: " + result.message,
                            Toast.LENGTH_LONG).show();
                    return;
                }
                startSystemPrint(activity, destFile, job.documentTitle, "black_and_white".equals(job.printMode));
            });
        });
    }

    public static void startSystemPrint(AppCompatActivity activity, File pdfFile,
                                        String jobTitle, boolean blackAndWhite) {
        if (activity == null || pdfFile == null || !pdfFile.exists()) return;

        PrintManager printManager = (PrintManager) activity.getSystemService(Context.PRINT_SERVICE);
        if (printManager == null) {
            Toast.makeText(activity, "Printing service is unavailable on this device.", Toast.LENGTH_SHORT).show();
            return;
        }

        String safeJobName = (jobTitle != null && !jobTitle.trim().isEmpty())
                ? jobTitle.trim()
                : "Campus Print Job";

        PrintAttributes.Builder attrBuilder = new PrintAttributes.Builder();
        attrBuilder.setColorMode(blackAndWhite
                ? PrintAttributes.COLOR_MODE_MONOCHROME
                : PrintAttributes.COLOR_MODE_COLOR);

        printManager.print(
                safeJobName,
                new LocalPdfPrintAdapter(pdfFile, safeJobName, blackAndWhite),
                attrBuilder.build()
        );
    }

    private static class LocalPdfPrintAdapter extends PrintDocumentAdapter {
        private final File pdfFile;
        private final String jobName;
        private final boolean forceBlackAndWhite;
        private int detectedPageCount = PrintDocumentInfo.PAGE_COUNT_UNKNOWN;
        private PrintAttributes currentAttributes;

        LocalPdfPrintAdapter(File pdfFile, String jobName, boolean forceBlackAndWhite) {
            this.pdfFile = pdfFile;
            this.jobName = jobName;
            this.forceBlackAndWhite = forceBlackAndWhite;
        }

        @Override
        public void onLayout(PrintAttributes oldAttributes, PrintAttributes newAttributes,
                             CancellationSignal cancellationSignal,
                             LayoutResultCallback callback, Bundle extras) {
            if (cancellationSignal.isCanceled()) {
                callback.onLayoutCancelled();
                return;
            }
            this.currentAttributes = newAttributes;
            this.detectedPageCount = countPages();

            PrintDocumentInfo info = new PrintDocumentInfo.Builder(jobName + ".pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(detectedPageCount)
                    .build();

            boolean changed = !newAttributes.equals(oldAttributes);
            callback.onLayoutFinished(info, changed);
        }

        @Override
        public void onWrite(PageRange[] pages, ParcelFileDescriptor destination,
                            CancellationSignal cancellationSignal, WriteResultCallback callback) {
            if (cancellationSignal.isCanceled()) {
                callback.onWriteCancelled();
                return;
            }

            boolean monochrome = forceBlackAndWhite
                    || (currentAttributes != null
                    && currentAttributes.getColorMode() == PrintAttributes.COLOR_MODE_MONOCHROME);

            if (monochrome) {
                writeGrayscalePdf(pages, destination, cancellationSignal, callback);
            } else {
                writeOriginalPdf(destination, cancellationSignal, callback);
            }
        }

        private int countPages() {
            try (ParcelFileDescriptor pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY);
                 PdfRenderer renderer = new PdfRenderer(pfd)) {
                return Math.max(renderer.getPageCount(), 1);
            } catch (Exception e) {
                return PrintDocumentInfo.PAGE_COUNT_UNKNOWN;
            }
        }

        private void writeOriginalPdf(ParcelFileDescriptor destination,
                                      CancellationSignal cancellationSignal,
                                      WriteResultCallback callback) {
            try (FileInputStream in = new FileInputStream(pdfFile);
                 FileOutputStream out = new FileOutputStream(destination.getFileDescriptor())) {
                byte[] buf = new byte[8192];
                int len;
                while ((len = in.read(buf)) > 0) {
                    if (cancellationSignal.isCanceled()) {
                        callback.onWriteCancelled();
                        return;
                    }
                    out.write(buf, 0, len);
                }
                out.flush();
                callback.onWriteFinished(new PageRange[]{PageRange.ALL_PAGES});
            } catch (IOException e) {
                callback.onWriteFailed(e.getMessage());
            }
        }

        private void writeGrayscalePdf(PageRange[] pages, ParcelFileDescriptor destination,
                                       CancellationSignal cancellationSignal,
                                       WriteResultCallback callback) {
            PdfDocument outDoc = new PdfDocument();
            try (ParcelFileDescriptor pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY);
                 PdfRenderer renderer = new PdfRenderer(pfd)) {
                int total = renderer.getPageCount();
                int written = 0;
                for (int i = 0; i < total; i++) {
                    if (cancellationSignal.isCanceled()) {
                        callback.onWriteCancelled();
                        return;
                    }
                    if (!containsPage(pages, i)) continue;

                    try (PdfRenderer.Page srcPage = renderer.openPage(i)) {
                        int w = Math.max(srcPage.getWidth() * 2, 1000);
                        int h = Math.max(srcPage.getHeight() * 2, 1400);
                        Bitmap colorBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                        colorBmp.eraseColor(Color.WHITE);
                        srcPage.render(colorBmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
                        Bitmap bwBmp = UiHelper.toGrayscale(colorBmp);
                        colorBmp.recycle();

                        PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(
                                srcPage.getWidth(), srcPage.getHeight(), written + 1).create();
                        PdfDocument.Page outPage = outDoc.startPage(pageInfo);
                        outPage.getCanvas().drawBitmap(
                                bwBmp,
                                null,
                                new Rect(0, 0, srcPage.getWidth(), srcPage.getHeight()),
                                null
                        );
                        bwBmp.recycle();
                        outDoc.finishPage(outPage);
                        written++;
                    }
                }
                try (FileOutputStream fos = new FileOutputStream(destination.getFileDescriptor())) {
                    outDoc.writeTo(fos);
                    fos.flush();
                }
                callback.onWriteFinished(new PageRange[]{PageRange.ALL_PAGES});
            } catch (Exception e) {
                callback.onWriteFailed(e.getMessage());
            } finally {
                outDoc.close();
            }
        }

        private boolean containsPage(PageRange[] ranges, int pageIndex) {
            if (ranges == null || ranges.length == 0) return true;
            for (PageRange range : ranges) {
                if (PageRange.ALL_PAGES.equals(range)) return true;
                if (pageIndex >= range.getStart() && pageIndex <= range.getEnd()) return true;
            }
            return false;
        }
    }
}
