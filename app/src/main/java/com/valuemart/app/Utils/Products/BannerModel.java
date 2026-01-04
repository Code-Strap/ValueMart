package com.valuemart.app.Utils.Products;

public class BannerModel {

    private String id;
    private String imageUrl;
    private String title;
    private String category; // new

    public BannerModel() {
        // Firestore requires empty constructor
    }

    public BannerModel(String id, String imageUrl, String title) {
        this.id = id;
        this.imageUrl = imageUrl;
        this.title = title;
        this.category = null;
    }

    // new constructor with category
    public BannerModel(String id, String imageUrl, String title, String category) {
        this.id = id;
        this.imageUrl = imageUrl;
        this.title = title;
        this.category = category;
    }

    public String getId() {
        return id;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public String getTitle() {
        return title;
    }

    public String getCategory() { return category; }

    public void setId(String id) {
        this.id = id;
    }

    public void setImageUrl(String imageUrl) {
        this.imageUrl = imageUrl;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public void setCategory(String category) { this.category = category; }
}
