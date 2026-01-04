package com.valuemart.app.Admin.Products;

import android.content.Context;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.valuemart.app.R;

import java.util.List;

public class ProductImagesAdapter extends RecyclerView.Adapter<ProductImagesAdapter.VH> {

    public interface OnImageAction { void onRemove(int position); }

    private final Context ctx;
    private final List<Uri> uris;
    private final OnImageAction action;

    public ProductImagesAdapter(Context ctx, List<Uri> uris, OnImageAction action) {
        this.ctx = ctx;
        this.uris = uris;
        this.action = action;
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(ctx).inflate(R.layout.item_selected_image, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        Uri uri = uris.get(position);
        try {
            holder.img.setImageURI(uri);
        } catch (Exception e) {
            holder.img.setImageResource(R.drawable.ic_placeholder);
        }

        holder.btnRemove.setOnClickListener(v -> {
            if (action != null) action.onRemove(holder.getAdapterPosition());
        });
    }

    @Override public int getItemCount() { return uris == null ? 0 : uris.size(); }

    static class VH extends RecyclerView.ViewHolder {
        ImageView img, btnRemove;
        VH(@NonNull View itemView) {
            super(itemView);
            img = itemView.findViewById(R.id.imgSelected);
            btnRemove = itemView.findViewById(R.id.btnRemove);
        }
    }
}
