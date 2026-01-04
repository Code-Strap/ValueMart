package com.valuemart.app.Users;

import android.app.ProgressDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityOptionsCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.LinearSnapHelper;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;
import com.valuemart.app.R;
import com.valuemart.app.Utils.Products.BannerAdapter;
import com.valuemart.app.Utils.Products.BannerModel;
import com.valuemart.app.Utils.Products.Category;
import com.valuemart.app.Utils.Products.CategoryAdapter;
import com.valuemart.app.Utils.Products.Product;
import com.valuemart.app.Utils.Products.ProductAdapter;
import com.valuemart.app.Utils.Products.TopArrivalAdapter;

import java.util.ArrayList;
import java.util.List;

public class HomeActivity extends AppCompatActivity {

    private RecyclerView rvCategories, rvProducts, rvBanners;
    private EditText etSearch;
    private View searchCardView; // optional shared element

    ImageButton btnProfile,btnCart;
    private FirebaseFirestore db;
    private CategoryAdapter categoryAdapter;
    private ProductAdapter productAdapter;
    private BannerAdapter bannerAdapter;
    private List<Category> categories = new ArrayList<>();
    private List<Product> products = new ArrayList<>();
    private List<BannerModel> banners = new ArrayList<>();
    private ProgressDialog pd;

    // Minimal auto-scroll fields
    private Handler bannerHandler = new Handler(Looper.getMainLooper());
    private Runnable bannerRunnable;
    private int bannerPos = 0;
    private static final long BANNER_INTERVAL_MS = 3000L; // 3 seconds
    private RecyclerView rvTopArrivals;
    private TopArrivalAdapter topArrivalAdapter;
    private List<Product> topArrivals = new ArrayList<>();
    TextView tvCartBadge;



    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_home); // ensure this matches your layout
        // optional: draw under status bar if you want the top bar effect
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);

        db = FirebaseFirestore.getInstance();
        pd = new ProgressDialog(this);
        pd.setMessage("Loading...");
        pd.setCancelable(false);

        rvCategories = findViewById(R.id.rvCategories);
        rvProducts = findViewById(R.id.rvProducts);
        rvBanners = findViewById(R.id.rvBanners);
        rvTopArrivals = findViewById(R.id.rvTopArrivals);
        etSearch = findViewById(R.id.etSearch);
        searchCardView = findViewById(R.id.searchCard); // may be null if id not present

        btnProfile = findViewById(R.id.btnProfile);
        btnCart = findViewById(R.id.btnCart);
        tvCartBadge = findViewById(R.id.tvCartBadge);


        setupClicks();
        setupAdapters();
        loadCategories();
        loadAllProducts();
        loadBanners();
        loadTopArrivals();
        startCartBadgeListener();
    }

    private void setupClicks() {
        if (btnProfile != null) {
            btnProfile.setOnClickListener(v -> gotoProfile());
        }

        if (btnCart != null) {
            btnCart.setOnClickListener(v -> gotoCart());
        }

        // When user clicks search EditText open full-screen SearchActivity with shared element (if available)
        if (etSearch != null) {
            etSearch.setFocusable(false); // avoid showing keyboard on the small card
            etSearch.setOnClickListener(v -> {
                Intent intent = new Intent(HomeActivity.this, SearchActivity.class);

                // pick shared element: prefer searchCardView (MaterialCardView) if present
                View shared = (searchCardView != null) ? searchCardView : etSearch;
                String transitionName = "shared_search_card"; // ensure both layouts use this transitionName

                ActivityOptionsCompat options = ActivityOptionsCompat.makeSceneTransitionAnimation(
                        HomeActivity.this,
                        shared,
                        transitionName
                );
                startActivity(intent, options.toBundle());
            });
        }
    }

    private void setupAdapters() {
        topArrivalAdapter = new TopArrivalAdapter(this, topArrivals, product -> {

            if (product == null) return;

            Intent i = new Intent(HomeActivity.this, ProductDetailActivity.class);
            i.putExtra("product_id", product.getId());
            i.putExtra("productCategoryName", product.getCategoryName()); // if needed
            startActivity(i);
        });
        rvTopArrivals.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        rvTopArrivals.setAdapter(topArrivalAdapter);
        rvTopArrivals.setNestedScrollingEnabled(false);

// optional nicer snapping
        new LinearSnapHelper().attachToRecyclerView(rvTopArrivals);

        // CATEGORY ADAPTER (horizontal)
        categoryAdapter = new CategoryAdapter(this, categories, category -> {
            // Debug log
            android.util.Log.d("Home->Category", "Opening category_id=" + category.getId() + " category_title=" + category.getName());

            Intent i = new Intent(HomeActivity.this, CategoryProductsActivity.class);
            i.putExtra("category_title", category.getName());
            startActivity(i);
        });
        rvCategories.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        rvCategories.setAdapter(categoryAdapter);

        // PRODUCT ADAPTER (grid)
        productAdapter = new ProductAdapter(this, products, product -> {
            if (product == null) return;

            Intent i = new Intent(HomeActivity.this, ProductDetailActivity.class);
            i.putExtra("product_id", product.getId());
            i.putExtra("productCategoryName", product.getCategoryName()); // category id (or name if your Product uses name)
            startActivity(i);
        });
        rvProducts.setLayoutManager(new GridLayoutManager(this, 2));
        rvProducts.setNestedScrollingEnabled(false);
        rvProducts.setAdapter(productAdapter);

        // BANNER ADAPTER (horizontal)
        bannerAdapter = new BannerAdapter(this, banners, banner -> {
            if (banner == null) return;

            String category = banner.getCategory();

            // ❌ If no category → show message & DO NOTHING
            if (category == null || category.trim().isEmpty() || category.equalsIgnoreCase("None")) {
                Toast.makeText(HomeActivity.this,
                        " " + banner.getTitle(),
                        Toast.LENGTH_SHORT
                ).show();
                return; // STOP HERE — do not open anything
            }

            // ✔ Valid category → open CategoryProductsActivity
            Intent intent = new Intent(HomeActivity.this, CategoryProductsActivity.class);
            intent.putExtra("category_title", category);
            startActivity(intent);
        });
        rvBanners.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        rvBanners.setAdapter(bannerAdapter);

        // Optional: center snapping for nicer effect
        new LinearSnapHelper().attachToRecyclerView(rvBanners);

        // Minimal inline auto-scroll runnable and start
        bannerRunnable = () -> {
            if (bannerAdapter != null && bannerAdapter.getItemCount() > 0 && rvBanners != null) {
                bannerPos++;
                if (bannerPos >= bannerAdapter.getItemCount()) bannerPos = 0;
                rvBanners.smoothScrollToPosition(bannerPos);
            }
            bannerHandler.postDelayed(bannerRunnable, BANNER_INTERVAL_MS);
        };
        // start auto-scroll (will also be restarted in onResume)
        bannerHandler.postDelayed(bannerRunnable, BANNER_INTERVAL_MS);
    }

    private void loadCategories() {
        pd.show();
        db.collection("categories")
                .get()
                .addOnSuccessListener((QuerySnapshot snap) -> {
                    categories.clear();
                    for (DocumentSnapshot doc : snap.getDocuments()) {
                        String id = doc.getId();
                        String name = doc.contains("name") && doc.getString("name") != null ? doc.getString("name") : "";
                        String image = "";
                        if (doc.contains("imageUrl") && doc.get("imageUrl") != null) {
                            image = doc.getString("imageUrl");
                        } else if (doc.contains("image") && doc.get("image") != null) {
                            image = doc.getString("image");
                        }
                        categories.add(new Category(id, name, image));
                    }
                    categoryAdapter.notifyDataSetChanged();
                    if (pd.isShowing()) pd.dismiss();
                })
                .addOnFailureListener(e -> {
                    if (pd.isShowing()) pd.dismiss();
                    Toast.makeText(HomeActivity.this, "Failed to load categories: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    private void loadAllProducts() {
        pd.show();
        db.collection("products")
                .get()
                .addOnSuccessListener((QuerySnapshot snap) -> {
                    products.clear();
                    for (DocumentSnapshot doc : snap.getDocuments()) {
                        String id = doc.getId();
                        String name = doc.contains("name") && doc.getString("name") != null ? doc.getString("name") : "";

                        // image possibilities
                        String image = "";
                        if (doc.contains("imageUrl") && doc.get("imageUrl") != null) {
                            Object v = doc.get("imageUrl");
                            if (v instanceof String) image = (String) v;
                        }

                        if ((image == null || image.isEmpty()) && doc.contains("imageUrls") && doc.get("imageUrls") != null) {
                            Object arr = doc.get("imageUrls");
                            if (arr instanceof List) {
                                List<?> list = (List<?>) arr;
                                if (!list.isEmpty() && list.get(0) != null) image = list.get(0).toString();
                            }
                        }

                        if ((image == null || image.isEmpty()) && doc.contains("image") && doc.get("image") != null) {
                            image = doc.getString("image");
                        }

                        double price = 0.0;
                        double mrp = 0.0;
                        try {
                            if (doc.contains("buyerPrice") && doc.get("buyerPrice") != null) {
                                Object p = doc.get("buyerPrice");
                                if (p instanceof Number) price = ((Number) p).doubleValue();
                                else price = Double.parseDouble(p.toString());
                            }
                            if (doc.contains("mrpPrice") && doc.get("mrpPrice") != null) {
                                Object m = doc.get("mrpPrice");
                                if (m instanceof Number) mrp = ((Number) m).doubleValue();
                                else mrp = Double.parseDouble(m.toString());
                            } else {
                                mrp = price;
                            }
                        } catch (Exception ex) {
                            mrp = price;
                        }

                        String categoryId = doc.contains("categoryId") && doc.getString("categoryId") != null ? doc.getString("categoryId") : "";

                        android.util.Log.d("HOME_LOAD_PRODUCT", "productId=" + id + " image=" + image);

                        products.add(new Product(id, name, image, price, mrp, categoryId));
                    }
                    productAdapter.notifyDataSetChanged();
                    if (pd.isShowing()) pd.dismiss();
                })
                .addOnFailureListener(e -> {
                    if (pd.isShowing()) pd.dismiss();
                    Toast.makeText(HomeActivity.this, "Failed to load products: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    private void loadBanners() {
        pd.show();
        db.collection("banners")
                .get()
                .addOnSuccessListener((QuerySnapshot snap) -> {
                    banners.clear();
                    for (DocumentSnapshot doc : snap.getDocuments()) {
                        String id = doc.getId();
                        String image = "";
                        if (doc.contains("imageUrl") && doc.get("imageUrl") != null) {
                            image = doc.getString("imageUrl");
                        } else if (doc.contains("image") && doc.get("image") != null) {
                            image = doc.getString("image");
                        }

                        String title = doc.contains("title") && doc.getString("title") != null ? doc.getString("title") : "";

                        // NEW: read category (may be null)
                        String category = doc.contains("category") && doc.getString("category") != null ? doc.getString("category") : null;

                        // Use BannerModel constructor that accepts category
                        banners.add(new BannerModel(id, image, title, category));
                    }
                    bannerAdapter.notifyDataSetChanged();

                    // reset auto-scroll position so it starts from first banner
                    bannerPos = 0;
                    if (rvBanners != null) rvBanners.scrollToPosition(0);

                    if (pd.isShowing()) pd.dismiss();
                })
                .addOnFailureListener(e -> {
                    if (pd.isShowing()) pd.dismiss();
                    Toast.makeText(HomeActivity.this, "Failed to load banners: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    @Override
    protected void onResume() {
        super.onResume();
        // restart auto-scroll
        if (bannerRunnable != null) {
            bannerHandler.removeCallbacks(bannerRunnable);
            bannerHandler.postDelayed(bannerRunnable, BANNER_INTERVAL_MS);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        // stop to avoid leaks
        if (bannerRunnable != null) bannerHandler.removeCallbacks(bannerRunnable);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // ensure handler callbacks removed
        if (bannerRunnable != null) bannerHandler.removeCallbacksAndMessages(null);
    }

    private void loadTopArrivals() {
        // show small progress (optional) — reuse pd or remove lines
        if (pd != null && !pd.isShowing()) pd.show();

        // Query products ordered by createdAt descending, limit 6
        db.collection("products")
                .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                .limit(6)
                .get()
                .addOnSuccessListener((QuerySnapshot snap) -> {
                    topArrivals.clear();

                    for (DocumentSnapshot doc : snap.getDocuments()) {
                        // --- parse product fields (reuse your parsing logic) ---
                        String id = doc.getId();
                        String name = doc.contains("name") && doc.getString("name") != null ? doc.getString("name") : "";

                        // image fallback logic (imageUrl, imageUrls array, image)
                        String image = "";
                        if (doc.contains("imageUrl") && doc.get("imageUrl") != null) {
                            Object v = doc.get("imageUrl");
                            if (v instanceof String) image = (String) v;
                        }
                        if ((image == null || image.isEmpty()) && doc.contains("imageUrls") && doc.get("imageUrls") != null) {
                            Object arr = doc.get("imageUrls");
                            if (arr instanceof List) {
                                List<?> list = (List<?>) arr;
                                if (!list.isEmpty() && list.get(0) != null) image = list.get(0).toString();
                            }
                        }
                        if ((image == null || image.isEmpty()) && doc.contains("image") && doc.get("image") != null) {
                            image = doc.getString("image");
                        }

                        // price parsing (defensive)
                        double price = 0.0;
                        double mrp = 0.0;
                        try {
                            if (doc.contains("buyerPrice") && doc.get("buyerPrice") != null) {
                                Object p = doc.get("buyerPrice");
                                if (p instanceof Number) price = ((Number) p).doubleValue();
                                else price = Double.parseDouble(p.toString());
                            }
                            if (doc.contains("mrpPrice") && doc.get("mrpPrice") != null) {
                                Object m = doc.get("mrpPrice");
                                if (m instanceof Number) mrp = ((Number) m).doubleValue();
                                else mrp = Double.parseDouble(m.toString());
                            } else {
                                mrp = price;
                            }
                        } catch (Exception ex) {
                            mrp = price;
                        }

                        String categoryId = doc.contains("categoryId") && doc.getString("categoryId") != null ? doc.getString("categoryId") : "";

                        // create Product (adjust constructor to match your Product class)
                        Product p = new Product(id, name, image, price, mrp, categoryId);

                        topArrivals.add(p);
                    }

                    topArrivalAdapter.notifyDataSetChanged();

                    // optional: scroll to start
                    if (rvTopArrivals != null && topArrivals.size() > 0) rvTopArrivals.scrollToPosition(0);

                    if (pd != null && pd.isShowing()) pd.dismiss();
                })
                .addOnFailureListener(e -> {
                    if (pd != null && pd.isShowing()) pd.dismiss();
                    Toast.makeText(HomeActivity.this, "Failed loading top arrivals: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    private void gotoProfile() {
        // hide keyboard if visible
        hideKeyboard();
        Intent i = new Intent(HomeActivity.this, ProfileActivity.class);
        startActivity(i);
    }

    private void gotoCart() {
        hideKeyboard();
        Intent i = new Intent(HomeActivity.this, CartActivity.class);
        startActivity(i);
    }

    private void hideKeyboard() {
        View v = this.getCurrentFocus();
        if (v != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
        }
    }

    private void startCartBadgeListener() {

        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) return;

        FirebaseFirestore.getInstance()
                .collection("users")
                .document(uid)
                .collection("cart")
                .addSnapshotListener((value, error) -> {

                    if (error != null || value == null) {
                        tvCartBadge.setVisibility(View.GONE);
                        return;
                    }

                    int totalQty = 0;

                    for (var doc : value.getDocuments()) {
                        Long qty = doc.getLong("qty");
                        if (qty != null) totalQty += qty;
                    }

                    if (totalQty > 0) {
                        tvCartBadge.setVisibility(View.VISIBLE);
                        tvCartBadge.setText(String.valueOf(totalQty));
                    } else {
                        tvCartBadge.setVisibility(View.GONE);
                    }
                });
    }


}
