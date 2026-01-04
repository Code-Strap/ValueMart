package com.valuemart.app.Users;

import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;
import com.valuemart.app.R;
import com.valuemart.app.Utils.Products.CartAdapter;
import com.valuemart.app.Utils.Products.CartItem;

import java.util.ArrayList;
import java.util.List;

public class CartActivity extends AppCompatActivity {

    private MaterialToolbar toolbarCart;
    private RecyclerView rvCart;

    private TextView tvTotalItems, tvTotalPrice, tvDeliveryCharge, tvFinalPayable, tvFreeDeliveryMsg;
    private ProgressBar pbFreeDelivery;
    private LinearLayout freeDeliveryBox;

    private FirebaseFirestore db;
    private String uid;

    private CartAdapter adapter;
    private final List<CartItem> cartList = new ArrayList<>();
    private ImageView imgEmptyCart;
    private TextView tvEmptyCartMsg;


    // ADMIN RULES
    private int freeDeliveryLimit = 99;
    private int deliveryCharge = 25;

    private double subtotal = 0;
    private double finalTotal = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cart);

        db = FirebaseFirestore.getInstance();
        uid = FirebaseAuth.getInstance().getUid();

        bindViews();
        setupToolbar();
        setupRecycler();

        loadDeliveryRules();
        loadCartItems();
    }

    private void bindViews() {

        toolbarCart = findViewById(R.id.toolbarCart);
        rvCart = findViewById(R.id.rvCart);

        tvTotalItems = findViewById(R.id.tvTotalItems);
        tvTotalPrice = findViewById(R.id.tvTotalPrice);
        tvDeliveryCharge = findViewById(R.id.tvDeliveryCharge);
        tvFinalPayable = findViewById(R.id.tvFinalPayable);
        tvFreeDeliveryMsg = findViewById(R.id.tvFreeDeliveryMsg);

        pbFreeDelivery = findViewById(R.id.pbFreeDelivery);
        freeDeliveryBox = findViewById(R.id.freeDeliveryBox);
        imgEmptyCart = findViewById(R.id.imgEmptyCart);
        tvEmptyCartMsg = findViewById(R.id.tvEmptyCartMsg);

    }

    private void setupToolbar() {
        toolbarCart.setNavigationOnClickListener(v -> onBackPressed());
    }

    private void setupRecycler() {
        adapter = new CartAdapter(this, cartList, uid, () -> {
            calculateTotals();
            updateEmptyState();   // ← ADD THIS
        });

        rvCart.setLayoutManager(new LinearLayoutManager(this));
        rvCart.setAdapter(adapter);
    }

    /** LOAD DELIVERY RULES FROM ADMIN PANEL */
    private void loadDeliveryRules() {
        db.collection("appConfig")
                .document("deliveryRules")
                .get()
                .addOnSuccessListener(doc -> {

                    if (doc.exists()) {

                        if (doc.contains("freeDeliveryLimit"))
                            freeDeliveryLimit = doc.getLong("freeDeliveryLimit").intValue();

                        if (doc.contains("deliveryCharge"))
                            deliveryCharge = doc.getLong("deliveryCharge").intValue();
                    }

                    calculateTotals();
                })
                .addOnFailureListener(e -> Log.e("Cart", "Load rules failed: " + e.getMessage()));
    }

    /** LOAD CART ITEMS */
    private void loadCartItems() {

        if (uid == null) {
            Toast.makeText(this, "Login required", Toast.LENGTH_SHORT).show();
            return;
        }

        db.collection("users")
                .document(uid)
                .collection("cart")
                .get()
                .addOnSuccessListener(this::handleCartLoad)
                .addOnFailureListener(e -> Toast.makeText(this, "Failed to load cart", Toast.LENGTH_SHORT).show());
    }

    private void handleCartLoad(QuerySnapshot snap) {

        cartList.clear();

        for (DocumentSnapshot doc : snap.getDocuments()) {

            String id = doc.getId();
            String name = doc.getString("name");
            String img = doc.getString("image");
            double price = doc.getDouble("price");
            int qty = doc.getLong("qty").intValue();

            boolean inStock = doc.contains("inStock") && doc.getBoolean("inStock");
            int maxQty = doc.contains("maxQty") ? doc.getLong("maxQty").intValue() : 99;

            cartList.add(new CartItem(id, name, img, price, qty, inStock, maxQty));
        }

        adapter.notifyDataSetChanged();
        calculateTotals();
        updateEmptyState();
    }

    /** CALCULATE TOTALS */
    private void calculateTotals() {

        subtotal = 0;
        int count = 0;

        for (CartItem item : cartList) {
            subtotal += (item.price * item.qty);
            count += item.qty;
        }

        tvTotalItems.setText("Items: " + count);
        tvTotalPrice.setText("₹" + subtotal);

        if (subtotal >= freeDeliveryLimit) {
            tvDeliveryCharge.setText("Free");
            finalTotal = subtotal;
        } else {
            tvDeliveryCharge.setText("₹" + deliveryCharge);
            finalTotal = subtotal + deliveryCharge;
        }

        tvFinalPayable.setText("₹" + finalTotal);

        updateFreeDeliveryProgress();
    }

    private void updateFreeDeliveryProgress() {

        if (subtotal >= freeDeliveryLimit) {
            freeDeliveryBox.setVisibility(View.GONE);
            return;
        }

        freeDeliveryBox.setVisibility(View.VISIBLE);

        int remaining = (int) (freeDeliveryLimit - subtotal);
        tvFreeDeliveryMsg.setText("Add items worth ₹" + remaining + " more for free delivery");

        pbFreeDelivery.setProgress((int) ((subtotal / freeDeliveryLimit) * 100));
    }
    private void updateEmptyState() {

        boolean isEmpty = cartList.isEmpty();

        if (isEmpty) {
            imgEmptyCart.setVisibility(View.VISIBLE);
            tvEmptyCartMsg.setVisibility(View.VISIBLE);

            rvCart.setVisibility(View.GONE);
            freeDeliveryBox.setVisibility(View.GONE);
            findViewById(R.id.paymentSection).setVisibility(View.GONE);
            findViewById(R.id.bottomBar).setVisibility(View.GONE);

        } else {
            imgEmptyCart.setVisibility(View.GONE);
            tvEmptyCartMsg.setVisibility(View.GONE);

            rvCart.setVisibility(View.VISIBLE);
            findViewById(R.id.paymentSection).setVisibility(View.VISIBLE);
            findViewById(R.id.bottomBar).setVisibility(View.VISIBLE);
        }
    }

}
