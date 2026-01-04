package com.valuemart.app.Admin;

import android.Manifest;
import android.app.ProgressDialog;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.cloudinary.android.MediaManager;
import com.cloudinary.android.callback.ErrorInfo;
import com.cloudinary.android.callback.UploadCallback;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.valuemart.app.Admin.Products.Add_Category_Dialog;
import com.valuemart.app.Admin.Products.ProductImagesAdapter;
import com.valuemart.app.R;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

public class Add_ProductsActivity extends AppCompatActivity {

    private static final String TAG = "Add_ProductsActivity";

    // views
    ImageView imgSelectProduct;
    RecyclerView rvSelectedImages;
    ProductImagesAdapter imagesAdapter;
    TextView tvSelectImage;
    Spinner spinnerCategory;
    TextInputEditText etProductName, etBuyerPrice, etMrpPrice, etVariant, etDescription;
    MaterialButton btnAddCategory, btnAddProduct, btnPickProductImages;

    // data
    List<Uri> selectedProductImageUris = new ArrayList<>();
    ProgressDialog dialog;
    FirebaseFirestore firestore;

    List<String> categoryList = new ArrayList<>();
    ArrayAdapter<String> adapter;

    public static final int PERMISSION_REQUEST_CODE = 2001;
    private Add_Category_Dialog categoryDialogRef;

    // activity results
    private ActivityResultLauncher<Intent> categoryImageLauncher;
    private ActivityResultLauncher<Intent> productImagesLauncher;

    // limits
    private static final int MAX_IMAGES = 8;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);

        try {
            setContentView(R.layout.activity_add_products);

            firestore = FirebaseFirestore.getInstance();

            // IMPORTANT: make sure your activity_add_products.xml contains an ImageView with id imgSelectProduct.
            imgSelectProduct = findViewById(R.id.imgSelectProduct); // add this ImageView in XML
            tvSelectImage = findViewById(R.id.tvSelectImage);
            spinnerCategory = findViewById(R.id.spinnerCategory);
            etProductName = findViewById(R.id.etProductName);
            etBuyerPrice = findViewById(R.id.etBuyerPrice);
            etMrpPrice = findViewById(R.id.etMrpPrice);
            etVariant = findViewById(R.id.etVariant);
            etDescription = findViewById(R.id.etDescription);
            btnAddCategory = findViewById(R.id.btnAddCategory);
            btnAddProduct = findViewById(R.id.btnAddProduct);
            btnPickProductImages = findViewById(R.id.btnPickProductImages);
            MaterialToolbar toolbar = findViewById(R.id.toolbarAddProduct);

            toolbar.setNavigationOnClickListener(v -> {
                finish(); // go back to previous screen
            });


            dialog = new ProgressDialog(this);
            dialog.setCancelable(false);

            // RecyclerView
            rvSelectedImages = findViewById(R.id.rvSelectedImages);
            LinearLayoutManager lm = new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false);
            rvSelectedImages.setLayoutManager(lm);

            // adapter: ensure ProductImagesAdapter class exists and matches constructor
            imagesAdapter = new ProductImagesAdapter(this, selectedProductImageUris, position -> {
                if (position >= 0 && position < selectedProductImageUris.size()) {
                    selectedProductImageUris.remove(position);
                    imagesAdapter.notifyItemRemoved(position);
                    // update preview
                    if (!selectedProductImageUris.isEmpty()) {
                        imgSelectProduct.setImageURI(selectedProductImageUris.get(0));
                        tvSelectImage.setText(selectedProductImageUris.size() + " images selected");
                    } else {
                        imgSelectProduct.setImageResource(R.drawable.ic_placeholder);
                        tvSelectImage.setText("Tap to upload product image");
                    }
                }
            });
            rvSelectedImages.setAdapter(imagesAdapter);

            // Init Cloudinary (safe)
            try {
                Map<String, Object> config = new HashMap<>();
                config.put("cloud_name", "dfgnacndd"); // replace with real cloud name
                MediaManager.init(this, config);
            } catch (Throwable t) {
                Log.w(TAG, "Cloudinary init failed: " + t.getMessage(), t);
            }

            adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, categoryList);
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            spinnerCategory.setAdapter(adapter);

            setupActivityResultLaunchers();
            loadCategories();

            // Pick product images -> allow multiple selection
            MaterialButton.OnClickListener pickImagesClick = v -> {
                if (!checkAndRequestStoragePermission()) return;

                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.setType("image/*");
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                intent.addCategory(Intent.CATEGORY_OPENABLE);

                // Request read + persistable so we can try to persist
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);

                Intent chooser = Intent.createChooser(intent, "Select product images");
                chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);

                productImagesLauncher.launch(chooser);
            };

            btnPickProductImages.setOnClickListener(pickImagesClick);
            if (imgSelectProduct != null) imgSelectProduct.setOnClickListener(pickImagesClick);
            if (tvSelectImage != null) tvSelectImage.setOnClickListener(pickImagesClick);

            btnAddCategory.setOnClickListener(v -> openCategoryDialog());
            btnAddProduct.setOnClickListener(v -> validateAndUploadProduct());

        } catch (Throwable t) {
            Log.e(TAG, "Fatal error in onCreate()", t);
            Toast.makeText(this, "Failed to open Add Product screen: " + t.getClass().getSimpleName(), Toast.LENGTH_LONG).show();
            try { finish(); } catch (Exception ignored) {}
        }
    }

    private void setupActivityResultLaunchers() {
        // single image for category
        categoryImageLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    try {
                        if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                            Intent data = result.getData();
                            Uri uri = data.getData();
                            if (uri != null) {
                                tryTakePersistableUriPermission(data, uri);
                                if (categoryDialogRef != null) categoryDialogRef.handlePickedImage(uri);
                            }
                        }
                    } catch (Throwable t) {
                        Log.e(TAG, "Error handling category image result", t);
                        Toast.makeText(this, "Failed to handle category image", Toast.LENGTH_SHORT).show();
                    }
                });

        // multiple images for product
        productImagesLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    try {
                        if (result.getResultCode() != RESULT_OK || result.getData() == null) return;

                        Intent data = result.getData();

                        // replace selection each time — remove this if you want to append
                        selectedProductImageUris.clear();

                        ClipData cd = data.getClipData();
                        if (cd != null) {
                            for (int i = 0; i < cd.getItemCount(); i++) {
                                if (selectedProductImageUris.size() >= MAX_IMAGES) break;
                                Uri uri = cd.getItemAt(i).getUri();
                                if (uri != null && !selectedProductImageUris.contains(uri)) {
                                    tryTakePersistableUriPermission(data, uri);
                                    selectedProductImageUris.add(uri);
                                }
                            }
                        } else {
                            Uri uri = data.getData();
                            if (uri != null && !selectedProductImageUris.contains(uri)) {
                                tryTakePersistableUriPermission(data, uri);
                                selectedProductImageUris.add(uri);
                            }
                        }

                        // update UI
                        runOnUiThread(() -> {
                            if (imagesAdapter != null) imagesAdapter.notifyDataSetChanged();

                            if (!selectedProductImageUris.isEmpty() && imgSelectProduct != null) {
                                imgSelectProduct.setImageURI(selectedProductImageUris.get(0));
                                if (tvSelectImage != null)
                                    tvSelectImage.setText(selectedProductImageUris.size() + " images selected");
                            } else {
                                if (imgSelectProduct != null) imgSelectProduct.setImageResource(R.drawable.image_placeholder_rounded);
                                if (tvSelectImage != null) tvSelectImage.setText("Tap to upload product image");
                            }

                            Toast.makeText(Add_ProductsActivity.this,
                                    selectedProductImageUris.size() + " images selected",
                                    Toast.LENGTH_SHORT).show();
                        });

                    } catch (Throwable t) {
                        Log.e(TAG, "Error handling product images result", t);
                        Toast.makeText(this, "Failed to pick images", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    /**
     * If the picker returned persistable flags, try to persist them so background work can use the Uri later.
     * If not possible, fall back to copying to cache (your upload code already handles content Uris by copying).
     */
    private void tryTakePersistableUriPermission(Intent data, Uri uri) {
        if (uri == null || data == null) return;

        try {
            final int takeFlags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            if (takeFlags == 0) {
                Log.d(TAG, "No persistable read/write flags returned for " + uri + " — skipping.");
                return;
            }

            try {
                //noinspection WrongConstant
                getContentResolver().takePersistableUriPermission(uri, takeFlags);
                Log.d(TAG, "Persisted URI permission for: " + uri);
            } catch (SecurityException se) {
                Log.w(TAG, "Provider refused persistable permission for " + uri + ": " + se.getMessage());
            } catch (Throwable t) {
                Log.w(TAG, "Unexpected error taking persistable permission for " + uri, t);
            }
        } catch (Throwable ignored) {}
    }

    private void openCategoryDialog() {
        categoryDialogRef = new Add_Category_Dialog(this, () -> {
            runOnUiThread(() -> {
                Toast.makeText(this, "Category Added", Toast.LENGTH_SHORT).show();
                loadCategories();
            });
        });

        if (!checkAndRequestStoragePermission()) {
            categoryDialogRef.show();
            return;
        }

        categoryDialogRef.show();

        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("image/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);

        Intent chooser = Intent.createChooser(intent, "Choose category image");
        chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        categoryImageLauncher.launch(chooser);
    }

    private void loadCategories() {
        final int currentSelection = spinnerCategory.getSelectedItemPosition();
        firestore.collection("categories")
                .orderBy("name", Query.Direction.ASCENDING)
                .get()
                .addOnSuccessListener(q -> {
                    categoryList.clear();
                    for (int i = 0; i < q.getDocuments().size(); i++) {
                        String name = q.getDocuments().get(i).getString("name");
                        if (name != null) categoryList.add(name);
                    }
                    adapter.notifyDataSetChanged();
                    if (!categoryList.isEmpty()) {
                        int newPos = Math.max(0, Math.min(currentSelection, categoryList.size() - 1));
                        spinnerCategory.setSelection(newPos);
                    }
                })
                .addOnFailureListener(e -> {
                    Log.w(TAG, "Failed to load categories: " + e.getMessage(), e);
                    Toast.makeText(this, "Failed to load categories: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    private boolean checkAndRequestStoragePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.READ_MEDIA_IMAGES}, PERMISSION_REQUEST_CODE);
                return false;
            }
        } else {
            if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, PERMISSION_REQUEST_CODE);
                return false;
            }
        }
        return true;
    }

    private void validateAndUploadProduct() {
        if (selectedProductImageUris.isEmpty()) {
            Toast.makeText(this, "Select product images", Toast.LENGTH_SHORT).show();
            return;
        }
        if (etProductName.getText() == null || etProductName.getText().toString().trim().isEmpty()) {
            Toast.makeText(this, "Product name required", Toast.LENGTH_SHORT).show();
            return;
        }
        if (etBuyerPrice.getText() == null || etBuyerPrice.getText().toString().trim().isEmpty()) {
            Toast.makeText(this, "Buyer price required", Toast.LENGTH_SHORT).show();
            return;
        }
        if (etMrpPrice.getText() == null || etMrpPrice.getText().toString().trim().isEmpty()) {
            Toast.makeText(this, "MRP required", Toast.LENGTH_SHORT).show();
            return;
        }
        if (spinnerCategory.getSelectedItem() == null || spinnerCategory.getSelectedItem().toString().trim().isEmpty()) {
            Toast.makeText(this, "Select a category", Toast.LENGTH_SHORT).show();
            return;
        }

        // Disable button to prevent duplicate clicks
        btnAddProduct.setEnabled(false);
        uploadProductImagesAndSave(selectedProductImageUris);
    }

    private void uploadProductImagesAndSave(List<Uri> uris) {
        dialog.setMessage("Uploading product images...");
        dialog.show();

        List<String> uploadedUrls = Collections.synchronizedList(new ArrayList<>());
        AtomicInteger counter = new AtomicInteger(uris.size());

        for (Uri uri : uris) {
            new Thread(() -> {
                File temp = null;
                try {
                    temp = copyUriToFile(uri);
                } catch (Exception e) {
                    Log.e(TAG, "Failed to prepare image: " + e.getMessage(), e);
                    runOnUiThread(() -> {
                        dialog.dismiss();
                        btnAddProduct.setEnabled(true);
                        Toast.makeText(Add_ProductsActivity.this, "Failed to prepare image: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    });
                    if (counter.decrementAndGet() == 0) {
                        runOnUiThread(() -> {
                            if (uploadedUrls.isEmpty()) dialog.dismiss();
                        });
                    }
                    return;
                }

                File finalTemp = temp;
                try {
                    MediaManager.get().upload(finalTemp.getAbsolutePath())
                            .unsigned("product_imgs")
                            .callback(new UploadCallback() {
                                @Override public void onStart(String requestId) {}
                                @Override public void onProgress(String requestId, long bytes, long totalBytes) {
                                    if (totalBytes > 0) {
                                        int percent = (int) ((bytes * 100) / totalBytes);
                                        runOnUiThread(() -> dialog.setMessage("Uploading images... " + percent + "%"));
                                    }
                                }

                                @Override
                                public void onSuccess(String requestId, Map resultData) {
                                    try {
                                        if (resultData != null && resultData.get("secure_url") != null) {
                                            uploadedUrls.add(resultData.get("secure_url").toString());
                                        }
                                    } catch (Throwable t) {
                                        Log.w(TAG, "Error reading upload result", t);
                                    }
                                    try { if (finalTemp.exists()) finalTemp.delete(); } catch (Exception ignored) {}

                                    if (counter.decrementAndGet() == 0) {
                                        runOnUiThread(() -> {
                                            if (uploadedUrls.isEmpty()) {
                                                dialog.dismiss();
                                                btnAddProduct.setEnabled(true);
                                                Toast.makeText(Add_ProductsActivity.this, "No image URLs returned from upload", Toast.LENGTH_LONG).show();
                                            } else {
                                                saveProductToFirestoreWithUrls(uploadedUrls);
                                            }
                                        });
                                    }
                                }

                                @Override
                                public void onError(String requestId, ErrorInfo error) {
                                    Log.e(TAG, "Upload failed: " + (error != null ? error.getDescription() : "unknown"));
                                    try { if (finalTemp.exists()) finalTemp.delete(); } catch (Exception ignored) {}
                                    if (counter.decrementAndGet() == 0) {
                                        runOnUiThread(() -> {
                                            dialog.dismiss();
                                            btnAddProduct.setEnabled(true);
                                            Toast.makeText(Add_ProductsActivity.this, "Upload failed: " + (error != null ? error.getDescription() : "unknown"), Toast.LENGTH_LONG).show();
                                        });
                                    }
                                }

                                @Override public void onReschedule(String requestId, ErrorInfo error) {}
                            }).dispatch();
                } catch (Throwable t) {
                    Log.e(TAG, "MediaManager upload dispatch failed", t);
                    try { if (finalTemp.exists()) finalTemp.delete(); } catch (Exception ignored) {}
                    if (counter.decrementAndGet() == 0) {
                        runOnUiThread(() -> {
                            dialog.dismiss();
                            btnAddProduct.setEnabled(true);
                            Toast.makeText(Add_ProductsActivity.this, "Upload failed", Toast.LENGTH_LONG).show();
                        });
                    }
                }
            }).start();
        }
    }

    private void saveProductToFirestoreWithUrls(List<String> imageUrls) {
        dialog.setMessage("Saving product...");

        String name = etProductName.getText().toString().trim();
        String category = spinnerCategory.getSelectedItem() != null ? spinnerCategory.getSelectedItem().toString() : "";
        String buyer = etBuyerPrice.getText().toString().trim();
        String mrp = etMrpPrice.getText().toString().trim();
        String variant = etVariant.getText() == null ? "" : etVariant.getText().toString().trim();
        String desc = etDescription.getText() == null ? "" : etDescription.getText().toString().trim();

        firestore.collection("categories")
                .whereEqualTo("name", category)
                .limit(1)
                .get()
                .addOnSuccessListener(q -> {
                    String catImage = "";
                    if (!q.isEmpty()) catImage = q.getDocuments().get(0).getString("imageUrl");

                    HashMap<String, Object> map = new HashMap<>();
                    map.put("name", name);
                    try { map.put("buyerPrice", Double.parseDouble(buyer)); } catch (Exception ex) { map.put("buyerPrice", 0.0); }
                    try { map.put("mrpPrice", Double.parseDouble(mrp)); } catch (Exception ex) { map.put("mrpPrice", 0.0); }

                    map.put("variant", variant);
                    map.put("description", desc);
                    map.put("categoryName", category);
                    map.put("categoryImage", catImage);
                    map.put("imageUrls", imageUrls);
                    if (!imageUrls.isEmpty()) map.put("imageUrl", imageUrls.get(0));
                    map.put("createdAt", System.currentTimeMillis());
                    map.put("inStock", true);

                    firestore.collection("products").add(map)
                            .addOnSuccessListener(a -> {
                                dialog.dismiss();
                                btnAddProduct.setEnabled(true);
                                Toast.makeText(this, "Product Added", Toast.LENGTH_SHORT).show();
                                try { setResult(RESULT_OK); } catch (Exception ignored) {}
                                finish();
                            })
                            .addOnFailureListener(e -> {
                                dialog.dismiss();
                                btnAddProduct.setEnabled(true);
                                Log.e(TAG, "Error saving product", e);
                                Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                            });
                })
                .addOnFailureListener(e -> {
                    dialog.dismiss();
                    btnAddProduct.setEnabled(true);
                    Log.e(TAG, "Failed to fetch category info", e);
                    Toast.makeText(this, "Failed to fetch category info: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    private File copyUriToFile(Uri uri) throws Exception {
        if (uri == null) throw new Exception("URI is null");

        String fileName = "prod_" + System.currentTimeMillis() + ".jpg";
        Cursor returnCursor = null;
        try {
            returnCursor = getContentResolver().query(uri, null, null, null, null);
            if (returnCursor != null && returnCursor.moveToFirst()) {
                int nameIndex = returnCursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (nameIndex >= 0) {
                    String name = returnCursor.getString(nameIndex);
                    if (name != null && name.trim().length() > 0) fileName = name;
                }
            }
        } finally {
            if (returnCursor != null) returnCursor.close();
        }

        File tempFile = new File(getCacheDir(), fileName);
        try (InputStream input = getContentResolver().openInputStream(uri);
             OutputStream output = new FileOutputStream(tempFile)) {

            if (input == null) throw new Exception("Unable to open input stream from URI");

            byte[] buffer = new byte[8 * 1024];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            output.flush();
        }
        return tempFile;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "Permission granted; tap again to pick images.", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Permission required to pick images", Toast.LENGTH_LONG).show();
            }
        }
    }
}
