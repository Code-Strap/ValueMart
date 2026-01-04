package com.valuemart.app.Utils;

import android.app.ProgressDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Patterns;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.AuthResult;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.valuemart.app.R;

import java.util.HashMap;
import java.util.Map;

public class SignupActivity extends AppCompatActivity {

    private TextInputEditText etFullName, etEmail, etPassword, etConfirm;
    private MaterialButton btnSignup;
    private TextView tvLogin;

    private FirebaseAuth mAuth;
    private FirebaseFirestore firestore;
    private ProgressDialog progressDialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_signup); // ensure this matches your layout filename
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);


        // EditTexts (these IDs exist in your XML)
        etFullName = findViewById(R.id.etFullName);
        etEmail = findViewById(R.id.etEmail);
        etPassword = findViewById(R.id.etPassword);
        etConfirm = findViewById(R.id.etConfirmPassword);

        btnSignup = findViewById(R.id.btnSignup);
        tvLogin = findViewById(R.id.tvLogin);

        mAuth = FirebaseAuth.getInstance();
        firestore = FirebaseFirestore.getInstance();

        progressDialog = new ProgressDialog(this);
        progressDialog.setCancelable(false);
        progressDialog.setMessage("Creating account...");

        btnSignup.setOnClickListener(v -> {
            clearErrors();
            attemptSignup();
        });

        tvLogin.setOnClickListener(v -> {
            // go to login screen
            startActivity(new Intent(SignupActivity.this, com.valuemart.app.Utils.LoginActivity.class));
            finish();
        });
    }

    private void clearErrors() {
        etFullName.setError(null);
        etEmail.setError(null);
        etPassword.setError(null);
        etConfirm.setError(null);
    }

    private void attemptSignup() {
        String fullName = etFullName.getText() == null ? "" : etFullName.getText().toString().trim();
        String email = etEmail.getText() == null ? "" : etEmail.getText().toString().trim();
        String password = etPassword.getText() == null ? "" : etPassword.getText().toString();
        String confirm = etConfirm.getText() == null ? "" : etConfirm.getText().toString();

        // validation using EditText errors (safe with your XML)
        if (TextUtils.isEmpty(fullName)) {
            etFullName.setError("Enter full name");
            etFullName.requestFocus();
            return;
        }

        if (!isValidEmail(email)) {
            etEmail.setError("Enter a valid email");
            etEmail.requestFocus();
            return;
        }

        if (TextUtils.isEmpty(password) || password.length() < 6) {
            etPassword.setError("Password must be at least 6 characters");
            etPassword.requestFocus();
            return;
        }

        if (!password.equals(confirm)) {
            etConfirm.setError("Passwords do not match");
            etConfirm.requestFocus();
            return;
        }

        // create account
        progressDialog.show();
        btnSignup.setEnabled(false);

        mAuth.createUserWithEmailAndPassword(email, password)
                .addOnCompleteListener(SignupActivity.this, new OnCompleteListener<AuthResult>() {
                    @Override
                    public void onComplete(@NonNull Task<AuthResult> task) {
                        btnSignup.setEnabled(true);
                        if (!task.isSuccessful()) {
                            progressDialog.dismiss();
                            String err = task.getException() != null ? task.getException().getMessage() : "Signup failed";
                            Toast.makeText(SignupActivity.this, "Signup failed: " + err, Toast.LENGTH_LONG).show();
                            return;
                        }

                        // success -> save profile
                        if (mAuth.getCurrentUser() != null) {
                            String uid = mAuth.getCurrentUser().getUid();
                            saveUserToFirestore(uid, fullName, email);
                        } else {
                            progressDialog.dismiss();
                            Toast.makeText(SignupActivity.this, "Signup succeeded but user not available. Try login.", Toast.LENGTH_LONG).show();
                        }
                    }
                });
    }

    private void saveUserToFirestore(String uid, String fullName, String email) {
        progressDialog.setMessage("Saving profile...");
        progressDialog.show();

        Map<String, Object> user = new HashMap<>();
        user.put("fullName", fullName);
        user.put("email", email);
        user.put("role", "user"); // default
        user.put("createdAt", FieldValue.serverTimestamp());

        firestore.collection("users")
                .document(uid)
                .set(user)
                .addOnCompleteListener(task -> {
                    progressDialog.dismiss();
                    if (task.isSuccessful()) {
                        Toast.makeText(SignupActivity.this, "Account created. Please login.", Toast.LENGTH_LONG).show();

                        // navigate to Login screen
                        startActivity(new Intent(SignupActivity.this, com.valuemart.app.Utils.LoginActivity.class));
                        finish();

                    } else {
                        String err = task.getException() != null ? task.getException().getMessage() : "Failed to save profile";
                        Toast.makeText(SignupActivity.this, "Error: " + err, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private boolean isValidEmail(CharSequence target) {
        return !TextUtils.isEmpty(target) && Patterns.EMAIL_ADDRESS.matcher(target).matches();
    }
}
