package com.example.a24rp01094;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.a24rp01094.model.PrintJob;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;

/**
 * Adapter for Print Operator's separate Cancelled Jobs History list.
 */
public class CancelledJobAdapter extends RecyclerView.Adapter<CancelledJobAdapter.CancelledViewHolder> {

    public interface OnOpenArchivedPdf {
        void onOpenPdf(PrintJob job);
    }

    private final List<PrintJob> jobs = new ArrayList<>();
    private final OnOpenArchivedPdf listener;

    public CancelledJobAdapter(OnOpenArchivedPdf listener) {
        this.listener = listener;
    }

    public void setJobs(List<PrintJob> items) {
        jobs.clear();
        jobs.addAll(items);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public CancelledViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_cancelled_job, parent, false);
        return new CancelledViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull CancelledViewHolder holder, int position) {
        PrintJob job = jobs.get(position);
        holder.tvTitle.setText(job.documentTitle);
        holder.tvRequester.setText("Requester: " + job.requesterName + " (@" + job.requesterUsername + ")");
        holder.tvSpecs.setText(
                job.pageCount + " pages · " + job.copies + " copies · "
                        + job.getPrintModeLabel() + " · " + job.fileName
        );
        holder.tvDeletedAt.setText("Cancelled at (deleted_at): " + (job.deletedAt != null ? job.deletedAt : "Recorded"));
        holder.btnOpenPdf.setOnClickListener(v -> listener.onOpenPdf(job));
    }

    @Override
    public int getItemCount() {
        return jobs.size();
    }

    static class CancelledViewHolder extends RecyclerView.ViewHolder {
        final TextView tvTitle, tvRequester, tvSpecs, tvDeletedAt;
        final MaterialButton btnOpenPdf;

        CancelledViewHolder(@NonNull View itemView) {
            super(itemView);
            tvTitle = itemView.findViewById(R.id.tvHistTitle);
            tvRequester = itemView.findViewById(R.id.tvHistRequester);
            tvSpecs = itemView.findViewById(R.id.tvHistSpecs);
            tvDeletedAt = itemView.findViewById(R.id.tvHistDeletedAt);
            btnOpenPdf = itemView.findViewById(R.id.btnHistOpenPdf);
        }
    }
}
