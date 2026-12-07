package com.example.a24rp01094.ui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;

/**
 * Generates a deterministic Code-39-style visual barcode bitmap unique to each print ticket.
 */
public final class TicketBarcodeGenerator {
    private TicketBarcodeGenerator() {}

    public static Bitmap generateForJob(int requestId, int requesterId, String status) {
        String seed = "24RP-" + requestId + "-" + requesterId + "-" + (status != null ? status : "pending");
        int width = 540;
        int height = 72;
        Bitmap bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        canvas.drawColor(Color.TRANSPARENT);

        Paint paint = new Paint();
        paint.setColor(0xFF0F172A);
        paint.setStyle(Paint.Style.FILL);

        // Guard bars on left
        int x = 8;
        canvas.drawRect(x, 4, x + 4, height - 4, paint); x += 8;
        canvas.drawRect(x, 4, x + 4, height - 4, paint); x += 10;

        int hash = 17;
        for (int i = 0; i < seed.length(); i++) {
            hash = 31 * hash + seed.charAt(i);
        }

        int maxRight = width - 26;
        int idx = 0;
        while (x < maxRight) {
            int charVal = seed.charAt(idx % seed.length()) + (hash >>> (idx % 16));
            int barWidth = ((charVal & 0x03) + 1) * 3; // 3, 6, 9, or 12 px
            int gapWidth = (((charVal >> 2) & 0x03) + 1) * 3;
            if (x + barWidth > maxRight) break;
            canvas.drawRect(x, 4, x + barWidth, height - 4, paint);
            x += barWidth + gapWidth;
            idx++;
        }

        // Guard bars on right
        canvas.drawRect(width - 20, 4, width - 16, height - 4, paint);
        canvas.drawRect(width - 12, 4, width - 8, height - 4, paint);

        return bmp;
    }
}
