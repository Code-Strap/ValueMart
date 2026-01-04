package com.valuemart.app.Utils.Products;

import android.content.Context;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.valuemart.app.R;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class SearchAdapter extends RecyclerView.Adapter<SearchAdapter.VH> {

    private List<SearchModel> items;
    private Context ctx;
    private int layoutRes; // R.layout.item_search or R.layout.item_product
    private OnItemClickListener listener;

    public interface OnItemClickListener {
        void onItemClick(SearchModel item);
        void onQuickAdd(SearchModel item);
    }

    public SearchAdapter(List<SearchModel> items, Context ctx, int layoutRes) {
        this.items = items == null ? new ArrayList<>() : items;
        this.ctx = ctx;
        this.layoutRes = layoutRes;
    }

    public void setOnItemClickListener(OnItemClickListener l) { this.listener = l; }

    public void setItems(List<SearchModel> newItems) {
        this.items = newItems == null ? new ArrayList<>() : newItems;
        notifyDataSetChanged();
    }

    public int getItemCount() { return items == null ? 0 : items.size(); }

    public void setLayoutRes(int layoutRes) { this.layoutRes = layoutRes; notifyDataSetChanged(); }

    @NonNull
    @Override public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(layoutRes, parent, false);
        return new VH(v, layoutRes);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        SearchModel p = items.get(position);
        if (layoutRes == R.layout.item_search) {
            holder.tvName.setText(p.getName() == null ? "" : p.getName());
            holder.tvPrice.setText(formatPrice(p.getPrice()));
            holder.tvDescription.setText(p.getDescription() == null ? "" : p.getDescription());

            bindImage(holder.ivImage, p.getImageUrl());
        } else { // grid (R.layout.item_product)
            holder.tvProductNameGrid.setText(p.getName() == null ? "" : p.getName());
            holder.tvPriceGrid.setText(formatPrice(p.getPrice()));

            // MRP and savings logic
            Double mrp = p.getMrp();
            Double price = p.getPrice();
            if (mrp != null && price != null && mrp > price) {
                holder.tvMrpGrid.setVisibility(View.VISIBLE);
                holder.tvMrpGrid.setText(formatPrice(mrp));
                holder.tvMrpGrid.setPaintFlags(holder.tvMrpGrid.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);

                holder.tvSavingsGrid.setVisibility(View.VISIBLE);
                holder.tvSavingsGrid.setText(String.format(Locale.getDefault(), "Save ₹%.0f", (mrp - price)));
            } else {
                holder.tvMrpGrid.setVisibility(View.GONE);
                holder.tvSavingsGrid.setVisibility(View.GONE);
            }

            // Discount badge
            Double disc = p.getDiscountPercent();
            if (disc == null) disc = p.getCalculatedDiscountPercent();
            if (disc != null && disc > 0.0) {
                holder.tvDiscountTagGrid.setVisibility(View.VISIBLE);
                holder.tvDiscountTagGrid.setText(String.format(Locale.getDefault(), "%.0f%% OFF", disc));
            } else {
                holder.tvDiscountTagGrid.setVisibility(View.GONE);
            }

            bindImage(holder.ivImageGrid, p.getImageUrl());

            if (holder.btnQuickAdd != null) holder.btnQuickAdd.setOnClickListener(v -> {
                if (listener != null) listener.onQuickAdd(p);
            });
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onItemClick(p);
        });
    }

    private String formatPrice(Double price) {
        if (price == null) return "₹ --";
        // if zero treat as either 0 or missing; show with 2 decimals
        return String.format(Locale.getDefault(), "₹ %.2f", price);
    }

    private void bindImage(ImageView iv, String url) {
        if (!TextUtils.isEmpty(url)) {
            Glide.with(ctx)
                    .load(url)
                    .placeholder(R.drawable.ic_placeholder)
                    .error(R.drawable.ic_placeholder)
                    .centerCrop()
                    .into(iv);
        } else {
            iv.setImageResource(R.drawable.ic_placeholder);
        }
    }

    static class VH extends RecyclerView.ViewHolder {
        // list
        ImageView ivImage;
        TextView tvName, tvPrice, tvDescription;

        // grid
        ImageView ivImageGrid;
        TextView tvProductNameGrid, tvPriceGrid, tvMrpGrid, tvSavingsGrid, tvDiscountTagGrid;
        ImageButton btnQuickAdd;

        VH(@NonNull View itemView, int layoutRes) {
            super(itemView);
            if (layoutRes == R.layout.item_search) {
                ivImage = itemView.findViewById(R.id.ivProductImage);
                tvName = itemView.findViewById(R.id.tvProductName);
                tvPrice = itemView.findViewById(R.id.tvProductPrice);
                tvDescription = itemView.findViewById(R.id.tvProductDesc);
            } else {
                ivImageGrid = itemView.findViewById(R.id.imgProduct);
                tvProductNameGrid = itemView.findViewById(R.id.tvProductName);
                tvPriceGrid = itemView.findViewById(R.id.tvPrice);
                tvMrpGrid = itemView.findViewById(R.id.tvMrp);
                tvSavingsGrid = itemView.findViewById(R.id.tvSavings);
                tvDiscountTagGrid = itemView.findViewById(R.id.tvDiscountTag);
                btnQuickAdd = itemView.findViewById(R.id.btnQuickAdd);
            }
        }
    }
}
