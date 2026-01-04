package com.valuemart.app.Users;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;
import com.valuemart.app.R;
import com.valuemart.app.Utils.Products.Product;
import com.valuemart.app.Utils.Products.ProductAdapter;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class CategoryProductsActivity extends AppCompatActivity {

    private static final String TAG = "CategoryProductsActivity";

    private MaterialToolbar toolbar;
    private TextView tvCategoryTitle;
    private View layoutSearch;
    private EditText etSearch;
    private ImageView ivSearchToggle, ivClearSearch;

    private RecyclerView rvCategoryProducts;
    private FloatingActionButton fabSort;

    // ----- Bottom Sheet -----
    private View bottomSheetRoot;
    private BottomSheetBehavior<View> bottomSheetBehavior;
    private SeekBar seekPrice;
    private TextView tvPriceMin, tvPriceMax;
    private ChipGroup chipGroupBrands;
    private CheckBox checkboxInStock;
    private Button btnClearFilters, btnApplyFilters;
    private android.widget.RadioGroup rgSort;

    private ProductAdapter adapter;
    private final List<Product> displayedProducts = new ArrayList<>();
    private final List<Product> allProducts = new ArrayList<>();

    private FirebaseFirestore firestore;
    private ListenerRegistration productsListener;

    // Category values from HomeActivity
    private String categoryTitle = "";
    // search debounce & animation helpers
    private final android.os.Handler searchHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable searchRunnable;
    private static final long SEARCH_DEBOUNCE_MS = 250L; // adjust if you want faster/slower


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_category_products);

        bindViews();
        setupToolbar();
        readIntentValues();
        setupRecycler();
        setupSearchBar();
        setupBottomSheet();
        setupBackHandler();

        firestore = FirebaseFirestore.getInstance();
        startCategoryStrictListener();
    }

    // -------------------------------------------------------------------------
    private void bindViews() {
        toolbar = findViewById(R.id.toolbarCategory);
        tvCategoryTitle = findViewById(R.id.tvCategoryTitle);
        layoutSearch = findViewById(R.id.layoutSearch);
        etSearch = findViewById(R.id.etSearch);
        ivSearchToggle = findViewById(R.id.ivSearchToggle);
        ivClearSearch = findViewById(R.id.ivClearSearch);

        rvCategoryProducts = findViewById(R.id.rvCategoryProducts);
        fabSort = findViewById(R.id.fabSort);

        bottomSheetRoot = findViewById(R.id.bottomFilterSort);
        seekPrice = bottomSheetRoot.findViewById(R.id.seek_price);
        tvPriceMin = bottomSheetRoot.findViewById(R.id.tv_price_min);
        tvPriceMax = bottomSheetRoot.findViewById(R.id.tv_price_max);
        chipGroupBrands = bottomSheetRoot.findViewById(R.id.chipgroup_brands);
        checkboxInStock = bottomSheetRoot.findViewById(R.id.checkbox_in_stock);
        btnClearFilters = bottomSheetRoot.findViewById(R.id.btn_clear_filters);
        btnApplyFilters = bottomSheetRoot.findViewById(R.id.btn_apply_filters);
        rgSort = bottomSheetRoot.findViewById(R.id.rg_sort);
    }

    // -------------------------------------------------------------------------
    private void setupToolbar() {
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayShowTitleEnabled(false);
        toolbar.setNavigationOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
    }

    // -------------------------------------------------------------------------
    private void readIntentValues() {
        if (getIntent() != null) {
            String catTitle = getIntent().getStringExtra("category_title");
            if (catTitle != null) categoryTitle = catTitle;
        }
        tvCategoryTitle.setText(categoryTitle);
    }

    // -------------------------------------------------------------------------
    private void setupRecycler() {
        rvCategoryProducts.setLayoutManager(new GridLayoutManager(this, 2));
        adapter = new ProductAdapter(this, displayedProducts, product -> {
            Intent i = new Intent(this, ProductDetailActivity.class);
            i.putExtra("product_id", product.getId());
            i.putExtra("product_category", product.getCategoryId());
            startActivity(i);
        });
        rvCategoryProducts.setAdapter(adapter);
    }

    // -------------------------------------------------------------------------
    private void setupSearchBar() {
        // open search on toolbar toggle
        ivSearchToggle.setOnClickListener(v -> toggleSearch(true));

        // clear icon
        ivClearSearch.setOnClickListener(v -> {
            etSearch.setText("");
            ivClearSearch.setVisibility(View.GONE);
            restoreDisplayedFromAll();
            // announce for accessibility
            etSearch.announceForAccessibility("Search cleared");
        });

        // handle text changes with debounce to reduce filter frequency
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void afterTextChanged(Editable s) {}

            @Override
            public void onTextChanged(final CharSequence s, int start, int before, int count) {
                // immediate UI feedback for clear icon
                ivClearSearch.setVisibility((s == null || s.length() == 0) ? View.GONE : View.VISIBLE);

                // cancel previous scheduled filter
                if (searchRunnable != null) searchHandler.removeCallbacks(searchRunnable);

                // schedule debounce filter
                searchRunnable = () -> {
                    filterSearch(s == null ? "" : s.toString());
                };
                searchHandler.postDelayed(searchRunnable, SEARCH_DEBOUNCE_MS);
            }
        });

        // handle keyboard search/enter action
        etSearch.setOnEditorActionListener((v, actionId, event) -> {
            boolean isSearchAction = actionId == EditorInfo.IME_ACTION_SEARCH;
            boolean isEnterKey = event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER && event.getAction() == KeyEvent.ACTION_DOWN;
            if (isSearchAction || isEnterKey) {
                // cancel debounce and run immediately
                if (searchRunnable != null) {
                    searchHandler.removeCallbacks(searchRunnable);
                    searchRunnable.run();
                } else {
                    filterSearch(etSearch.getText() == null ? "" : etSearch.getText().toString());
                }
                hideKeyboard();
                etSearch.clearFocus();
                return true;
            }
            return false;
        });

        // optional: when user taps title, open search (keeps previous behavior)
        tvCategoryTitle.setOnClickListener(v -> toggleSearch(true));
    }

    private void toggleSearch(boolean open) {
        if (layoutSearch == null || tvCategoryTitle == null || ivSearchToggle == null) return;

        if (open) {
            // animate toolbar title out and search card in
            tvCategoryTitle.animate().alpha(0f).setDuration(180).withEndAction(() -> tvCategoryTitle.setVisibility(View.GONE));

            layoutSearch.setAlpha(0f);
            layoutSearch.setVisibility(View.VISIBLE);
            layoutSearch.animate().alpha(1f).setDuration(220).start();

            // focus + keyboard (post to ensure view is ready)
            etSearch.post(() -> {
                etSearch.requestFocus();
                showKeyboard();
                // place cursor at end
                if (etSearch.getText() != null) etSearch.setSelection(etSearch.getText().length());
            });

            // hide FAB when search open (if present)
            if (fabSort != null) fabSort.hide();

            // accessibility announce
            layoutSearch.announceForAccessibility("Search opened");
        } else {
            // animate search card out and title back in
            layoutSearch.animate().alpha(0f).setDuration(180).withEndAction(() -> layoutSearch.setVisibility(View.GONE));

            tvCategoryTitle.setVisibility(View.VISIBLE);
            tvCategoryTitle.setAlpha(0f);
            tvCategoryTitle.animate().alpha(1f).setDuration(220).start();

            // clear text and reset list
            etSearch.setText("");
            ivClearSearch.setVisibility(View.GONE);
            restoreDisplayedFromAll();

            // hide keyboard & clear focus
            hideKeyboard();
            etSearch.clearFocus();

            // show FAB again
            if (fabSort != null) fabSort.show();

            // accessibility
            tvCategoryTitle.announceForAccessibility("Search closed");
        }
    }

    // -------------------------------------------------------------------------
    private void setupBottomSheet() {

        bottomSheetBehavior = BottomSheetBehavior.from(bottomSheetRoot);
        bottomSheetBehavior.setHideable(true);
        bottomSheetBehavior.setState(BottomSheetBehavior.STATE_HIDDEN);
        bottomSheetBehavior.setPeekHeight(0);

        fabSort.setOnClickListener(v -> {
            if (bottomSheetBehavior.getState() == BottomSheetBehavior.STATE_HIDDEN) {
                bottomSheetBehavior.setPeekHeight(600);
                bottomSheetBehavior.setState(BottomSheetBehavior.STATE_COLLAPSED);
            } else {
                bottomSheetBehavior.setState(BottomSheetBehavior.STATE_HIDDEN);
            }
        });

        // FAB hide / show behavior
        bottomSheetBehavior.addBottomSheetCallback(new BottomSheetBehavior.BottomSheetCallback() {
            @Override public void onStateChanged(@NonNull View bottomSheet, int newState) {
                if (newState == BottomSheetBehavior.STATE_HIDDEN)
                    fabSort.show();
                else
                    fabSort.hide();
            }

            @Override public void onSlide(@NonNull View bottomSheet, float slideOffset) {
                fabSort.setAlpha(1f - Math.max(0f, slideOffset));
            }
        });

        // Seekbar
        seekPrice.setMax(100000);
        seekPrice.setProgress(100000);
        tvPriceMin.setText("₹0");
        tvPriceMax.setText("₹100000");

        seekPrice.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                tvPriceMax.setText("₹" + progress);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        btnClearFilters.setOnClickListener(v -> {
            seekPrice.setProgress(100000);
            tvPriceMax.setText("₹100000");
            checkboxInStock.setChecked(false);
            chipGroupBrands.clearCheck();
            rgSort.clearCheck();
            restoreDisplayedFromAll();
            bottomSheetBehavior.setState(BottomSheetBehavior.STATE_HIDDEN);
        });

        btnApplyFilters.setOnClickListener(v -> applyFilters());
    }

    // -------------------------------------------------------------------------
    private void startCategoryStrictListener() {

        if (productsListener != null) productsListener.remove();

        Query strictQuery = firestore.collection("products")
                .whereEqualTo("categoryName", categoryTitle);

        Log.d(TAG, "Strict Firestore query categoryName = " + categoryTitle);

        productsListener = strictQuery.addSnapshotListener((snap, e) -> {
            if (e != null) {
                Toast.makeText(this, e.getMessage(), Toast.LENGTH_SHORT).show();
                return;
            }
            if (snap == null) return;

            List<Product> fresh = new ArrayList<>();

            for (DocumentSnapshot doc : snap.getDocuments()) {
                Product p = productFromDoc(doc);
                if (p != null) fresh.add(p);
            }

            updateProductList(fresh);

            if (fresh.isEmpty()) {
                Toast.makeText(this, "No products found in this category.", Toast.LENGTH_SHORT).show();
            }
        });
    }

    // -------------------------------------------------------------------------
    private Product productFromDoc(@NonNull DocumentSnapshot doc) {

        String id = doc.getId();
        String name = doc.getString("name");
        if (name == null) name = "";

        String image = doc.getString("image");
        if (image == null) image = doc.getString("imageUrl");

        if (image == null) {
            try {
                List<String> imgs = (List<String>) doc.get("imageUrls");
                if (imgs != null && !imgs.isEmpty()) image = imgs.get(0);
            } catch (Exception ignored) {}
        }
        if (image == null) image = "";

        Double price = doc.getDouble("buyerPrice");
        if (price == null) price = 0.0;

        Double mrp = doc.getDouble("mrpPrice");
        if (mrp == null) mrp = price;

        String category = doc.getString("categoryName");
        if (category == null) category = "";

        return new Product(id, name, image, price, mrp, category);
    }

    // -------------------------------------------------------------------------
    private void updateProductList(List<Product> fresh) {
        allProducts.clear();
        allProducts.addAll(fresh);

        displayedProducts.clear();
        displayedProducts.addAll(fresh);

        adapter.notifyDataSetChanged();
    }

    // -------------------------------------------------------------------------
    private void filterSearch(String q) {
        q = q.toLowerCase().trim();
        if (q.isEmpty()) {
            restoreDisplayedFromAll();
            return;
        }

        List<Product> filtered = new ArrayList<>();
        for (Product p : allProducts) {
            if (p.getName().toLowerCase().contains(q)) {
                filtered.add(p);
            }
        }
        updateDisplayed(filtered);
    }

    private void restoreDisplayedFromAll() {
        updateDisplayed(new ArrayList<>(allProducts));
    }

    private void updateDisplayed(List<Product> list) {
        displayedProducts.clear();
        displayedProducts.addAll(list);
        adapter.notifyDataSetChanged();
    }

    // -------------------------------------------------------------------------
    private void applyFilters() {

        double maxPrice = seekPrice.getProgress();

        List<Product> filtered = new ArrayList<>();

        for (Product p : allProducts) {
            boolean okPrice = p.getPrice() <= maxPrice;
            boolean okStock = true;

            if (okPrice && okStock) filtered.add(p);
        }

        // SORT
        int selected = rgSort.getCheckedRadioButtonId();
        if (selected == R.id.rb_sort_price_low_high) {
            filtered.sort((a, b) -> Double.compare(a.getPrice(), b.getPrice()));
        }
        else if (selected == R.id.rb_sort_price_high_low) {
            filtered.sort((a, b) -> Double.compare(b.getPrice(), a.getPrice()));
        }

        updateDisplayed(filtered);
        bottomSheetBehavior.setState(BottomSheetBehavior.STATE_HIDDEN);
    }

    // -------------------------------------------------------------------------
    private void setupBackHandler() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {

                if (layoutSearch.getVisibility() == View.VISIBLE) {
                    toggleSearch(false);
                    return;
                }

                if (bottomSheetBehavior.getState() != BottomSheetBehavior.STATE_HIDDEN) {
                    bottomSheetBehavior.setState(BottomSheetBehavior.STATE_HIDDEN);
                    return;
                }

                finish();
            }
        });
    }

    // -------------------------------------------------------------------------
    private void showKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        imm.showSoftInput(etSearch, InputMethodManager.SHOW_IMPLICIT);
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        View v = getCurrentFocus();
        if (v != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (productsListener != null) productsListener.remove();
    }
}
