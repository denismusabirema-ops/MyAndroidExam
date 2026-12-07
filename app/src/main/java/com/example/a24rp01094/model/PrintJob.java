package com.example.a24rp01094.model;

import org.json.JSONObject;

import java.io.Serializable;

/**
 * Represents a row from print_requests joined with requester details.
 */
public class PrintJob implements Serializable {
    public int requestId;
    public int requesterId;
    public String requesterName;
    public String requesterUsername;
    public String documentTitle;
    public int pageCount;
    public int copies;
    public int totalSheets;
    public String printMode;
    public String filePath;
    public String fileName;
    public String status;
    public String displayStatus;
    public boolean isCancelled;
    public String createdAt;
    public String deletedAt;

    public static PrintJob fromJson(JSONObject obj) {
        PrintJob job = new PrintJob();
        job.requestId = obj.optInt("request_id", 0);
        job.requesterId = obj.optInt("requester_id", 0);
        job.requesterName = obj.optString("requester_name", "");
        job.requesterUsername = obj.optString("requester_username", "");
        job.documentTitle = obj.optString("document_title", "");
        job.pageCount = obj.optInt("page_count", 1);
        job.copies = obj.optInt("copies", 1);
        job.totalSheets = obj.optInt("total_sheets", job.pageCount * job.copies);
        job.printMode = obj.optString("print_mode", "black_and_white");
        job.filePath = obj.optString("file_path", "");
        job.fileName = obj.optString("file_name", "document.pdf");
        job.status = obj.optString("status", "pending");
        job.displayStatus = obj.optString("display_status", job.status);
        job.isCancelled = obj.optBoolean("is_cancelled", false);
        job.createdAt = obj.optString("created_at", "");
        job.deletedAt = obj.isNull("deleted_at") ? null : obj.optString("deleted_at", null);
        return job;
    }

    public boolean isPending() {
        return !isCancelled && "pending".equals(status);
    }

    public boolean isInProgress() {
        return !isCancelled && "in_progress".equals(status);
    }

    public boolean isReady() {
        return !isCancelled && "ready".equals(status);
    }

    public String getPrintModeLabel() {
        return "colour".equals(printMode) ? "Colour" : "Black & White";
    }

    public String getStatusLabel() {
        if (isCancelled || "cancelled".equals(displayStatus)) {
            return "Cancelled";
        }
        switch (status) {
            case "in_progress":
                return "In Progress";
            case "ready":
                return "Ready";
            default:
                return "Pending";
        }
    }
}
