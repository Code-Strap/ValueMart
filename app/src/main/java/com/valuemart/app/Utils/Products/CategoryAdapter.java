package com.valuemart.app.Utils.Products;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import com.valuemart.app.R;

import java.util.List;

public class CategoryAdapter extends RecyclerView.Adapter<CategoryAdapter.VH> {
    public interface OnCategoryClick { void onCategoryClick(Category category); }

    private Context ctx;
    private List<Category> list;
    private OnCategoryClick listener;

    public CategoryAdapter(Context ctx, List<Category> list, OnCategoryClick listener){
        this.ctx = ctx; this.list = list; this.listener = listener;
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(ctx).inflate(R.layout.item_category, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        Category c = list.get(position);
        holder.tvName.setText(c.getName());
        Glide.with(ctx).load(c.getImage()).centerCrop().into(holder.iv);
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onCategoryClick(c);
        });
    }

    @Override public int getItemCount() { return list.size(); }

    static class VH extends RecyclerView.ViewHolder {
        ImageView iv;
        TextView tvName;
        VH(@NonNull View v){
            super(v);
            iv = v.findViewById(R.id.ivCategoryImage);    // make sure item_category has this id
            tvName = v.findViewById(R.id.tvCategoryName); // make sure item_category has this id
        }
    }
}
