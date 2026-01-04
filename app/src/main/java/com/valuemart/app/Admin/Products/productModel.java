package com.valuemart.app.Admin.Products;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class productModel implements Serializable {
    private String id = "";
    private String name = "";
    private String imageUrl = "";         // primary image (for lists / previews)
    private List<String> imageUrls = new ArrayList<>(); // all images
    private double price = 0.0;
    private double mrp = 0.0;
    private boolean inStock = true;
    private long createdAt = System.currentTimeMillis();

    public productModel() { }

    // Convenience constructor
    public productModel(String id, String name, String imageUrl, List<String> imageUrls,
                        double price, double mrp, boolean inStock, long createdAt) {
        this.id = id == null ? "" : id;
        this.name = name == null ? "" : name;
        this.imageUrl = imageUrl == null ? "" : imageUrl;
        this.imageUrls = imageUrls == null ? new ArrayList<>() : imageUrls;
        this.price = price;
        this.mrp = mrp;
        this.inStock = inStock;
        this.createdAt = createdAt;
    }

    // Static factory: parse DocumentSnapshot defensively
    public static productModel fromDocument(DocumentSnapshot doc) {
        productModel p = new productModel();
        if (doc == null) return p;

        p.setId(doc.getId());

        if (doc.contains("name")) {
            Object o = doc.get("name");
            p.setName(o == null ? "" : o.toString());
        }

        // imageUrl (single)
        if (doc.contains("imageUrl")) {
            Object o = doc.get("imageUrl");
            p.setImageUrl(o == null ? "" : o.toString());
        } else if (doc.contains("imageUrls")) {
            // fallback: if multiple images stored, use first for preview
            Object o = doc.get("imageUrls");
            if (o instanceof List) {
                try {
                    List<?> list = (List<?>) o;
                    if (!list.isEmpty()) p.setImageUrl(list.get(0) == null ? "" : list.get(0).toString());
                } catch (Exception ignored) {}
            }
        }

        // imageUrls (array)
        if (doc.contains("imageUrls")) {
            Object o = doc.get("imageUrls");
            p.imageUrls = new ArrayList<>();
            try {
                if (o instanceof List) {
                    for (Object item : (List<?>) o) {
                        if (item != null) p.imageUrls.add(item.toString());
                    }
                }
            } catch (Exception ignored) {}
        }

        // price
        if (doc.contains("buyerPrice")) {
            // your code earlier used "buyerPrice" or "price" — check both
            Object o = doc.get("buyerPrice");
            p.price = parseDouble(o, p.price);
        } else if (doc.contains("price")) {
            p.price = parseDouble(doc.get("price"), p.price);
        }

        // mrp
        if (doc.contains("mrpPrice")) {
            p.mrp = parseDouble(doc.get("mrpPrice"), p.mrp);
        } else if (doc.contains("mrp")) {
            p.mrp = parseDouble(doc.get("mrp"), p.mrp);
        }

        // inStock
        if (doc.contains("inStock")) {
            Object o = doc.get("inStock");
            if (o instanceof Boolean) p.inStock = (Boolean) o;
            else p.inStock = Boolean.parseBoolean(String.valueOf(o));
        }

        // createdAt (supports Timestamp or number)
        if (doc.contains("createdAt")) {
            Object o = doc.get("createdAt");
            if (o instanceof Timestamp) {
                p.createdAt = ((Timestamp) o).toDate().getTime();
            } else if (o instanceof Number) {
                p.createdAt = ((Number) o).longValue();
            } else {
                try { p.createdAt = Long.parseLong(o.toString()); } catch (Exception ignored) {}
            }
        }

        return p;
    }

    // helper to parse numbers defensively
    private static double parseDouble(Object o, double fallback) {
        if (o == null) return fallback;
        if (o instanceof Number) return ((Number) o).doubleValue();
        try { return Double.parseDouble(o.toString()); } catch (Exception e) { return fallback; }
    }

    // Convert to a Map for saving/updating Firestore
    public Map<String, Object> toMap() {
        Map<String, Object> m = new HashMap<>();
        m.put("name", name);
        // prefer saving imageUrls (list) if available, otherwise fallback to single imageUrl
        if (imageUrls != null && !imageUrls.isEmpty()) {
            m.put("imageUrls", imageUrls);
            m.put("imageUrl", imageUrls.get(0));
        } else {
            m.put("imageUrl", imageUrl);
        }
        m.put("buyerPrice", price);
        m.put("mrpPrice", mrp);
        m.put("price", price);
        m.put("mrp", mrp);
        m.put("inStock", inStock);
        m.put("createdAt", createdAt);
        return m;
    }

    // ---------------- getters & setters ----------------
    public String getId() { return id == null ? "" : id; }
    public void setId(String id) { this.id = id == null ? "" : id; }

    public String getName() { return name == null ? "" : name; }
    public void setName(String name) { this.name = name == null ? "" : name; }

    public String getImageUrl() { return imageUrl == null ? "" : imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl == null ? "" : imageUrl; }

    public List<String> getImageUrls() { return imageUrls == null ? new ArrayList<>() : imageUrls; }
    public void setImageUrls(List<String> imageUrls) { this.imageUrls = imageUrls == null ? new ArrayList<>() : imageUrls; }

    public double getPrice() { return price; }
    public void setPrice(double price) { this.price = price; }

    public double getMrp() { return mrp; }
    public void setMrp(double mrp) { this.mrp = mrp; }

    public boolean isInStock() { return inStock; }
    public void setInStock(boolean inStock) { this.inStock = inStock; }

    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }
}
