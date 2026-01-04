package com.valuemart.app.Utils.Products;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.graphics.Paint;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.valuemart.app.R;

import java.util.List;

public class TopArrivalAdapter extends RecyclerView.Adapter<TopArrivalAdapter.VH> {

    public interface OnItemClick {
        void onClick(Product product);
    }

    private Context context;
    private List<Product> list;
    private OnItemClick listener;

    public TopArrivalAdapter(Context context, List<Product> list, OnItemClick listener) {
        this.context = context;
        this.list = list;
        this.listener = listener;
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(context)
                .inflate(R.layout.item_top_arrival, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        Product p = list.get(position);

        holder.tvName.setText(p.getName() != null ? p.getName() : "");

        // price & mrp
        holder.tvPrice.setText("₹" + Math.round(p.getPrice()));
        holder.tvMrp.setText("₹" + Math.round(p.getMrp()));

        // strike-through + slight fade for MRP
        holder.tvMrp.setPaintFlags(holder.tvMrp.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
        holder.tvMrp.setAlpha(0.7f);

        // Load image (uses Glide)
        String img = p.getImage();
        if (img != null && !img.isEmpty()) {
            Glide.with(context).load(img).centerCrop().into(holder.img);
        } else {
            holder.img.setImageResource(R.drawable.ic_placeholder);
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onClick(p);
        });
    }

    @Override
    public int getItemCount() {
        return list.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        ImageView img;
        TextView tvName, tvPrice, tvMrp;

        VH(@NonNull View itemView) {
            super(itemView);
            img = itemView.findViewById(R.id.imgTopArrival);
            tvName = itemView.findViewById(R.id.tvTopName);
            tvPrice = itemView.findViewById(R.id.tvTopPrice);
            tvMrp = itemView.findViewById(R.id.tvTopMrp);
        }
    }
}
