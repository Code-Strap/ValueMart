package com.valuemart.app.Utils.Products;

public class Product {
    private String id;
    private String name;
    private String image;
    private double price;
    private double mrp;
    private String categoryId;
    private String categoryName;
    private int quantity = 0;


    public Product() {
    }

    public Product(String id, String name, String image, double price, double mrp, String categoryId) {
        this.id = id;
        this.name = name;
        this.image = image;
        this.price = price;
        this.mrp = mrp;
        this.categoryId = categoryId;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getImage() {
        return image;
    }

    public double getPrice() {
        return price;
    }

    public double getMrp() {
        return mrp;
    }
    public int getQuantity() {
        return quantity;
    }

    public void setQuantity(int quantity) {
        this.quantity = quantity;
    }

    public String getCategoryId() {
        return categoryId;
    }

    public String getCategoryName() {
        return categoryName;
    }
}

