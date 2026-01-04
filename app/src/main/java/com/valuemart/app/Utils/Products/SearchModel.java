package com.valuemart.app.Utils.Products;

public class SearchModel {
    private String id;
    private String name;
    private String description;
    private String imageUrl;
    private Double price;   // boxed type — can be null
    private Double mrp;     // boxed
    private Double discountPercent; // boxed
    private String category;
    private Long popularity; // boxed

    public SearchModel() {}

    // Getters & setters
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }

    public Double getPrice() { return price; }
    public void setPrice(Double price) { this.price = price; }

    public Double getMrp() { return mrp; }
    public void setMrp(Double mrp) { this.mrp = mrp; }

    public Double getDiscountPercent() { return discountPercent; }
    public void setDiscountPercent(Double discountPercent) { this.discountPercent = discountPercent; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public Long getPopularity() { return popularity; }
    public void setPopularity(Long popularity) { this.popularity = popularity; }

    // helpers
    public double getSavings() {
        if (mrp != null && price != null && mrp > price) return mrp - price;
        return 0;
    }

    public double getCalculatedDiscountPercent() {
        if (mrp != null && price != null && mrp > price) {
            double diff = mrp - price;
            return (diff / mrp) * 100.0;
        }
        return 0;
    }
}
