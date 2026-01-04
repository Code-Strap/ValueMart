package com.valuemart.app.Admin.Products;

import android.app.ProgressDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.MenuItem;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.firestore.DocumentChange;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.textfield.TextInputEditText;
import com.valuemart.app.Admin.Add_ProductsActivity;
import com.valuemart.app.R;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ProductsActivity extends AppCompatActivity {

    private RecyclerView rvProducts;
    private productAdapter adapter;
    private List<productModel> products = new ArrayList<>();

    private FirebaseFirestore firestore;
    private ListenerRegistration productsListener;

    private ProgressDialog progressDialog;

    private TextInputEditText etSearch ;
    private MaterialButton btnSort, btnFilter;
    private ChipGroup chipGroupSort, chipGroupFilter;
    private Chip chipNewArrival, chipLowToHigh, chipHighToLow, chipCategoryAll, chipOutOfStock;
    private FloatingActionButton fabAdd;

    private TextView tvShowingCount;

    private String currentSortMode = "new"; // default to new arrival
    private boolean onlyOutOfStock = false;

    // ActivityResultLauncher for edit/add product
    private ActivityResultLauncher<Intent> editProductLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_products);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);

        // If your layout has a Toolbar, wire it here.
        // Make sure your activity_products.xml includes a Toolbar with id: toolbarProducts
        Toolbar toolbar = findViewById(R.id.toolbarProducts);
        if (toolbar != null) {
            setSupportActionBar(toolbar);
            // show back arrow
            if (getSupportActionBar() != null) {
                getSupportActionBar().setDisplayHomeAsUpEnabled(true);
                getSupportActionBar().setHomeAsUpIndicator(R.drawable.arrow_back); // optional: custom icon
            }
            // handle navigation click -- finish activity
            toolbar.setNavigationOnClickListener(v -> finish());
        }

        // init views
        rvProducts = findViewById(R.id.rvProducts);
        btnSort = findViewById(R.id.btnSort);
        etSearch = findViewById(R.id.etSearch);
        btnFilter = findViewById(R.id.btnFilter);
        chipGroupSort = findViewById(R.id.chipGroupSort);
        chipGroupFilter = findViewById(R.id.chipGroupFilter);
        chipNewArrival = findViewById(R.id.chipNewArrival);
        chipLowToHigh = findViewById(R.id.chipLowToHigh);
        chipHighToLow = findViewById(R.id.chipHighToLow);
        chipCategoryAll = findViewById(R.id.chipCategoryAll);
        chipOutOfStock = findViewById(R.id.chipOutOfStock);
        fabAdd = findViewById(R.id.fabAddProduct);
        tvShowingCount = findViewById(R.id.tvShowingCount);

        // RecyclerView setup
        rvProducts.setLayoutManager(new LinearLayoutManager(this));
        adapter = new productAdapter(this, products);
        rvProducts.setAdapter(adapter);

        // Firestore
        firestore = FirebaseFirestore.getInstance();

        // Progress dialog
        progressDialog = new ProgressDialog(this);
        progressDialog.setMessage("Loading products...");
        progressDialog.setCancelable(false);
        progressDialog.show();

        // Register activity result launcher for edit/add product so we can refresh on success
        editProductLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    // If Add_ProductsActivity returns RESULT_OK, refresh the product list
                    if (result.getResultCode() == RESULT_OK) {
                        // Reload categories/products: easiest is to clear+reload snapshot listener
                        reloadProducts();
                    }
                });

        // Adapter actions
        adapter.setOnProductActionListener(new productAdapter.OnProductActionListener() {
            @Override
            public void onItemClick(productModel product, int position) {
                // open product details or edit depending on your flow
                Toast.makeText(ProductsActivity.this, "Clicked: " + product.getName(), Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onEdit(productModel product, int position) {
                // Launch Add_ProductsActivity for editing using ActivityResultLauncher
                Intent i = new Intent(ProductsActivity.this, Add_ProductsActivity.class);
                i.putExtra("productId", product.getId());
                editProductLauncher.launch(i);
            }

            @Override
            public void onDelete(productModel product, int position) {
                confirmAndDelete(product);
            }
        });

        // FAB -> Add product (launch Add_ProductsActivity; refresh on RESULT_OK)
        fabAdd.setOnClickListener(v -> {
            Intent i = new Intent(ProductsActivity.this, Add_ProductsActivity.class);
            editProductLauncher.launch(i);
        });

        // Search: live filter
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                String q = s == null ? "" : s.toString();
                adapter.filterByQuery(q);
                updateShowingCount();
            }
            @Override public void afterTextChanged(Editable s) { }
        });

        // Sort & Filter button toggles
        btnSort.setOnClickListener(v -> {
            chipGroupSort.setVisibility(chipGroupSort.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            chipGroupFilter.setVisibility(View.GONE);
        });

        btnFilter.setOnClickListener(v -> {
            chipGroupFilter.setVisibility(chipGroupFilter.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            chipGroupSort.setVisibility(View.GONE);
        });

        // Chip selection handlers
        chipGroupSort.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.chipNewArrival) {
                currentSortMode = "new";
                adapter.sort("new");
            } else if (checkedId == R.id.chipLowToHigh) {
                currentSortMode = "low";
                adapter.sort("low");
            } else if (checkedId == R.id.chipHighToLow) {
                currentSortMode = "high";
                adapter.sort("high");
            }
            updateShowingCount();
        });

        chipOutOfStock.setOnCheckedChangeListener((buttonView, isChecked) -> {
            onlyOutOfStock = isChecked;
            adapter.filterOutOfStock(onlyOutOfStock);
            updateShowingCount();
        });

        // CategoryAll simply resets filters when clicked
        chipCategoryAll.setOnClickListener(v -> {
            adapter.resetFilters();
            etSearch.setText("");
            chipGroupFilter.clearCheck();
            chipGroupSort.clearCheck();
            currentSortMode = "new";
            adapter.sort("new");
            updateShowingCount();
        });

        // Start listening to Firestore for products
        startProductsListener();
    }

    private void reloadProducts() {
        // remove and restart the listener to force a full refresh from Firestore
        if (productsListener != null) {
            productsListener.remove();
            productsListener = null;
        }
        products.clear();
        adapter.setProducts(products);
        startProductsListener();
    }

    private void startProductsListener() {
        // Query: newest first by createdAt (assumed to be epoch millis)
        Query q = firestore.collection("products").orderBy("createdAt", Query.Direction.DESCENDING);

        productsListener = q.addSnapshotListener((snapshots, e) -> {
            if (e != null) {
                progressDialog.dismiss();
                Toast.makeText(ProductsActivity.this, "Failed to load products: " + e.getMessage(), Toast.LENGTH_LONG).show();
                return;
            }

            if (snapshots == null) {
                progressDialog.dismiss();
                return;
            }

            boolean changed = false;

            for (DocumentChange dc : snapshots.getDocumentChanges()) {
                DocumentSnapshot doc = dc.getDocument();
                String id = doc.getId();

                switch (dc.getType()) {
                    case ADDED: {
                        productModel p = productModel.fromDocument(doc);
                        // avoid duplicates
                        boolean exists = false;
                        for (productModel x : products) if (x.getId().equals(id)) { exists = true; break; }
                        if (!exists) {
                            products.add(0, p); // new at top
                            changed = true;
                        }
                        break;
                    }
                    case MODIFIED: {
                        productModel updated = productModel.fromDocument(doc);
                        for (int i = 0; i < products.size(); i++) {
                            if (products.get(i).getId().equals(id)) {
                                products.set(i, updated);
                                changed = true;
                                break;
                            }
                        }
                        break;
                    }
                    case REMOVED: {
                        for (int i = products.size() - 1; i >= 0; i--) {
                            if (products.get(i).getId().equals(id)) {
                                products.remove(i);
                                changed = true;
                                break;
                            }
                        }
                        break;
                    }
                }
            }

            if (changed) {
                // refresh adapter lists (use setProducts so originalList resets)
                adapter.setProducts(products);
                // apply active filters/sorts
                if (onlyOutOfStock) adapter.filterOutOfStock(true);
                if (etSearch.getText() != null && !etSearch.getText().toString().trim().isEmpty())
                    adapter.filterByQuery(etSearch.getText().toString());
                if (currentSortMode != null) adapter.sort(currentSortMode);
                updateShowingCount();
            }

            progressDialog.dismiss();
        });
    }

    private void confirmAndDelete(productModel p) {
        new AlertDialog.Builder(this)
                .setTitle("Delete product")
                .setMessage(String.format(Locale.getDefault(), "Are you sure you want to delete \"%s\"?", p.getName()))
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (dialog, which) -> deleteProduct(p))
                .show();
    }

    private void deleteProduct(productModel p) {
        // Remove from Firestore
        firestore.collection("products").document(p.getId()).delete()
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(ProductsActivity.this, "Product deleted", Toast.LENGTH_SHORT).show();
                })
                .addOnFailureListener(e -> {
                    Toast.makeText(ProductsActivity.this, "Failed to delete: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    private void updateShowingCount() {
        int count = adapter.getItemCount();
        if (tvShowingCount != null) {
            tvShowingCount.setVisibility(View.VISIBLE);
            tvShowingCount.setText("Showing " + count + " products");
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (productsListener != null) productsListener.remove();
    }
}
