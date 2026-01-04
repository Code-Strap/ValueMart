package com.valuemart.app.Utils.Products;

public class CartItem {

    public String productId;
    public String name;
    public String image;
    public double price;

    public int qty;
    public boolean inStock;
    public int maxQty;

    public CartItem() {}

    public CartItem(String productId, String name, String image, double price, int qty, boolean inStock, int maxQty) {
        this.productId = productId;
        this.name = name;
        this.image = image;
        this.price = price;
        this.qty = qty;
        this.inStock = inStock;
        this.maxQty = maxQty;
    }
}
