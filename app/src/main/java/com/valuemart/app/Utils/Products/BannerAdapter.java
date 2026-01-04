package com.valuemart.app.Utils.Products;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import com.valuemart.app.R;
import java.util.List;

public class BannerAdapter extends RecyclerView.Adapter<BannerAdapter.VH> {

    public interface OnBannerClick {
        void onClick(BannerModel banner);
    }

    private Context ctx;
    private List<BannerModel> items;
    private OnBannerClick listener;

    public BannerAdapter(Context ctx, List<BannerModel> items, OnBannerClick listener) {
        this.ctx = ctx;
        this.items = items;
        this.listener = listener;
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(ctx).inflate(R.layout.item_banner, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        BannerModel b = items.get(position);

        // Only title now
        holder.tvTitle.setText(b.getTitle() != null ? b.getTitle() : "");

        // show progress while loading
        holder.progress.setVisibility(View.VISIBLE);
        holder.imgBanner.setImageDrawable(null);

        String imageUrl = b.getImageUrl();
        if (imageUrl != null && !imageUrl.isEmpty()) {
            Glide.with(ctx)
                    .load(imageUrl)
                    .centerCrop()
                    .into(holder.imgBanner);
        } else {
            holder.imgBanner.setImageResource(R.drawable.ic_placeholder);
        }

        holder.progress.setVisibility(View.GONE);

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onClick(b);
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        ImageView imgBanner;
        TextView tvTitle;
        ProgressBar progress;

        VH(@NonNull View itemView) {
            super(itemView);
            imgBanner = itemView.findViewById(R.id.imgBanner);
            tvTitle  = itemView.findViewById(R.id.tvBannerTitle);
            progress = itemView.findViewById(R.id.bannerProgress);
        }
    }
}
