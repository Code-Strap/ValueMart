package com.valuemart.app.Admin.Products;

import android.app.Activity;
import android.app.ProgressDialog;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.cloudinary.android.MediaManager;
import com.cloudinary.android.callback.ErrorInfo;
import com.cloudinary.android.callback.UploadCallback;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.firestore.FirebaseFirestore;
import com.valuemart.app.R;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashMap;

public class Add_Category_Dialog extends android.app.Dialog {

    public interface CategorySavedListener {
        /** Called after category is saved in Firestore */
        void onCategorySaved();
    }

    private Uri pickedUri;
    private final CategorySavedListener savedListener;

    public Add_Category_Dialog(@NonNull Context context, CategorySavedListener listener) {
        super(context);
        this.savedListener = listener;

        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setContentView(R.layout.add_category_dialog);

        if (getWindow() != null) {
            getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.WRAP_CONTENT);
            getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        setCancelable(true);

        ImageView imgCategory = findViewById(R.id.imgCategory);
        final TextInputEditText etCategoryName = findViewById(R.id.etCategoryName);
        MaterialButton btnSave = findViewById(R.id.btnSaveCategory);
        MaterialButton btnCancel = findViewById(R.id.btnCancelCategory);

        // Clicking image in dialog should instruct the Activity to open the picker.
        // But to keep the dialog self-contained we only show the picked image via handlePickedImage().
        imgCategory.setOnClickListener(v -> {
            // Prefer that Activity opens the picker. Show message so admin knows.
            // If developer wants to open picker from dialog directly, pass ActivityResultLauncher into dialog (optional).
            Toast.makeText(getContext(), "Tap 'Choose Image' in the Activity (or open category dialog from Activity to pick).", Toast.LENGTH_SHORT).show();
        });

        btnCancel.setOnClickListener(v -> {
            try { dismiss(); } catch (Exception ignored) {}
        });

        btnSave.setOnClickListener(v -> {
            String name = etCategoryName.getText() == null ? "" : etCategoryName.getText().toString().trim();
            if (name.isEmpty()) {
                Toast.makeText(getContext(), "Enter category name", Toast.LENGTH_SHORT).show();
                return;
            }
            if (pickedUri == null) {
                Toast.makeText(getContext(), "Select category image first", Toast.LENGTH_SHORT).show();
                return;
            }

            final ProgressDialog progress = new ProgressDialog(getContext());
            progress.setMessage("Uploading category image...");
            progress.setCancelable(false);
            progress.show();

            // copy and upload in background
            new Thread(() -> {
                File tmp = null;
                try {
                    tmp = copyUriToFile(getContext(), pickedUri);
                } catch (Exception e) {
                    e.printStackTrace();
                    File finalTmp = tmp;
                    ((Activity) getContext()).runOnUiThread(() -> {
                        progress.dismiss();
                        Toast.makeText(getContext(), "Failed to read image: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        if (finalTmp != null && finalTmp.exists()) finalTmp.delete();
                    });
                    return;
                }

                File finalTmpFile = tmp;
                // upload to Cloudinary using CATEGORY_PRESET (unsigned)
                MediaManager.get().upload(finalTmpFile.getAbsolutePath())
                        .unsigned("CATEGORY_PRESET")
                        .callback(new UploadCallback() {
                            @Override public void onStart(String requestId) {}
                            @Override public void onProgress(String requestId, long bytes, long totalBytes) {}

                            @Override
                            public void onSuccess(String requestId, java.util.Map resultData) {
                                String imageUrl = "";
                                if (resultData != null && resultData.get("secure_url") != null) {
                                    imageUrl = resultData.get("secure_url").toString();
                                }

                                HashMap<String, Object> map = new HashMap<>();
                                map.put("name", name);
                                map.put("imageUrl", imageUrl);
                                map.put("createdAt", System.currentTimeMillis());

                                FirebaseFirestore.getInstance()
                                        .collection("categories")
                                        .add(map)
                                        .addOnSuccessListener(docRef -> {
                                            ((Activity) getContext()).runOnUiThread(() -> {
                                                progress.dismiss();
                                                Toast.makeText(getContext(), "Category saved", Toast.LENGTH_SHORT).show();
                                                try { dismiss(); } catch (Exception ignored) {}
                                                try { if (savedListener != null) savedListener.onCategorySaved(); } catch (Exception ignored) {}
                                            });
                                            try { if (finalTmpFile.exists()) finalTmpFile.delete(); } catch (Exception ignored) {}
                                        })
                                        .addOnFailureListener(e -> {
                                            ((Activity) getContext()).runOnUiThread(() -> {
                                                progress.dismiss();
                                                Toast.makeText(getContext(), "Failed to save category: " + e.getMessage(), Toast.LENGTH_LONG).show();
                                            });
                                            try { if (finalTmpFile.exists()) finalTmpFile.delete(); } catch (Exception ignored) {}
                                        });
                            }

                            @Override
                            public void onError(String requestId, ErrorInfo error) {
                                ((Activity) getContext()).runOnUiThread(() -> {
                                    progress.dismiss();
                                    String msg = "Upload failed: " + error.getDescription();
                                    Toast.makeText(getContext(), msg, Toast.LENGTH_LONG).show();
                                });
                                try { if (finalTmpFile.exists()) finalTmpFile.delete(); } catch (Exception ignored) {}
                            }

                            @Override public void onReschedule(String requestId, ErrorInfo error) {}
                        }).dispatch();
            }).start();
        });
    }

    /** Called by Activity when an image Uri has been picked */
    public void handlePickedImage(Uri uri) {
        this.pickedUri = uri;
        try {
            ImageView img = findViewById(R.id.imgCategory);
            if (img != null && uri != null) img.setImageURI(uri);
        } catch (Exception ignored) {}
    }

    // copy content:// uri -> temporary file
    private File copyUriToFile(Context ctx, Uri uri) throws Exception {
        String fileName = "cat_" + System.currentTimeMillis() + ".jpg";
        Cursor returnCursor = null;
        try {
            returnCursor = ctx.getContentResolver().query(uri, null, null, null, null);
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

        File tmp = new File(ctx.getCacheDir(), fileName);
        try (InputStream in = ctx.getContentResolver().openInputStream(uri);
             OutputStream out = new FileOutputStream(tmp)) {

            if (in == null) throw new Exception("Unable to open input stream");
            byte[] buf = new byte[8 * 1024];
            int len;
            while ((len = in.read(buf)) != -1) out.write(buf, 0, len);
            out.flush();
        }
        return tmp;
    }
}
