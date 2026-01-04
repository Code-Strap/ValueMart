package com.valuemart.app.Utils.Products;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import com.valuemart.app.R;

import java.text.DecimalFormat;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ProductAdapter extends RecyclerView.Adapter<ProductAdapter.VH> {

    public interface OnProductClick { void onProductClick(Product product); }

    private static final String TAG = "ProductAdapter";
    private Context ctx;
    private List<Product> items;
    private OnProductClick listener;
    private DecimalFormat df = new DecimalFormat("#.##");

    public ProductAdapter(Context ctx, List<Product> items, OnProductClick listener){
        this.ctx = ctx;
        this.items = items;
        this.listener = listener;
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(ctx).inflate(R.layout.item_product, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int pos) {

        Product p = items.get(pos);
        if (p == null) return;

        h.tvName.setText(p.getName() != null ? p.getName() : "");
        h.tvPrice.setText("₹" + df.format(p.getPrice()));
        h.tvMrp.setText("₹" + df.format(p.getMrp()));

        // Safe, trimmed, final URL
        String tempUrl = (p.getImage() != null) ? p.getImage().trim() : "";
        final String imageUrl = tempUrl;
        Log.d(TAG, "pos=" + pos + " id=" + p.getId() + " url=" + imageUrl);

        String loadTarget = imageUrl.isEmpty() ? null : imageUrl;

        Glide.with(ctx)
                .load(loadTarget)
                .placeholder(R.drawable.ic_placeholder)
                .error(R.drawable.ic_placeholder)
                .centerCrop()
                .listener(new RequestListener<Drawable>() {
                    @Override
                    public boolean onLoadFailed(@Nullable GlideException e, Object model, Target<Drawable> target, boolean isFirstResource) {
                        Log.w(TAG, "Glide load FAILED for id=" + p.getId());
                        return false;
                    }

                    @Override
                    public boolean onResourceReady(Drawable resource, Object model, Target<Drawable> target,
                                                   com.bumptech.glide.load.DataSource dataSource, boolean isFirstResource) {
                        return false;
                    }
                })
                .into(h.ivProduct);

        // discount calc
        double mrp = p.getMrp();
        double price = p.getPrice();
        if (mrp > price && mrp > 0) {
            double savings = mrp - price;
            double percent = (savings / mrp) * 100.0;
            h.tvSavings.setText("saved ₹" + df.format(savings));
            h.tvDiscountTag.setText(Math.round(percent) + "% OFF");
            h.tvSavings.setVisibility(View.VISIBLE);
            h.tvDiscountTag.setVisibility(View.VISIBLE);
            h.tvMrp.setPaintFlags(h.tvMrp.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
        } else {
            h.tvSavings.setVisibility(View.GONE);
            h.tvDiscountTag.setVisibility(View.GONE);
            h.tvMrp.setPaintFlags(h.tvMrp.getPaintFlags() & (~android.graphics.Paint.STRIKE_THRU_TEXT_FLAG));
        }

        h.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onProductClick(p);
        });


        // -----------------------------------------
        // 🔥 FIRESTORE CART QUANTITY LOGIC START
        // -----------------------------------------
        String uid = FirebaseAuth.getInstance().getUid();
        String productId = p.getId();

        // 1️⃣ Load quantity from Firestore
        FirebaseFirestore.getInstance()
                .collection("users")
                .document(uid)
                .collection("cart")
                .document(productId)
                .addSnapshotListener((doc, error) -> {

                    if (error != null) {
                        Log.e("ProductAdapter", "Cart listener error", error);
                        return;
                    }

                    if (doc != null && doc.exists()) {
                        int qty = doc.getLong("qty").intValue();

                        h.layoutQty.setVisibility(View.VISIBLE);
                        h.btnQuickAdd.setVisibility(View.GONE);
                        h.tvQty.setText(String.valueOf(qty));

                    } else {
                        h.layoutQty.setVisibility(View.GONE);
                        h.btnQuickAdd.setVisibility(View.VISIBLE);
                    }
                });


        // 2️⃣ Quick Add clicked → Add item with qty=1
        h.btnQuickAdd.setOnClickListener(v -> {

            h.btnQuickAdd.setVisibility(View.GONE);
            h.layoutQty.setVisibility(View.VISIBLE);
            h.tvQty.setText("1");

            Map<String, Object> cartItem = new HashMap<>();
            cartItem.put("qty", 1);
            cartItem.put("name", p.getName());
            cartItem.put("price", p.getPrice());
            cartItem.put("image", p.getImage());

            FirebaseFirestore.getInstance()
                    .collection("users")
                    .document(uid)
                    .collection("cart")
                    .document(productId)
                    .set(cartItem);
        });


        // 3️⃣ Increase quantity
        h.btnPlus.setOnClickListener(v -> {
            int qty = Integer.parseInt(h.tvQty.getText().toString());
            qty++;

            h.tvQty.setText(String.valueOf(qty));

            Map<String, Object> map = new HashMap<>();
            map.put("qty", qty);

            FirebaseFirestore.getInstance()
                    .collection("users")
                    .document(uid)
                    .collection("cart")
                    .document(productId)
                    .set(map, SetOptions.merge());
        });


        // 4️⃣ Decrease quantity
        h.btnMinus.setOnClickListener(v -> {
            int qty = Integer.parseInt(h.tvQty.getText().toString());

            if (qty > 1) {
                qty--;
                h.tvQty.setText(String.valueOf(qty));

                FirebaseFirestore.getInstance()
                        .collection("users")
                        .document(uid)
                        .collection("cart")
                        .document(productId)
                        .update("qty", qty);
            } else {
                // qty = 1 → delete
                FirebaseFirestore.getInstance()
                        .collection("users")
                        .document(uid)
                        .collection("cart")
                        .document(productId)
                        .delete();

                h.layoutQty.setVisibility(View.GONE);
                h.btnQuickAdd.setVisibility(View.VISIBLE);
            }
        });

        // -----------------------------------------
        // 🔥 FIRESTORE CART LOGIC END
        // -----------------------------------------
    }

    @Override
    public int getItemCount() { return items != null ? items.size() : 0; }


    // -------------------------
    // ViewHolder
    // -------------------------
    static class VH extends RecyclerView.ViewHolder {

        ImageView ivProduct, btnQuickAdd, btnPlus, btnMinus;
        TextView tvName, tvPrice, tvMrp, tvSavings, tvDiscountTag, tvQty;
        View layoutQty;

        VH(@NonNull View v) {
            super(v);

            ivProduct = v.findViewById(R.id.imgProduct);
            tvName = v.findViewById(R.id.tvProductName);
            tvPrice = v.findViewById(R.id.tvPrice);
            tvMrp = v.findViewById(R.id.tvMrp);
            tvSavings = v.findViewById(R.id.tvSavings);
            tvDiscountTag = v.findViewById(R.id.tvDiscountTag);

            // NEW VIEWS FOR CART
            btnQuickAdd = v.findViewById(R.id.btnQuickAdd);
            layoutQty   = v.findViewById(R.id.layoutQty);
            btnPlus     = v.findViewById(R.id.btnPlus);
            btnMinus    = v.findViewById(R.id.btnMinus);
            tvQty       = v.findViewById(R.id.tvQty);
        }
    }
}
