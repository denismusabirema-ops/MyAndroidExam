package com.example.a24rp01094;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AlphaAnimation;
import android.view.animation.AnimationSet;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.TranslateAnimation;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.a24rp01094.model.PrintJob;
import com.example.a24rp01094.ui.UiHelper;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;

/**
 * RecyclerView adapter displaying active print jobs with role-appropriate actions.
 */
public class PrintJobAdapter extends RecyclerView.Adapter<PrintJobAdapter.JobViewHolder> {

    public interface JobActionListener {
        void onJobClicked(PrintJob job);
        void onOpenPdf(PrintJob job);
        void onEditJob(PrintJob job);
        void onCancelJob(PrintJob job);
        void onAdvanceStatus(PrintJob job, String nextStatus);
    }

    private final List<PrintJob> jobs = new ArrayList<>();
    private final boolean isOperator;
    private final JobActionListener listener;
    private int lastAnimatedPos = -1;

    public PrintJobAdapter(boolean isOperator, JobActionListener listener) {
        this.isOperator = isOperator;
        this.listener = listener;
    }

    public void setJobs(List<PrintJob> updated) {
        jobs.clear();
        jobs.addAll(updated);
        lastAnimatedPos = -1;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public JobViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_print_job, parent, false);
        return new JobViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull JobViewHolder holder, int position) {
        PrintJob job = jobs.get(position);
        holder.tvTitle.setText(job.documentTitle);
        holder.tvSpecs.setText(
                job.pageCount + " pages · " + job.copies + " copies ("
                        + job.totalSheets + " sheets) · " + job.getPrintModeLabel()
        );
        holder.tvMetaTime.setText("Submitted: " + job.createdAt + " · " + job.fileName);

        UiHelper.styleStatusBadge(holder.itemView.getContext(), holder.tvStatus, job);
        UiHelper.stylePipelineBars(
                holder.itemView.getContext(), job,
                holder.stepPending, holder.stepProgress, holder.stepReady
        );

        if (isOperator) {
            holder.tvRequester.setVisibility(View.VISIBLE);
            holder.tvRequester.setText("Requested by: " + job.requesterName + " (@" + job.requesterUsername + ")");
            holder.btnEdit.setVisibility(View.GONE);
            holder.btnCancel.setVisibility(View.GONE);
            holder.btnOpenPdf.setVisibility(View.VISIBLE);

            if (job.isPending()) {
                holder.btnAdvance.setVisibility(View.VISIBLE);
                holder.btnAdvance.setText("Start Printing");
                holder.btnAdvance.setOnClickListener(v -> listener.onAdvanceStatus(job, "in_progress"));
            } else if (job.isInProgress()) {
                holder.btnAdvance.setVisibility(View.VISIBLE);
                holder.btnAdvance.setText("Mark Ready");
                holder.btnAdvance.setOnClickListener(v -> listener.onAdvanceStatus(job, "ready"));
            } else {
                holder.btnAdvance.setVisibility(View.GONE);
            }
        } else {
            holder.tvRequester.setVisibility(View.GONE);
            holder.btnAdvance.setVisibility(View.GONE);
            holder.btnOpenPdf.setVisibility(View.VISIBLE);

            boolean canModify = job.isPending();
            holder.btnEdit.setVisibility(canModify ? View.VISIBLE : View.GONE);
            holder.btnCancel.setVisibility(canModify ? View.VISIBLE : View.GONE);
            holder.btnEdit.setOnClickListener(v -> listener.onEditJob(job));
            holder.btnCancel.setOnClickListener(v -> listener.onCancelJob(job));
        }

        holder.btnOpenPdf.setOnClickListener(v -> listener.onOpenPdf(job));
        holder.itemView.setOnClickListener(v -> listener.onJobClicked(job));
        animateCardIfNeeded(holder.itemView, position);
    }

    private void animateCardIfNeeded(View view, int position) {
        if (position > lastAnimatedPos) {
            AnimationSet anim = new AnimationSet(true);
            anim.setInterpolator(new DecelerateInterpolator());
            anim.setDuration(220);
            AlphaAnimation alpha = new AlphaAnimation(0.25f, 1f);
            TranslateAnimation slide = new TranslateAnimation(0f, 0f, 24f, 0f);
            anim.addAnimation(alpha);
            anim.addAnimation(slide);
            view.startAnimation(anim);
            lastAnimatedPos = position;
        }
    }

    @Override
    public int getItemCount() {
        return jobs.size();
    }

    static class JobViewHolder extends RecyclerView.ViewHolder {
        final TextView tvTitle, tvStatus, tvRequester, tvSpecs, tvMetaTime;
        final View stepPending, stepProgress, stepReady;
        final MaterialButton btnOpenPdf, btnEdit, btnCancel, btnAdvance;

        JobViewHolder(@NonNull View itemView) {
            super(itemView);
            tvTitle = itemView.findViewById(R.id.tvItemTitle);
            tvStatus = itemView.findViewById(R.id.tvItemStatus);
            tvRequester = itemView.findViewById(R.id.tvItemRequester);
            tvSpecs = itemView.findViewById(R.id.tvItemSpecs);
            tvMetaTime = itemView.findViewById(R.id.tvItemMetaTime);
            stepPending = itemView.findViewById(R.id.stepPendingBar);
            stepProgress = itemView.findViewById(R.id.stepProgressBar);
            stepReady = itemView.findViewById(R.id.stepReadyBar);
            btnOpenPdf = itemView.findViewById(R.id.btnItemOpenPdf);
            btnEdit = itemView.findViewById(R.id.btnItemEdit);
            btnCancel = itemView.findViewById(R.id.btnItemCancel);
            btnAdvance = itemView.findViewById(R.id.btnItemAdvanceStatus);
        }
    }
}
