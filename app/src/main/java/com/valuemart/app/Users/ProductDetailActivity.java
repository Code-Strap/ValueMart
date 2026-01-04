package com.valuemart.app.Users;

import android.content.Intent;
import android.graphics.Paint;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;
import com.valuemart.app.R;
import com.valuemart.app.Utils.Products.Product;
import com.valuemart.app.Utils.Products.ProductAdapter;
import com.valuemart.app.Utils.Products.ProductImagePagerAdapter;
import com.valuemart.app.Utils.Products.TopArrivalAdapter;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * ProductDetailActivity — cleaned, single related-products loader.
 */
public class ProductDetailActivity extends AppCompatActivity {

    private static final String TAG = "ProductDetailActivity";

    // Toolbar
    private MaterialToolbar toolbarDetail;

    // ViewPager (images)
    private ViewPager2 vpImages;
    private TabLayout tlImageIndicator;
    private ProgressBar progressGallery;

    // Text fields
    private TextView tvName, tvPrice, tvMrp, tvDiscount, tvDesc, tvToggleDesc, tvStockHint;

    // Related products
    private androidx.recyclerview.widget.RecyclerView rvRelated;
    private TopArrivalAdapter relatedAdapter;
    private final List<Product> relatedList = new ArrayList<>();

    // Bottom buttons
    private MaterialButton btnAddCart, btnBuyNow;
    LinearLayout layoutQty;
    ImageView btnPlus, btnMinus;
    TextView tvQty;

    // Firestore
    private FirebaseFirestore db;

    private String productId, uid;
    private Product product;
    private String productCategoryName;
    private final List<String> imageUrls = new ArrayList<>();

    private final DecimalFormat df = new DecimalFormat("0.00");

    // Mediator so we can detach in onDestroy
    private TabLayoutMediator tabMediator = null;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_product_detail);

        db = FirebaseFirestore.getInstance();
        uid = FirebaseAuth.getInstance().getUid();


        btnAddCart = findViewById(R.id.btnAddCart);
        btnBuyNow = findViewById(R.id.btnBuyNow);
        layoutQty = findViewById(R.id.layoutQty);
        btnPlus = findViewById(R.id.btnPlus);
        btnMinus = findViewById(R.id.btnMinus);
        tvQty = findViewById(R.id.tvQty);


        // Receive productId
        productId = getIntent().getStringExtra("product_id");
        if (productId == null || productId.trim().isEmpty()) {
            Toast.makeText(this, "Product not found", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        bindViews();
        setupToolbar();
        setupToggleDescription();
        setupRelatedRecycler();
        setupCartActions();
        setupBuyNow();

        loadProductDetails();
    }

    private void bindViews() {
        toolbarDetail = findViewById(R.id.toolbarDetail);

        vpImages = findViewById(R.id.vpImages);
        tlImageIndicator = findViewById(R.id.tlImageIndicator);
        progressGallery = findViewById(R.id.progressGallery);

        tvName = findViewById(R.id.tvName);
        tvPrice = findViewById(R.id.tvPrice);
        tvMrp = findViewById(R.id.tvMrp);
        tvDiscount = findViewById(R.id.tvDiscount);
        tvDesc = findViewById(R.id.tvDesc);
        tvToggleDesc = findViewById(R.id.tvToggleDesc);
        tvStockHint = findViewById(R.id.tvStockHint);

        rvRelated = findViewById(R.id.rvRelated);

        btnAddCart = findViewById(R.id.btnAddCart);
        btnBuyNow = findViewById(R.id.btnBuyNow);
    }

    private void setupToolbar() {
        if (toolbarDetail != null) {
            toolbarDetail.setNavigationOnClickListener(v -> onBackPressed());
        }
    }
    private void setupCartActions() {

        // 1️⃣ LOAD EXISTING QUANTITY
        db.collection("users")
                .document(uid)
                .collection("cart")
                .document(productId)
                .get()
                .addOnSuccessListener(doc -> {

                    if (doc.exists()) {
                        int qty = doc.getLong("qty").intValue();

                        btnAddCart.setVisibility(View.GONE);
                        layoutQty.setVisibility(View.VISIBLE);
                        tvQty.setText(String.valueOf(qty));

                    } else {
                        btnAddCart.setVisibility(View.VISIBLE);
                        layoutQty.setVisibility(View.GONE);
                    }
                });

        // 2️⃣ ADD TO CART
        btnAddCart.setOnClickListener(v -> {

            btnAddCart.setVisibility(View.GONE);
            layoutQty.setVisibility(View.VISIBLE);
            tvQty.setText("1");

            Map<String, Object> map = new HashMap<>();
            map.put("qty", 1);
            map.put("name", product.getName());
            map.put("price", product.getPrice());
            map.put("image", product.getImage());

            db.collection("users")
                    .document(uid)
                    .collection("cart")
                    .document(productId)
                    .set(map);
        });

        // 3️⃣ PLUS BUTTON
        btnPlus.setOnClickListener(v -> {
            int qty = Integer.parseInt(tvQty.getText().toString());
            qty++;

            tvQty.setText(String.valueOf(qty));

            Map<String, Object> map = new HashMap<>();
            map.put("qty", qty);
            map.put("name", product.getName());
            map.put("price", product.getPrice());
            map.put("image", product.getImage());

            db.collection("users")
                    .document(uid)
                    .collection("cart")
                    .document(productId)
                    .set(map);
        });

        // 4️⃣ MINUS BUTTON
        btnMinus.setOnClickListener(v -> {

            int qty = Integer.parseInt(tvQty.getText().toString());

            if (qty > 1) {
                qty--;
                tvQty.setText(String.valueOf(qty));

                Map<String, Object> map = new HashMap<>();
                map.put("qty", qty);
                map.put("name", product.getName());
                map.put("price", product.getPrice());
                map.put("image", product.getImage());

                db.collection("users")
                        .document(uid)
                        .collection("cart")
                        .document(productId)
                        .set(map);

            } else {
                // REMOVE ITEM
                db.collection("users")
                        .document(uid)
                        .collection("cart")
                        .document(productId)
                        .delete();

                layoutQty.setVisibility(View.GONE);
                btnAddCart.setVisibility(View.VISIBLE);
            }
        });
    }



    // ========================== LOAD PRODUCT DETAILS ============================= //

    private void loadProductDetails() {
        if (progressGallery != null) progressGallery.setVisibility(View.VISIBLE);

        db.collection("products").document(productId)
                .get()
                .addOnSuccessListener(doc -> {
                    if (doc == null || !doc.exists()) {
                        Toast.makeText(this, "Product not found", Toast.LENGTH_SHORT).show();
                        finish();
                        return;
                    }
                    populateProduct(doc);
                })
                .addOnFailureListener(e -> {
                    if (progressGallery != null) progressGallery.setVisibility(View.GONE);
                    Toast.makeText(this, "Failed to load product: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    Log.w(TAG, "loadProductDetails error", e);
                });
    }

    private void populateProduct(@NonNull DocumentSnapshot doc) {

        String name = safeString(doc, "name", "productName");
        String desc = safeString(doc, "description", "shortDescription");
        Double price = safeDouble(null, doc, "buyerPrice", "price", "sellingPrice");
        Double mrp = safeDouble(null, doc, "mrpPrice", "mrp");
        productCategoryName = safeString(doc, "categoryName", "category");

        // Set basic UI
        if (tvName != null) tvName.setText(name);
        if (tvDesc != null) tvDesc.setText(desc);

        if (tvPrice != null && price != null) {
            tvPrice.setText("₹" + df.format(price));
        }

        if (mrp != null && mrp > 0) {
            tvMrp.setText("₹" + df.format(mrp));
            tvMrp.setPaintFlags(tvMrp.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
            tvMrp.setVisibility(View.VISIBLE);
        } else {
            tvMrp.setVisibility(View.GONE);
        }

        if (price != null && mrp != null && mrp > 0) {
            int discount = (int) Math.round(((mrp - price) / mrp) * 100.0);
            tvDiscount.setText("(" + discount + "% off)");
            tvDiscount.setVisibility(View.VISIBLE);
        } else {
            tvDiscount.setVisibility(View.GONE);
        }

        // Load image URLs FIRST
        loadImages(doc);

        // Prepare image for product model (first image or empty)
        String img = "";
        if (imageUrls != null && !imageUrls.isEmpty()) {
            img = imageUrls.get(0);
        }

        // Create product object for cart system
        product = new Product(
                productId,
                name != null ? name : "",
                img,
                price != null ? price : 0.0,
                mrp != null ? mrp : (price != null ? price : 0.0),
                productCategoryName != null ? productCategoryName : ""
        );

        // Load related products
        loadRelatedProducts();
    }

    // ========================== IMAGE GALLERY ============================= //

    private void loadImages(@NonNull DocumentSnapshot doc) {
        imageUrls.clear();

        // imageUrls array
        if (doc.contains("imageUrls")) {
            Object arrObj = doc.get("imageUrls");
            if (arrObj instanceof List) {
                for (Object o : (List<?>) arrObj) {
                    if (o != null) imageUrls.add(String.valueOf(o));
                }
            }
        }

        // fallback to single image fields
        if (imageUrls.isEmpty()) {
            String single = safeString(doc, "imageUrl", "image");
            if (single != null && !single.trim().isEmpty()) imageUrls.add(single);
        }

        // final fallback: blank placeholder
        if (imageUrls.isEmpty()) imageUrls.add("");

        if (progressGallery != null) progressGallery.setVisibility(View.GONE);

        ProductImagePagerAdapter pagerAdapter = new ProductImagePagerAdapter(this, imageUrls);
        if (vpImages != null) vpImages.setAdapter(pagerAdapter);

        // detach previous mediator safely
        if (tabMediator != null) {
            try {
                tabMediator.detach();
            } catch (Exception ignored) {
            }
            tabMediator = null;
        }

        if (tlImageIndicator != null && vpImages != null) {
            tabMediator = new TabLayoutMediator(tlImageIndicator, vpImages, (tab, position) -> {
                // dots only, no title
            });
            tabMediator.attach();
        }
    }

    // ========================== DESCRIPTION TOGGLE ============================= //

    private void setupToggleDescription() {
        if (tvToggleDesc == null || tvDesc == null) return;
        tvToggleDesc.setOnClickListener(v -> {
            if (tvDesc.getMaxLines() == 5) {
                tvDesc.setMaxLines(Integer.MAX_VALUE);
                tvToggleDesc.setText("Read less");
            } else {
                tvDesc.setMaxLines(5);
                tvToggleDesc.setText("Read more");
            }
        });
    }

    // ========================== RELATED PRODUCTS ============================= //

    private void setupRelatedRecycler() {
        if (rvRelated == null) return;

        rvRelated.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));

        // reuse your existing ProductAdapter (it inflates the appropriate item layout)
        relatedAdapter = new TopArrivalAdapter(this, relatedList, product -> {
            if (product == null || product.getId() == null) return;
            Intent intent = new Intent(ProductDetailActivity.this, ProductDetailActivity.class);
            intent.putExtra("product_id", product.getId());
            startActivity(intent);
        });

        rvRelated.setAdapter(relatedAdapter);
    }

    /**
     * Try several likely category keys; stop on first non-empty result.
     */
    private void loadRelatedProducts() {
        if (productCategoryName == null || productCategoryName.trim().isEmpty()) {
            TextView header = findViewById(R.id.tvRelatedHeader);
            if (header != null) header.setVisibility(View.GONE);
            Log.d(TAG, "No productCategoryName available, skipping related load");
            return;
        }

        final String[] keys = new String[]{"categoryName", "category", "categoryId", "category_id"};
        attemptRelatedQueryByKey(keys, 0);
    }

    private void attemptRelatedQueryByKey(final String[] keys, final int index) {
        if (index >= keys.length) {
            Log.d(TAG, "Related: tried all keys, no results");
            TextView header = findViewById(R.id.tvRelatedHeader);
            if (header != null) header.setVisibility(View.GONE);
            relatedList.clear();
            if (relatedAdapter != null) relatedAdapter.notifyDataSetChanged();
            return;
        }

        final String key = keys[index];
        Log.d(TAG, "Related: querying by key='" + key + "' value='" + productCategoryName + "'");

        Query q = db.collection("products")
                .whereEqualTo(key, productCategoryName)
                .limit(10);

        q.get()
                .addOnSuccessListener(snap -> {
                    if (snap != null && !snap.isEmpty()) {
                        Log.d(TAG, "Related: found " + snap.size() + " docs using key='" + key + "'");
                        handleRelatedLoaded(snap);
                    } else {
                        Log.d(TAG, "Related: 0 results for key='" + key + "', trying next");
                        attemptRelatedQueryByKey(keys, index + 1);
                    }
                })
                .addOnFailureListener(e -> {
                    Log.w(TAG, "Related: query failed for key='" + key + "'", e);
                    attemptRelatedQueryByKey(keys, index + 1);
                });
    }

    /**
     * Single definitive handler for related products query results.
     */
    private void handleRelatedLoaded(@Nullable QuerySnapshot snap) {
        if (snap == null) {
            Log.d(TAG, "handleRelatedLoaded: snapshot null");
            return;
        }

        List<Product> fresh = new ArrayList<>();

        for (DocumentSnapshot d : snap.getDocuments()) {
            try {
                if (d == null) continue;
                if (d.getId().equals(productId)) continue; // exclude current product

                String id = d.getId();
                String name = safeString(d, "name", "productName");
                String image = safeString(d, "image", "imageUrl");
                Double p = safeDouble(null, d, "buyerPrice", "price", "sellingPrice");
                Double m = safeDouble(null, d, "mrpPrice", "mrp");
                String cat = safeString(d, "categoryName", "category", "categoryId", "category_id");

                if ((name == null || name.trim().isEmpty()) && (image == null || image.trim().isEmpty())) {
                    Log.w(TAG, "Skipping related doc (no name & no image): " + id);
                    continue;
                }

                Product prod = new Product(
                        id,
                        name != null ? name : "",
                        image != null ? image : "",
                        p != null ? p : 0.0,
                        m != null ? m : (p != null ? p : 0.0),
                        cat != null ? cat : ""
                );
                fresh.add(prod);
            } catch (Exception ex) {
                Log.w(TAG, "Error parsing related product doc: " + (d != null ? d.getId() : "null"), ex);
            }
        }

        relatedList.clear();
        relatedList.addAll(fresh);
        if (relatedAdapter != null) relatedAdapter.notifyDataSetChanged();

        TextView header = findViewById(R.id.tvRelatedHeader);
        if (header != null) header.setVisibility(relatedList.isEmpty() ? View.GONE : View.VISIBLE);

        Log.d(TAG, "Related: loaded " + relatedList.size() + " items");
    }

    // ----------------- safe helpers -----------------

    private String safeString(@NonNull DocumentSnapshot d, String... keys) {
        if (d == null || keys == null) return "";
        for (String k : keys) {
            if (k == null) continue;
            try {
                if (d.contains(k)) {
                    Object v = d.get(k);
                    if (v != null) {
                        String s = v.toString();
                        if (!s.trim().isEmpty()) return s;
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return "";
    }

    private Double safeDouble(@Nullable Double fallback, @NonNull DocumentSnapshot d, String... keys) {
        if (d == null || keys == null) return fallback;
        for (String k : keys) {
            if (k == null) continue;
            try {
                if (!d.contains(k)) continue;
                Object o = d.get(k);
                Double v = numberToDouble(o);
                if (v != null) return v;
            } catch (Exception ignored) {
            }
        }
        return fallback;
    }

    private Double numberToDouble(Object o) {
        if (o == null) return null;
        try {
            if (o instanceof Double) return (Double) o;
            if (o instanceof Float) return Double.valueOf(((Float) o).doubleValue());
            if (o instanceof Long) return Double.valueOf(((Long) o).doubleValue());
            if (o instanceof Integer) return Double.valueOf(((Integer) o).doubleValue());
            return Double.parseDouble(o.toString());
        } catch (Exception ex) {
            return null;
        }
    }

    private void setupBuyNow() {

        btnBuyNow.setOnClickListener(v -> {

            if (uid == null) {
                Toast.makeText(this, "Please login to continue", Toast.LENGTH_SHORT).show();
                return;
            }

            int qty = 1;
            try {
                qty = Integer.parseInt(tvQty.getText().toString());
            } catch (Exception ignored) {
            }

            // DIRECT SINGLE PRODUCT CHECKOUT
            Intent i = new Intent(ProductDetailActivity.this, PaymentActivity.class);
            i.putExtra("mode", "single");
            i.putExtra("productId", productId);
            i.putExtra("qty", qty);
            i.putExtra("price", product.getPrice());
            i.putExtra("name", product.getName());
            i.putExtra("image", product.getImage());
            startActivity(i);
        });
    }


    // ---------------- lifecycle cleanup ----------------

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (tabMediator != null) {
            try {
                tabMediator.detach();
            } catch (Exception ignored) {
            }
            tabMediator = null;
        }
    }
}
