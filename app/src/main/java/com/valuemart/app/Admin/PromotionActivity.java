package com.valuemart.app.Admin;

import android.app.DatePickerDialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.widget.ArrayAdapter;
import android.widget.DatePicker;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentChange;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.valuemart.app.R;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Hardened PromotionActivity — now with category spinner populated and light-themed dropdown.
 * Replace CLOUDINARY_* values with your Cloudinary details.
 */
public class PromotionActivity extends AppCompatActivity {
    private static final String TAG = "PromotionActivity";

    // CONFIG
    private static final String CLOUDINARY_CLOUD_NAME = "dfgnacndd"; // <--- set
    private static final String CLOUDINARY_UPLOAD_PRESET = "Banner_imgs"; // <--- set (unsigned)
    private static final String CLOUDINARY_UPLOAD_URL = "https://api.cloudinary.com/v1_1/" + CLOUDINARY_CLOUD_NAME + "/image/upload";

    // UI
    private LinearLayout LLCardBanners, LLCardCoupons;
    private RecyclerView rvBanners, rvCoupons;
    private View emptyBanners, emptyCoupons;
    private View fabAdd;
    private TextView tvTotalCount, tvActiveCount;

    // Dialog preview reference for immediate update
    private ImageView dialogBannerPreview = null;

    // Firestore
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final CollectionReference bannersRef = db.collection("banners");
    private final CollectionReference couponsRef = db.collection("coupons");

    // Data
    private final List<BannerModel> bannersList = new ArrayList<>();
    private final List<CouponModel> couponsList = new ArrayList<>();

    // Categories cache: docId -> friendly name
    private final Map<String, String> categoriesMap = new HashMap<>();
    // also keep lists for adapter population (names preserve order)
    private final List<String> categoryIds = new ArrayList<>();
    private final List<String> categoryNames = new ArrayList<>();

    // Adapters
    private BannerAdapter bannerAdapter;
    private CouponAdapter couponAdapter;

    // Mode
    private enum Mode { BANNERS, COUPONS }
    private Mode currentMode = Mode.BANNERS;

    // Image picker
    private ActivityResultLauncher<String> pickImageLauncher;
    private Uri pendingImageUriForDialog = null;

    // Keep a reference to dialog spinner while dialog is open so loader can update it
    private Spinner dialogCategorySpinner = null;

    // background executor
    private final ExecutorService bg = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        try {
            setContentView(R.layout.activity_promotion);
        } catch (Exception ex) {
            Log.e(TAG, "setContentView failed", ex);
            Toast.makeText(this, "Failed to load layout: " + ex.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        // find views (defensive)
        LLCardBanners = safeFindViewById(R.id.LLCardBanners);
        LLCardCoupons = safeFindViewById(R.id.LLCardCoupons);
        rvBanners = safeFindViewById(R.id.rvBanners);
        rvCoupons = safeFindViewById(R.id.rvCoupons);
        emptyBanners = safeFindViewById(R.id.emptyBanners);
        emptyCoupons = safeFindViewById(R.id.emptyCoupons);
        fabAdd = safeFindViewById(R.id.fabAdd);
        tvTotalCount = safeFindViewById(R.id.tvTotalCount);
        tvActiveCount = safeFindViewById(R.id.tvActiveCount);

        // guard: fail early if key views are missing
        if (LLCardBanners == null || LLCardCoupons == null || rvBanners == null || rvCoupons == null || fabAdd == null) {
            Log.e(TAG, "Essential view(s) missing from layout. Aborting PromotionActivity start.");
            Toast.makeText(this, "UI error: promotion layout IDs missing", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        // setup adapters
        bannerAdapter = new BannerAdapter();
        rvBanners.setLayoutManager(new LinearLayoutManager(this));
        rvBanners.setAdapter(bannerAdapter);

        couponAdapter = new CouponAdapter();
        rvCoupons.setLayoutManager(new LinearLayoutManager(this));
        rvCoupons.setAdapter(couponAdapter);

        // load categories so we can show friendly names and populate dialog spinner when opened
        loadCategories();

        // image picker — updates preview on UI thread safely
        pickImageLauncher = registerForActivityResult(new ActivityResultContracts.GetContent(),
                new ActivityResultCallback<Uri>() {
                    @Override
                    public void onActivityResult(Uri uri) {
                        runOnUiThread(() -> {
                            if (uri != null) {
                                pendingImageUriForDialog = uri;
                                Toast.makeText(PromotionActivity.this, "Image selected", Toast.LENGTH_SHORT).show();
                                if (dialogBannerPreview != null) {
                                    try {
                                        Glide.with(PromotionActivity.this)
                                                .load(pendingImageUriForDialog)
                                                .centerCrop()
                                                .into(dialogBannerPreview);
                                    } catch (Exception e) {
                                        try {
                                            dialogBannerPreview.setImageURI(pendingImageUriForDialog);
                                        } catch (Exception ignored) {}
                                    }
                                }
                            }
                        });
                    }
                });

        // clicks
        LLCardBanners.setOnClickListener(v -> showBanners());
        LLCardCoupons.setOnClickListener(v -> showCoupons());
        fabAdd.setOnClickListener(v -> {
            if (currentMode == Mode.BANNERS) showAddBannerDialog();
            else showAddCouponDialog();
        });

        // start listeners
        startFirestoreListeners();

        // default
        showBanners();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try { bg.shutdownNow(); } catch (Exception ignored) {}
    }

    // safe findViewById wrapper (returns null if not found)
    private <T extends View> T safeFindViewById(int id) {
        try {
            //noinspection unchecked
            return (T) findViewById(id);
        } catch (Exception ex) {
            Log.w(TAG, "safeFindViewById failed for id: " + id, ex);
            return null;
        }
    }

    // ---------- Firestore realtime listeners ----------
    private void startFirestoreListeners() {
        try {
            bannersRef.orderBy("createdAt").addSnapshotListener((snapshots, e) -> {
                if (e != null) {
                    Log.w(TAG, "banners listener error", e);
                    return;
                }
                if (snapshots == null) return;

                boolean modified = false;
                for (DocumentChange dc : snapshots.getDocumentChanges()) {
                    DocumentSnapshot ds = dc.getDocument();
                    String id = ds.getId();
                    String title = ds.getString("title");
                    String category = ds.getString("category");
                    Boolean active = ds.getBoolean("active");
                    String imageUrl = ds.getString("imageUrl");
                    long createdAt = ds.getLong("createdAt") == null ? 0L : ds.getLong("createdAt");
                    BannerModel m = new BannerModel(id, imageUrl, title, category, active != null && active, createdAt);

                    switch (dc.getType()) {
                        case ADDED:
                            bannersList.add(0, m);
                            modified = true;
                            break;
                        case MODIFIED:
                            replaceBanner(m);
                            modified = true;
                            break;
                        case REMOVED:
                            removeBannerById(id);
                            modified = true;
                            break;
                    }
                }
                if (modified) {
                    runOnUiThread(() -> {
                        try {
                            bannerAdapter.notifyDataSetChanged();
                            if (emptyBanners != null) emptyBanners.setVisibility(bannersList.isEmpty() ? View.VISIBLE : View.GONE);
                            updateCounts();
                        } catch (Exception ex) { Log.e(TAG, "UI update error (banners)", ex); }
                    });
                }
            });
        } catch (Exception ex) {
            Log.e(TAG, "startFirestoreListeners:banners error", ex);
        }

        try {
            couponsRef.orderBy("createdAt").addSnapshotListener((snapshots, e) -> {
                if (e != null) {
                    Log.w(TAG, "coupons listener error", e);
                    return;
                }
                if (snapshots == null) return;

                boolean modified = false;
                for (DocumentChange dc : snapshots.getDocumentChanges()) {
                    DocumentSnapshot ds = dc.getDocument();
                    String id = ds.getId();
                    String code = ds.getString("code");
                    String expiry = ds.getString("expiry");
                    Boolean active = ds.getBoolean("active");
                    long createdAt = ds.getLong("createdAt") == null ? 0L : ds.getLong("createdAt");
                    CouponModel m = new CouponModel(id, code, expiry, active != null && active, createdAt);

                    switch (dc.getType()) {
                        case ADDED:
                            couponsList.add(0, m);
                            modified = true;
                            break;
                        case MODIFIED:
                            replaceCoupon(m);
                            modified = true;
                            break;
                        case REMOVED:
                            removeCouponById(id);
                            modified = true;
                            break;
                    }
                }
                if (modified) {
                    runOnUiThread(() -> {
                        try {
                            couponAdapter.notifyDataSetChanged();
                            if (emptyCoupons != null) emptyCoupons.setVisibility(couponsList.isEmpty() ? View.VISIBLE : View.GONE);
                            updateCounts();
                        } catch (Exception ex) { Log.e(TAG, "UI update error (coupons)", ex); }
                    });
                }
            });
        } catch (Exception ex) {
            Log.e(TAG, "startFirestoreListeners:coupons error", ex);
        }
    }

    private void replaceBanner(BannerModel m) {
        for (int i = 0; i < bannersList.size(); i++) {
            if (bannersList.get(i).id.equals(m.id)) {
                bannersList.set(i, m);
                return;
            }
        }
    }

    private void removeBannerById(String id) {
        for (int i = 0; i < bannersList.size(); i++) {
            if (bannersList.get(i).id.equals(id)) {
                bannersList.remove(i);
                return;
            }
        }
    }

    private void replaceCoupon(CouponModel m) {
        for (int i = 0; i < couponsList.size(); i++) {
            if (couponsList.get(i).id.equals(m.id)) {
                couponsList.set(i, m);
                return;
            }
        }
    }

    private void removeCouponById(String id) {
        for (int i = 0; i < couponsList.size(); i++) {
            if (couponsList.get(i).id.equals(id)) {
                couponsList.remove(i);
                return;
            }
        }
    }

    // ---------- UI mode and counts ----------
    private void showBanners() {
        currentMode = Mode.BANNERS;
        rvBanners.setVisibility(View.VISIBLE);
        if (emptyBanners != null) emptyBanners.setVisibility(bannersList.isEmpty() ? View.VISIBLE : View.GONE);
        rvCoupons.setVisibility(View.GONE);
        if (emptyCoupons != null) emptyCoupons.setVisibility(View.GONE);
        updateCounts();
    }

    private void showCoupons() {
        currentMode = Mode.COUPONS;
        rvCoupons.setVisibility(View.VISIBLE);
        if (emptyCoupons != null) emptyCoupons.setVisibility(couponsList.isEmpty() ? View.VISIBLE : View.GONE);
        rvBanners.setVisibility(View.GONE);
        if (emptyBanners != null) emptyBanners.setVisibility(View.GONE);
        updateCounts();
    }

    private void updateCounts() {
        runOnUiThread(() -> {
            try {
                if (tvTotalCount != null && tvActiveCount != null) {
                    if (currentMode == Mode.BANNERS) {
                        int total = bannersList.size();
                        int active = 0;
                        for (BannerModel b : bannersList) if (b.active) active++;
                        tvTotalCount.setText("Total: " + total);
                        tvActiveCount.setText("Active: " + active);
                    } else {
                        int total = couponsList.size();
                        int active = 0;
                        for (CouponModel c : couponsList) if (c.active) active++;
                        tvTotalCount.setText("Total: " + total);
                        tvActiveCount.setText("Active: " + active);
                    }
                }
            } catch (Exception ex) {
                Log.e(TAG, "updateCounts error", ex);
            }
        });
    }

    // ---------------- Add banner dialog (now populates spinner with categories) ----------------
    private void showAddBannerDialog() {
        final AlertDialog dialog;
        try {
            LayoutInflater inflater = LayoutInflater.from(this);
            View dialogView = inflater.inflate(R.layout.dialog_add_banner, null, false);

            final EditText etTitle = dialogView.findViewById(R.id.etBannerTitle);
            etTitle.setTextColor(Color.BLACK);        // typing text color
            etTitle.setHintTextColor(Color.DKGRAY);   // hint color
            final Spinner spCategory = dialogView.findViewById(R.id.spBannerCategory);
            final ImageView ivPreview = dialogView.findViewById(R.id.ivBannerPreview);
            final ImageButton btnPickImage = dialogView.findViewById(R.id.btnPickImage);

            // keep a reference so loadCategories() can refresh it if categories arrive after dialog opens
            dialogCategorySpinner = spCategory;

            // set class preview so launcher can update
            dialogBannerPreview = ivPreview;

            // show current pending image if any
            if (pendingImageUriForDialog != null && ivPreview != null) {
                try {
                    Glide.with(this).load(pendingImageUriForDialog).centerCrop().into(ivPreview);
                } catch (Exception e) {
                    try { ivPreview.setImageURI(pendingImageUriForDialog); } catch (Exception ignored) {}
                }
            } else if (ivPreview != null) {
                ivPreview.setImageResource(android.R.drawable.ic_menu_report_image);
            }

            if (btnPickImage != null) btnPickImage.setOnClickListener(v -> {
                try { pickImageLauncher.launch("image/*"); } catch (Exception e) { Log.w(TAG, "pickImage launch failed", e); }
            });

            // populate spinner from current cache (if any)
            populateCategorySpinnerIfAvailable(spCategory);

            dialog = new AlertDialog.Builder(this)
                    .setTitle("Add Banner")
                    .setView(dialogView)
                    .setPositiveButton("Save", null)
                    .setNegativeButton("Cancel", (d, w) -> {})
                    .create();

            dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
                @Override
                public void onDismiss(DialogInterface dialogInterface) {
                    dialogBannerPreview = null; // clear reference
                    dialogCategorySpinner = null;
                }
            });

            dialog.setOnShowListener(d -> {
                // get button safely
                final View posBtn = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
                posBtn.setOnClickListener(v -> {
                    String title = etTitle != null && etTitle.getText() != null ? etTitle.getText().toString().trim() : "";
                    // Keep previous behavior: save spinner selected string
                    String category = (spCategory != null && spCategory.getSelectedItem() != null) ? spCategory.getSelectedItem().toString() : "None";

                    if (TextUtils.isEmpty(title)) {
                        if (etTitle != null) etTitle.setError("Enter title");
                        return;
                    }

                    // require network/upload to background thread
                    if (pendingImageUriForDialog != null) {
                        // disable button safely
                        if (posBtn != null) posBtn.setEnabled(false);
                        try {
                            uploadImageUnsignedAndSave(pendingImageUriForDialog, title, category, dialog);
                        } catch (Exception ex) {
                            Log.e(TAG, "uploadImageUnsignedAndSave threw", ex);
                            if (posBtn != null) posBtn.setEnabled(true);
                            Toast.makeText(PromotionActivity.this, "Upload failed: " + ex.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    } else {
                        // Save without image
                        Map<String, Object> doc = new HashMap<>();
                        doc.put("title", title);
                        doc.put("category", category);
                        doc.put("active", true);
                        doc.put("imageUrl", null);
                        doc.put("createdAt", System.currentTimeMillis());
                        bannersRef.add(doc).addOnSuccessListener(ref -> {
                            Toast.makeText(PromotionActivity.this, "Banner added", Toast.LENGTH_SHORT).show();
                            try { dialog.dismiss(); } catch (Exception ignored) {}
                            pendingImageUriForDialog = null;
                        }).addOnFailureListener(e -> {
                            Log.e(TAG, "bannersRef.add failed", e);
                            if (posBtn != null) posBtn.setEnabled(true);
                            Toast.makeText(PromotionActivity.this, "Save failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        });
                    }
                });
            });

            dialog.show();
            applyLightDialogStyling(dialog);

        } catch (Exception ex) {
            Log.e(TAG, "showAddBannerDialog error", ex);
            Toast.makeText(this, "Cannot open Add Banner dialog: " + ex.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    // helper: set spinner adapter from cached categoryNames (must be called on UI thread)
    private void populateCategorySpinnerIfAvailable(Spinner spinner) {
        if (spinner == null) return;
        try {
            ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, new ArrayList<>(categoryNames));
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            spinner.setAdapter(adapter);
            // force light popup background so list items appear on white
            try {
                spinner.setPopupBackgroundResource(android.R.color.white);
            } catch (Exception ignored) {}
        } catch (Exception ex) {
            Log.w(TAG, "populateCategorySpinnerIfAvailable failed", ex);
        }
    }

    // Upload via unsigned Cloudinary using HttpURLConnection (multipart/form-data)
    private void uploadImageUnsignedAndSave(Uri imageUri, String title, String category, AlertDialog dialog) {
        bg.execute(() -> {
            try {
                InputStream is = getContentResolver().openInputStream(imageUri);
                if (is == null) throw new IOException("Unable to open image");
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int read;
                while ((read = is.read(buffer)) != -1) bos.write(buffer, 0, read);
                is.close();
                byte[] imageBytes = bos.toByteArray();

                String boundary = "----ValuemartBoundary" + System.currentTimeMillis();
                URL url = new URL(CLOUDINARY_UPLOAD_URL);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setDoOutput(true);
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(30000);
                conn.setReadTimeout(30000);
                conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);

                DataOutputStream out = new DataOutputStream(new BufferedOutputStream(conn.getOutputStream()));
                writeFormField(out, boundary, "upload_preset", CLOUDINARY_UPLOAD_PRESET);
                writeFileField(out, boundary, "file", "banner.jpg", "image/jpeg", imageBytes);
                out.writeBytes("--" + boundary + "--\r\n");
                out.flush();
                out.close();

                int respCode = conn.getResponseCode();
                InputStream respStream = (respCode >= 200 && respCode < 400) ? conn.getInputStream() : conn.getErrorStream();
                ByteArrayOutputStream respBos = new ByteArrayOutputStream();
                BufferedInputStream bis = new BufferedInputStream(respStream);
                int r;
                while ((r = bis.read(buffer)) != -1) respBos.write(buffer, 0, r);
                bis.close();
                String resp = new String(respBos.toByteArray());
                conn.disconnect();

                if (respCode < 200 || respCode >= 300) {
                    final String msg = "Upload failed: " + respCode + " - " + resp;
                    runOnUiThread(() -> {
                        Toast.makeText(PromotionActivity.this, msg, Toast.LENGTH_LONG).show();
                        try {
                            if (dialog != null && dialog.getButton(AlertDialog.BUTTON_POSITIVE) != null)
                                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                        } catch (Exception ignored) {}
                    });
                    return;
                }

                String secureUrl = null;
                try {
                    JSONObject json = new JSONObject(resp);
                    secureUrl = json.optString("secure_url", null);
                } catch (JSONException je) {
                    Log.e(TAG, "Cloudinary parse error", je);
                }

                final String imageUrl = secureUrl;
                runOnUiThread(() -> {
                    if (imageUrl == null) {
                        Toast.makeText(PromotionActivity.this, "Upload success but no URL returned", Toast.LENGTH_LONG).show();
                        try {
                            if (dialog != null && dialog.getButton(AlertDialog.BUTTON_POSITIVE) != null)
                                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                        } catch (Exception ignored) {}
                    } else {
                        Map<String, Object> doc = new HashMap<>();
                        doc.put("title", title);
                        doc.put("category", category);
                        doc.put("active", true);
                        doc.put("imageUrl", imageUrl);
                        doc.put("createdAt", System.currentTimeMillis());
                        bannersRef.add(doc).addOnSuccessListener(ref -> {
                            Toast.makeText(PromotionActivity.this, "Banner uploaded & saved", Toast.LENGTH_SHORT).show();
                            pendingImageUriForDialog = null;
                            try { if (dialog != null) dialog.dismiss(); } catch (Exception ignored) {}
                        }).addOnFailureListener(e -> {
                            Log.e(TAG, "Saving banner doc failed", e);
                            try {
                                if (dialog != null && dialog.getButton(AlertDialog.BUTTON_POSITIVE) != null)
                                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                            } catch (Exception ignored) {}
                            Toast.makeText(PromotionActivity.this, "Save failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        });
                    }
                });

            } catch (Exception ex) {
                Log.e(TAG, "Upload error", ex);
                runOnUiThread(() -> {
                    Toast.makeText(PromotionActivity.this, "Upload failed: " + ex.getMessage(), Toast.LENGTH_LONG).show();
                    try {
                        if (dialog != null && dialog.getButton(AlertDialog.BUTTON_POSITIVE) != null)
                            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                    } catch (Exception ignored) {}
                });
            }
        });
    }

    private static void writeFormField(DataOutputStream out, String boundary, String name, String value) throws IOException {
        out.writeBytes("--" + boundary + "\r\n");
        out.writeBytes("Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n");
        out.writeBytes(value + "\r\n");
    }

    private static void writeFileField(DataOutputStream out, String boundary, String fieldName, String filename, String contentType, byte[] data) throws IOException {
        out.writeBytes("--" + boundary + "\r\n");
        out.writeBytes("Content-Disposition: form-data; name=\"" + fieldName + "\"; filename=\"" + filename + "\"\r\n");
        out.writeBytes("Content-Type: " + contentType + "\r\n\r\n");
        out.write(data);
        out.writeBytes("\r\n");
    }

    // ---------------- Add coupon dialog (same safe pattern) ----------------
    private void showAddCouponDialog() {
        try {
            LayoutInflater inflater = LayoutInflater.from(this);
            View dialogView = inflater.inflate(R.layout.dialog_add_coupon, null, false);

            final EditText etCode = dialogView.findViewById(R.id.etCouponCode);
            etCode.setTextColor(Color.BLACK);
            etCode.setHintTextColor(Color.DKGRAY);
            final TextView tvExpiry = dialogView.findViewById(R.id.tvCouponExpiry);
            final ImageButton btnPickDate = dialogView.findViewById(R.id.btnPickExpiry);

            final Calendar selected = Calendar.getInstance();
            final SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault());

            if (btnPickDate != null) btnPickDate.setOnClickListener(v -> {
                DatePickerDialog dp = new DatePickerDialog(PromotionActivity.this,
                        (view, year, month, dayOfMonth) -> {
                            selected.set(year, month, dayOfMonth);
                            if (tvExpiry != null) tvExpiry.setText(sdf.format(selected.getTime()));
                        }, selected.get(Calendar.YEAR), selected.get(Calendar.MONTH), selected.get(Calendar.DAY_OF_MONTH));
                dp.show();
            });

            final AlertDialog dialog = new AlertDialog.Builder(this)
                    .setTitle("Add Coupon")
                    .setView(dialogView)
                    .setPositiveButton("Save", null)
                    .setNegativeButton("Cancel", null)
                    .create();

            dialog.setOnShowListener(d -> {
                final View posBtn = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
                posBtn.setOnClickListener(v -> {
                    String code = etCode != null && etCode.getText() != null ? etCode.getText().toString().trim() : "";
                    String expiry = tvExpiry != null ? tvExpiry.getText().toString().trim() : null;
                    if (TextUtils.isEmpty(code)) {
                        if (etCode != null) etCode.setError("Enter coupon code");
                        return;
                    }
                    Map<String, Object> doc = new HashMap<>();
                    doc.put("code", code);
                    doc.put("expiry", TextUtils.isEmpty(expiry) ? null : expiry);
                    doc.put("active", true);
                    doc.put("createdAt", System.currentTimeMillis());
                    couponsRef.add(doc).addOnSuccessListener(ref -> {
                        Toast.makeText(PromotionActivity.this, "Coupon created", Toast.LENGTH_SHORT).show();
                        dialog.dismiss();
                    }).addOnFailureListener(e -> {
                        Log.e(TAG, "coupon save failed", e);
                        Toast.makeText(PromotionActivity.this, "Failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    });
                });
            });

            dialog.show();
            applyLightDialogStyling(dialog);
        } catch (Exception ex) {
            Log.e(TAG, "showAddCouponDialog error", ex);
            Toast.makeText(this, "Cannot open Add Coupon dialog: " + ex.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    // ----------------- Categories loader (read-only display cache) -----------------
    private void loadCategories() {
        try {
            db.collection("categories").get()
                    .addOnSuccessListener(querySnapshot -> {
                        if (querySnapshot == null) return;

                        // refresh lists
                        categoryIds.clear();
                        categoryNames.clear();
                        categoriesMap.clear();

                        for (DocumentSnapshot ds : querySnapshot.getDocuments()) {
                            if (ds == null) continue;
                            String id = ds.getId();
                            // try common name fields
                            String name = ds.getString("name");
                            if (name == null) name = ds.getString("title");
                            if (name == null) name = ds.getString("label");
                            if (name == null) name = id; // fallback
                            categoriesMap.put(id, name);
                            categoryIds.add(id);
                            categoryNames.add(name);
                        }
                        // refresh UI so existing banners show resolved names
                        runOnUiThread(() -> {
                            try {
                                bannerAdapter.notifyDataSetChanged();
                                // if dialog spinner is open, populate it with fresh data
                                if (dialogCategorySpinner != null) {
                                    populateCategorySpinnerIfAvailable(dialogCategorySpinner);
                                }
                            } catch (Exception ignored) {}
                        });
                    })
                    .addOnFailureListener(e -> Log.w(TAG, "loadCategories failed", e));
        } catch (Exception ex) {
            Log.w(TAG, "loadCategories error", ex);
        }
    }

    // ---------------- Models & Adapters (same as before, with category lookup) ----------------
    static class BannerModel {
        final String id;
        final String imageUrl;
        final String title;
        final String category;
        final boolean active;
        final long createdAt;

        BannerModel(String id, String imageUrl, String title, String category, boolean active, long createdAt) {
            this.id = id;
            this.imageUrl = imageUrl;
            this.title = title;
            this.category = category;
            this.active = active;
            this.createdAt = createdAt;
        }
    }

    static class CouponModel {
        final String id;
        final String code;
        final String expiry;
        final boolean active;
        final long createdAt;

        CouponModel(String id, String code, String expiry, boolean active, long createdAt) {
            this.id = id;
            this.code = code;
            this.expiry = expiry;
            this.active = active;
            this.createdAt = createdAt;
        }
    }

    private class BannerAdapter extends RecyclerView.Adapter<BannerAdapter.VH> {
        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull android.view.ViewGroup parent, int viewType) {
            // Inflate the actual item layout used in XML preview / runtime
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_promotion_card, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            BannerModel b = bannersList.get(position);

            if (holder.tvTitle != null) holder.tvTitle.setText(b.title != null ? b.title : "");
            else Log.w(TAG, "onBindViewHolder: tvBannerTitle is null at pos=" + position);

            // show stored category name via categoriesMap if available
            if (holder.tvCreated != null) {
                String displayCategory = "None";
                if (b.category != null) {
                    String mapped = categoriesMap.get(b.category);
                    if (mapped != null) displayCategory = mapped;
                    else displayCategory = b.category; // fallback
                }
                holder.tvCreated.setText(displayCategory);
            } else {
                Log.w(TAG, "onBindViewHolder: tvBannerCreated is null at pos=" + position);
            }

            // 🔥 UPDATED SWITCH SECTION (only this part changed)
            if (holder.switchActive != null) {
                holder.switchActive.setOnCheckedChangeListener(null);

                // set state + label
                holder.switchActive.setChecked(b.active);
                holder.switchActive.setText(b.active ? "Active" : "Inactive");
                holder.switchActive.setShowText(true);

                holder.switchActive.setOnCheckedChangeListener((buttonView, isChecked) -> {
                    int pos = holder.getAdapterPosition();
                    if (pos == RecyclerView.NO_POSITION) return;

                    BannerModel bm = bannersList.get(pos);

                    // update text instantly
                    holder.switchActive.setText(isChecked ? "Active" : "Inactive");

                    Map<String, Object> update = new HashMap<>();
                    update.put("active", isChecked);
                    bannersRef.document(bm.id).update(update)
                            .addOnFailureListener(e -> Log.w(TAG, "update active failed", e));
                });
            } else {
                Log.w(TAG, "onBindViewHolder: switchBannerActive is null at pos=" + position);
            }
            // 🔥 END UPDATED SWITCH SECTION

            if (holder.img != null) {
                if (!TextUtils.isEmpty(b.imageUrl)) {
                    try {
                        Glide.with(holder.img.getContext())
                                .load(b.imageUrl)
                                .centerCrop()
                                .placeholder(android.R.drawable.ic_menu_report_image)
                                .into(holder.img);
                    } catch (Exception ex) {
                        Log.w(TAG, "Glide load failed for pos=" + position, ex);
                        holder.img.setImageResource(android.R.drawable.ic_menu_report_image);
                    }
                } else {
                    holder.img.setImageResource(android.R.drawable.ic_menu_report_image);
                }
            } else {
                Log.w(TAG, "onBindViewHolder: imgBanner is null at pos=" + position);
            }

            if (holder.btnDelete != null) {
                holder.btnDelete.setOnClickListener(v -> {
                    int pos = holder.getAdapterPosition();
                    if (pos == RecyclerView.NO_POSITION) return;
                    BannerModel bm = bannersList.get(pos);
                    bannersRef.document(bm.id).delete().addOnSuccessListener(aVoid -> {
                        Toast.makeText(PromotionActivity.this, "Banner deleted", Toast.LENGTH_SHORT).show();
                    }).addOnFailureListener(e -> {
                        Log.e(TAG, "banner delete failed", e);
                        Toast.makeText(PromotionActivity.this, "Delete failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    });
                });
            } else {
                Log.w(TAG, "onBindViewHolder: btnDeleteBanner is null at pos=" + position);
            }
        }

        @Override
        public int getItemCount() { return bannersList.size(); }

        class VH extends RecyclerView.ViewHolder {
            ImageView img;
            TextView tvTitle, tvCreated;
            ImageButton btnDelete;
            Switch switchActive;

            VH(@NonNull View itemView) {
                super(itemView);
                img = itemView.findViewById(R.id.imgBanner);
                tvTitle = itemView.findViewById(R.id.tvBannerTitle);
                tvCreated = itemView.findViewById(R.id.tvBannerCreated);
                btnDelete = itemView.findViewById(R.id.btnDeleteBanner);
                switchActive = itemView.findViewById(R.id.switchBannerActive);

                if (img == null) Log.e(TAG, "VH: imgBanner NOT FOUND in item_promotion_card layout");
                if (tvTitle == null) Log.e(TAG, "VH: tvBannerTitle NOT FOUND in item_promotion_card layout");
                if (tvCreated == null) Log.e(TAG, "VH: tvBannerCreated NOT FOUND in item_promotion_card layout");
                if (btnDelete == null) Log.e(TAG, "VH: btnDeleteBanner NOT FOUND in item_promotion_card layout");
                if (switchActive == null) Log.e(TAG, "VH: switchBannerActive NOT FOUND in item_promotion_card layout");
            }
        }
    }

    private class CouponAdapter extends RecyclerView.Adapter<CouponAdapter.VH> {
        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull android.view.ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_coupon_manage, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            CouponModel c = couponsList.get(position);

            holder.tvCode.setText(c.code != null ? c.code : "");
            holder.tvDesc.setText(c.expiry != null ? "Expires: " + c.expiry : "No expiry");

            // 🔥 UPDATED SWITCH SECTION
            holder.switchActive.setOnCheckedChangeListener(null);

            // set state + label
            holder.switchActive.setChecked(c.active);
            holder.switchActive.setText(c.active ? "Active" : "Inactive");
            holder.switchActive.setShowText(true);

            holder.switchActive.setOnCheckedChangeListener((buttonView, isChecked) -> {
                int pos = holder.getAdapterPosition();
                if (pos == RecyclerView.NO_POSITION) return;

                CouponModel cm = couponsList.get(pos);

                // update text immediately
                holder.switchActive.setText(isChecked ? "Active" : "Inactive");

                Map<String, Object> update = new HashMap<>();
                update.put("active", isChecked);
                couponsRef.document(cm.id).update(update)
                        .addOnFailureListener(e -> Log.w(TAG, "coupon active update failed", e));
            });
            // 🔥 END UPDATED SWITCH SECTION

            holder.btnDelete.setOnClickListener(v -> {
                int pos = holder.getAdapterPosition();
                if (pos == RecyclerView.NO_POSITION) return;
                CouponModel cm = couponsList.get(pos);
                couponsRef.document(cm.id).delete().addOnSuccessListener(aVoid -> {
                    Toast.makeText(PromotionActivity.this, "Coupon deleted", Toast.LENGTH_SHORT).show();
                }).addOnFailureListener(e -> {
                    Log.e(TAG, "coupon delete failed", e);
                    Toast.makeText(PromotionActivity.this, "Delete failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            });
        }

        @Override
        public int getItemCount() { return couponsList.size(); }

        class VH extends RecyclerView.ViewHolder {
            TextView tvCode, tvDesc;
            ImageButton btnDelete;
            Switch switchActive;

            VH(@NonNull View itemView) {
                super(itemView);
                tvCode = itemView.findViewById(R.id.tvCouponCode);
                tvDesc = itemView.findViewById(R.id.tvCouponDesc);
                btnDelete = itemView.findViewById(R.id.btnDeleteCoupon);
                switchActive = itemView.findViewById(R.id.switchCouponActive);
            }
        }
    }

    // apply immediate light styling to an AlertDialog's window and title (non-invasive)
    private void applyLightDialogStyling(AlertDialog dialog) {
        try {
            // must be called after dialog.show()
            Window w = dialog.getWindow();
            if (w != null) {
                // white background
                w.setBackgroundDrawable(new ColorDrawable(Color.WHITE));
            }

            // attempt to force the title text color to black (android's internal id)
            int titleId = getResources().getIdentifier("alertTitle", "id", "android");
            if (titleId != 0) {
                TextView tv = dialog.findViewById(titleId);
                if (tv != null) tv.setTextColor(Color.BLACK);
            }

            // optionally make message text dark as well (if you use a TextView with id "message")
            int messageId = getResources().getIdentifier("message", "id", "android");
            if (messageId != 0) {
                TextView msg = dialog.findViewById(messageId);
                if (msg != null) msg.setTextColor(Color.DKGRAY);
            }

            // ensure any Spinner set to use white popup (if present in dialog view)
            // note: you still call spinner.setPopupBackgroundResource(android.R.color.white) where you set up spinner
        } catch (Exception ex) {
            Log.w(TAG, "applyLightDialogStyling failed", ex);
        }
    }

}
