package com.valuemart.app.Admin.Products;

import android.content.Context;
import android.os.SystemClock;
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
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * productAdapter with safe click handling (debounce + position checks).
 */
public class productAdapter extends RecyclerView.Adapter<productAdapter.ViewHolder> {

    public interface OnProductActionListener {
        void onItemClick(productModel product, int position);
        void onEdit(productModel product, int position);
        void onDelete(productModel product, int position);
    }

    private final Context context;
    private final List<productModel> originalList; // master
    private final List<productModel> displayList;  // filtered / sorted
    private OnProductActionListener listener;

    // debounce: shared last click time for edit to avoid rapid double taps
    private volatile long lastEditClickTime = 0L;
    private static final long EDIT_CLICK_DEBOUNCE_MS = 600L;

    public productAdapter(Context context, List<productModel> products) {
        this.context = context;
        this.originalList = products != null ? new ArrayList<>(products) : new ArrayList<>();
        this.displayList = new ArrayList<>(this.originalList);
    }

    public void setOnProductActionListener(OnProductActionListener listener) {
        this.listener = listener;
    }

    @NonNull
    @Override
    public productAdapter.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_product_simple, parent, false);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull productAdapter.ViewHolder holder, int position) {
        productModel p = displayList.get(position);

        holder.tvName.setText(p.getName() != null ? p.getName() : "");
        holder.tvPrice.setText("₹" + String.format("%.2f", p.getPrice()));

        if (p.isInStock()) {
            holder.tvStock.setText("In Stock");
            holder.tvStock.setTextColor(context.getResources().getColor(android.R.color.holo_green_dark));
            holder.tvStock.setBackgroundResource(R.drawable.bg_stock);
        } else {
            holder.tvStock.setText("Out of stock");
            holder.tvStock.setTextColor(context.getResources().getColor(android.R.color.holo_red_dark));
            holder.tvStock.setBackgroundResource(R.drawable.bg_stock);
        }

        // Load image with Glide (fallback to placeholder)
        String imageUrl = p.getImageUrl();
        Glide.with(context)
                .load(imageUrl != null && !imageUrl.isEmpty() ? imageUrl : R.drawable.ic_placeholder)
                .placeholder(R.drawable.ic_placeholder)
                .centerCrop()
                .into(holder.ivProduct);

        // item click -> use binding adapter position and guard
        holder.itemView.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos == RecyclerView.NO_POSITION) return;
            if (listener != null) listener.onItemClick(displayList.get(pos), pos);
        });

        // edit click -> debounce + safe position
        holder.btnEdit.setOnClickListener(v -> {
            long now = SystemClock.elapsedRealtime();
            if (now - lastEditClickTime < EDIT_CLICK_DEBOUNCE_MS) return; // ignore spurious fast clicks
            lastEditClickTime = now;

            int pos = holder.getBindingAdapterPosition();
            if (pos == RecyclerView.NO_POSITION) return;
            if (listener != null) listener.onEdit(displayList.get(pos), pos);
        });

        // delete click -> safe position
        holder.btnDelete.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos == RecyclerView.NO_POSITION) return;
            if (listener != null) listener.onDelete(displayList.get(pos), pos);
        });
    }

    @Override
    public int getItemCount() {
        return displayList.size();
    }

    public productModel getItem(int position) {
        return displayList.get(position);
    }

    // Replace entire dataset
    public void setProducts(List<productModel> products) {
        originalList.clear();
        if (products != null) originalList.addAll(products);
        // reset display list
        displayList.clear();
        displayList.addAll(originalList);
        notifyDataSetChanged();
    }

    // Add single product (useful on create)
    public void addProduct(productModel p) {
        originalList.add(0, p); // add at top for new arrival
        displayList.add(0, p);
        notifyItemInserted(0);
    }

    // Remove (by id)
    public void removeProductById(String productId) {
        for (int i = originalList.size() - 1; i >= 0; i--) {
            if (originalList.get(i).getId().equals(productId)) {
                originalList.remove(i);
            }
        }
        for (int i = displayList.size() - 1; i >= 0; i--) {
            if (displayList.get(i).getId().equals(productId)) {
                int pos = i;
                displayList.remove(i);
                notifyItemRemoved(pos);
            }
        }
    }

    // Search filter by name (case-insensitive)
    public void filterByQuery(String query) {
        String q = query == null ? "" : query.trim().toLowerCase();
        displayList.clear();
        if (q.isEmpty()) {
            displayList.addAll(originalList);
        } else {
            for (productModel p : originalList) {
                if (p.getName() != null && p.getName().toLowerCase().contains(q)) {
                    displayList.add(p);
                }
            }
        }
        notifyDataSetChanged();
    }

    // Filter by stock status (true = show out of stock only, false = show all)
    public void filterOutOfStock(boolean onlyOutOfStock) {
        displayList.clear();
        if (!onlyOutOfStock) {
            displayList.addAll(originalList);
        } else {
            for (productModel p : originalList) {
                if (!p.isInStock()) displayList.add(p);
            }
        }
        notifyDataSetChanged();
    }

    // Sort: "new" = newest first (by createdAt), "low" = price asc, "high" = price desc
    public void sort(String mode) {
        if (mode == null) return;
        switch (mode) {
            case "new":
                Collections.sort(displayList, (a, b) -> Long.compare(b.getCreatedAt(), a.getCreatedAt()));
                break;
            case "low":
                Collections.sort(displayList, Comparator.comparingDouble(productModel::getPrice));
                break;
            case "high":
                Collections.sort(displayList, (a, b) -> Double.compare(b.getPrice(), a.getPrice()));
                break;
            default:
                // no-op
                break;
        }
        notifyDataSetChanged();
    }

    // Reset filters & sorts
    public void resetFilters() {
        displayList.clear();
        displayList.addAll(originalList);
        notifyDataSetChanged();
    }

    // Return copy of current displayed list
    public List<productModel> getDisplayedList() {
        return new ArrayList<>(displayList);
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        ImageView ivProduct;
        TextView tvName, tvPrice, tvStock;
        ImageButton btnEdit, btnDelete;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            ivProduct = itemView.findViewById(R.id.imgProduct);
            tvName = itemView.findViewById(R.id.tvProductName);
            tvPrice = itemView.findViewById(R.id.tvProductPrice);
            tvStock = itemView.findViewById(R.id.tvStockStatus);
            btnEdit = itemView.findViewById(R.id.btnEdit);
            btnDelete = itemView.findViewById(R.id.btnDelete);
        }
    }
}
