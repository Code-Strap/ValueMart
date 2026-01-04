package com.valuemart.app.Utils.Products;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.firebase.firestore.FirebaseFirestore;
import com.valuemart.app.R;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CartAdapter extends RecyclerView.Adapter<CartAdapter.VH> {

    private final Context ctx;
    private final List<CartItem> list;
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final String uid;

    private final OnCartChanged listener;

    public interface OnCartChanged {
        void onCartUpdated();
    }

    public CartAdapter(Context ctx, List<CartItem> list, String uid, OnCartChanged listener) {
        this.ctx = ctx;
        this.list = list;
        this.uid = uid;
        this.listener = listener;
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(ctx).inflate(R.layout.item_cart_product, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int pos) {

        CartItem item = list.get(pos);

        h.tvName.setText(item.name);
        h.tvPrice.setText("₹" + item.price);
        h.tvQty.setText(String.valueOf(item.qty));

        Glide.with(ctx)
                .load(item.image)
                .placeholder(R.drawable.ic_placeholder)
                .into(h.imgProduct);

        // ===========================
        // FETCH STOCK FROM PRODUCTS COLLECTION
        // ===========================
        db.collection("products")
                .document(item.productId)
                .get()
                .addOnSuccessListener(doc -> {

                    if (doc.exists()) {

                        boolean liveStock = doc.contains("inStock") && doc.getBoolean("inStock");
                        int liveMax = doc.contains("maxQty") ? doc.getLong("maxQty").intValue() : 99;

                        item.inStock = liveStock;
                        item.maxQty = liveMax;

                        updateStockUI(h, item);
                    }
                });

        // Button actions
        h.btnPlus.setOnClickListener(v -> {

            if (!item.inStock) {
                Toast.makeText(ctx, "Item out of stock", Toast.LENGTH_SHORT).show();
                return;
            }

            if (item.qty >= item.maxQty) {
                Toast.makeText(ctx, "Max " + item.maxQty + " allowed", Toast.LENGTH_SHORT).show();
                return;
            }

            item.qty++;
            h.tvQty.setText(String.valueOf(item.qty));
            updateItem(item);
        });

        h.btnMinus.setOnClickListener(v -> {

            if (item.qty > 1) {
                item.qty--;
                h.tvQty.setText(String.valueOf(item.qty));
                updateItem(item);

            } else {
                deleteItem(item, pos);
            }
        });

        h.btnDelete.setOnClickListener(v -> deleteItem(item, pos));
    }

    @Override
    public int getItemCount() {
        return list.size();
    }

    // ===============================
    // UPDATE STOCK UI
    // ===============================
    private void updateStockUI(@NonNull VH h, CartItem item) {

        if (!item.inStock) {
            h.tvOutOfStock.setVisibility(View.VISIBLE);
            h.btnPlus.setEnabled(false);
            h.btnMinus.setEnabled(false);

        } else {
            h.tvOutOfStock.setVisibility(View.GONE);
            h.btnPlus.setEnabled(true);
            h.btnMinus.setEnabled(true);
        }
    }

    // ===============================
    // DELETE ITEM
    // ===============================
    private void deleteItem(CartItem item, int pos) {
        db.collection("users")
                .document(uid)
                .collection("cart")
                .document(item.productId)
                .delete()
                .addOnSuccessListener(aVoid -> {

                    list.remove(pos);
                    notifyItemRemoved(pos);

                    if (listener != null) listener.onCartUpdated();
                });
    }

    // ===============================
    // UPDATE ITEM
    // ===============================
    private void updateItem(CartItem item) {

        Map<String, Object> map = new HashMap<>();
        map.put("qty", item.qty);
        map.put("name", item.name);
        map.put("price", item.price);
        map.put("image", item.image);
        map.put("inStock", item.inStock);
        map.put("maxQty", item.maxQty);

        db.collection("users")
                .document(uid)
                .collection("cart")
                .document(item.productId)
                .set(map);

        if (listener != null) listener.onCartUpdated();
    }

    static class VH extends RecyclerView.ViewHolder {

        ImageView imgProduct, btnPlus, btnMinus, btnDelete;
        TextView tvName, tvPrice, tvQty, tvOutOfStock;

        VH(@NonNull View v) {
            super(v);

            imgProduct = v.findViewById(R.id.imgProduct);
            btnPlus = v.findViewById(R.id.btnPlus);
            btnMinus = v.findViewById(R.id.btnMinus);
            btnDelete = v.findViewById(R.id.btnDelete);
            tvName = v.findViewById(R.id.tvName);
            tvPrice = v.findViewById(R.id.tvPrice);
            tvQty = v.findViewById(R.id.tvQty);
            tvOutOfStock = v.findViewById(R.id.tvOutOfStock);
        }
    }
}
