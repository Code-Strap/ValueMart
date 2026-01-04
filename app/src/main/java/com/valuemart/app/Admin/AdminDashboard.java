package com.valuemart.app.Admin;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.card.MaterialCardView;
import com.valuemart.app.Admin.Products.ProductsActivity;
import com.valuemart.app.R;

public class AdminDashboard extends AppCompatActivity {

    MaterialCardView boxAddProduct, boxPromotions;
    ImageView ivAdmin;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_admin_dashboard);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);

        boxAddProduct = findViewById(R.id.boxAddProduct);
        boxPromotions = findViewById(R.id.boxPromotions);
         ivAdmin = findViewById(R.id.ivAdmin);

        //Move to UserDashboard on Long Press
        hiddenHome();

        gotoAdd_Products();
        gotoAdd_Promotions();
    }

    private void gotoAdd_Products() {
        boxAddProduct.setOnClickListener(v -> {
            Intent intent = new Intent(AdminDashboard.this, ProductsActivity.class);
            startActivity(intent);
        });
    }
    private void gotoAdd_Promotions() {
        boxPromotions.setOnClickListener(v -> {
            Intent intent = new Intent(AdminDashboard.this, PromotionActivity.class);
            startActivity(intent);
        });
    }

    private void hiddenHome() {
        ivAdmin.setOnLongClickListener(v -> {
            Intent intent = new Intent(AdminDashboard.this, com.valuemart.app.Users.HomeActivity.class);
            startActivity(intent);
            return true;  // true = event consumed
        });
    }
}
