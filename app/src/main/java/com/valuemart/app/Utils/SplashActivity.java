package com.valuemart.app.Utils;

import android.animation.Animator;
import android.animation.AnimatorInflater;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.valuemart.app.R;

import de.hdodenhof.circleimageview.CircleImageView;

public class SplashActivity extends AppCompatActivity {

    private static final long SHIMMER_DURATION = 420L;
    private static final long TAGLINE_DELAY = 120L;
    private static final long NAV_DELAY_AFTER_SHIMMER = 150L;

    private FirebaseAuth mAuth;
    private FirebaseFirestore firestore;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_splash);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);

        // Firebase
        mAuth = FirebaseAuth.getInstance();
        firestore = FirebaseFirestore.getInstance();

        // Apply insets padding so content doesn't overlap status/nav bars
        View root = findViewById(R.id.splashRoot);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        final CircleImageView imgLogo = findViewById(R.id.ivLogo);
        final TextView tvAppName = findViewById(R.id.tvTagline);
        final View shimmerView = findViewById(R.id.shimmerView); // optional - may be null or gone in layout

        // Load animator sets from res/animator
        Animator logoAnimator = AnimatorInflater.loadAnimator(this, R.animator.logo_scale_fade);
        Animator taglineAnimator = AnimatorInflater.loadAnimator(this, R.animator.tagline_slide_up);

        if (logoAnimator instanceof AnimatorSet) {
            ((AnimatorSet) logoAnimator).setTarget(imgLogo);
        } else {
            logoAnimator.setTarget(imgLogo);
        }

        if (taglineAnimator instanceof AnimatorSet) {
            ((AnimatorSet) taglineAnimator).setTarget(tvAppName);
        } else {
            taglineAnimator.setTarget(tvAppName);
        }

        // Sequence: start logo -> on end start tagline -> on end show shimmer (optional) -> navigate (with role check)
        logoAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                // Small delay before tagline
                tvAppName.postDelayed(taglineAnimator::start, TAGLINE_DELAY);
            }
        });

        taglineAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                // If shimmerView exists and is in layout, animate it; otherwise navigate after tiny delay
                if (shimmerView != null && shimmerView.getVisibility() != View.GONE) {
                    shimmerView.setVisibility(View.VISIBLE);
                    shimmerView.setAlpha(0f);
                    shimmerView.setTranslationX(-60f);
                    shimmerView.animate()
                            .alpha(1f)
                            .translationX(60f)
                            .setDuration(SHIMMER_DURATION)
                            .withEndAction(() -> {
                                // small delay after shimmer before navigating
                                new Handler(Looper.getMainLooper()).postDelayed(() -> checkAuthAndNavigate(), NAV_DELAY_AFTER_SHIMMER);
                            }).start();
                } else {
                    // No shimmer, just navigate shortly
                    new Handler(Looper.getMainLooper()).postDelayed(() -> checkAuthAndNavigate(), 200);
                }
            }
        });

        // Kick off the first animation
        logoAnimator.start();
    }

    /**
     * Check Firebase Auth and Firestore role to decide destination activity.
     */
    private void checkAuthAndNavigate() {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) {
            // Not signed in -> go to login
            navigateTo(LoginActivity.class);
            return;
        }

        final String uid = currentUser.getUid();

        // Read user's role from Firestore
        firestore.collection("users").document(uid).get()
                .addOnSuccessListener((DocumentSnapshot doc) -> {
                    if (doc != null && doc.exists()) {
                        String role = doc.getString("role");
                        if ("admin".equalsIgnoreCase(role)) {
                            navigateTo(com.valuemart.app.Admin.AdminDashboard.class);
                        } else {
                            navigateTo(com.valuemart.app.Users.HomeActivity.class);
                        }
                    } else {
                        // No user doc found — fallback to normal user Home
                        navigateTo(com.valuemart.app.Users.HomeActivity.class);
                    }
                })
                .addOnFailureListener(e -> {
                    // In case of error reading Firestore, fallback to Login to be safe
                    // (you can change to HomeActivity if you prefer)
                    navigateTo(LoginActivity.class);
                });
    }

    /**
     * Helper to launch an activity and finish splash with a smooth crossfade.
     */
    private void navigateTo(Class<?> dest) {
        Intent intent = new Intent(SplashActivity.this, dest);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }
}
