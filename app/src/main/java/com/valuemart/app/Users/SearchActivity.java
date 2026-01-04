package com.valuemart.app.Users;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;
import com.valuemart.app.R;
import com.valuemart.app.Utils.Products.SearchAdapter;
import com.valuemart.app.Utils.Products.SearchModel;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;

public class SearchActivity extends AppCompatActivity {

    private static final String PREFS = "search_prefs";
    private static final String KEY_RECENTS = "recents";
    private static final int MAX_RECENTS = 8;
    private static final int PAGE_SIZE = 24;

    private EditText etSearch;
    private ImageView ivBack, ivMic;
    private RecyclerView rvSearchResults;
    private LinearLayout llSuggestions;
    private ProgressBar pbSearching;
    private LinearLayout layoutNoResults;
    private TextView tvNoResults;

    private MaterialButton btnSort, btnFilter;
    private ChipGroup cgSorts, cgFilters;
    private TextView tvResultsHeader, tvShowingCount;

    private SearchAdapter adapter;
    private FirebaseFirestore db;
    private CollectionReference productsRef;

    // cached items (initial load)
    private final List<SearchModel> cachedItems = new ArrayList<>();

    // grid pagination & state
    private final List<SearchModel> currentResults = new ArrayList<>();
    private DocumentSnapshot lastVisible = null;
    private boolean isLoadingMore = false;
    private boolean allLoaded = false;

    private boolean gridMode = false;

    // current grid query state
    private String currentQueryText = "";
    private List<String> selectedCategories = new ArrayList<>();
    private String selectedSortOption = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_search);

        // bind views
        etSearch = findViewById(R.id.etSearch);
        ivBack = findViewById(R.id.ivBack);
        ivMic = findViewById(R.id.ivMic);
        rvSearchResults = findViewById(R.id.rvSearchResults);
        llSuggestions = findViewById(R.id.llSuggestions);
        pbSearching = findViewById(R.id.pbSearching);
        layoutNoResults = findViewById(R.id.layoutNoResults);
        tvNoResults = findViewById(R.id.tvNoResults);

        btnSort = findViewById(R.id.btnSort);
        btnFilter = findViewById(R.id.btnFilter);

        cgSorts = findViewById(R.id.cgSorts);
        cgFilters = findViewById(R.id.cgFilters);

        tvResultsHeader = findViewById(R.id.tvResultsHeader);
        tvShowingCount = findViewById(R.id.tvShowingCount);

        db = FirebaseFirestore.getInstance();
        productsRef = db.collection("products");

        setupRecyclerListMode();
        setupListeners();
        loadInitialProducts();
        populateRecentChips();
    }

    // ---------- Recycler setup ----------
    private void setupRecyclerListMode() {
        gridMode = false;
        lastVisible = null;
        allLoaded = false;
        currentResults.clear();

        if (adapter == null) adapter = new SearchAdapter(new ArrayList<>(), this, R.layout.item_search);
        else adapter.setLayoutRes(R.layout.item_search);

        rvSearchResults.setLayoutManager(new LinearLayoutManager(this));
        rvSearchResults.setAdapter(adapter);
        rvSearchResults.clearOnScrollListeners();

        adapter.setOnItemClickListener(new SearchAdapter.OnItemClickListener() {
            @Override public void onItemClick(SearchModel item) { /* open details */ }
            @Override public void onQuickAdd(SearchModel item) { /* quick add */ }
        });

        // hide chips & header in list mode
        if (cgSorts != null) cgSorts.setVisibility(View.GONE);
        if (cgFilters != null) cgFilters.setVisibility(View.GONE);
        if (tvResultsHeader != null) tvResultsHeader.setVisibility(View.GONE);
        if (tvShowingCount != null) tvShowingCount.setVisibility(View.GONE);
    }

    private void setupRecyclerGridMode() {
        gridMode = true;
        // NOTE: use the grid layout resource name that you actually have.
        // I assume your grid xml is item_product.xml (R.layout.item_product). If it's item_products.xml, change below.
        if (adapter == null) adapter = new SearchAdapter(new ArrayList<>(), this, R.layout.item_product);
        else adapter.setLayoutRes(R.layout.item_product);

        final GridLayoutManager glm = new GridLayoutManager(this, 2);
        rvSearchResults.setLayoutManager(glm);
        rvSearchResults.setAdapter(adapter);

        rvSearchResults.clearOnScrollListeners();
        rvSearchResults.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                super.onScrolled(recyclerView, dx, dy);
                if (dy <= 0) return;
                int visibleItemCount = glm.getChildCount();
                int totalItemCount = glm.getItemCount();
                int firstVisible = glm.findFirstVisibleItemPosition();
                if (!isLoadingMore && !allLoaded && (visibleItemCount + firstVisible) >= (totalItemCount - 6)) {
                    loadMoreGrid();
                }
            }
        });

        adapter.setOnItemClickListener(new SearchAdapter.OnItemClickListener() {
            @Override public void onItemClick(SearchModel item) { /* open details */ }
            @Override public void onQuickAdd(SearchModel item) { /* quick add */ }
        });

        // show chips & header in grid mode
        if (cgSorts != null) cgSorts.setVisibility(View.VISIBLE);
        if (cgFilters != null) cgFilters.setVisibility(View.VISIBLE);
        if (tvResultsHeader != null) tvResultsHeader.setVisibility(View.VISIBLE);
        if (tvShowingCount != null) tvShowingCount.setVisibility(View.VISIBLE);
        updateResultsHeaderAndCount();
    }

    // ---------- Listeners ----------
    private void setupListeners() {
        ivBack.setOnClickListener(v -> finish());

        // toggle sort/filter visibility
        btnSort.setOnClickListener(v -> {
            if (cgSorts == null || cgFilters == null) return;
            cgSorts.setVisibility(cgSorts.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            if (cgSorts.getVisibility() == View.VISIBLE) cgFilters.setVisibility(View.GONE);
        });

        btnFilter.setOnClickListener(v -> {
            if (cgSorts == null || cgFilters == null) return;
            cgFilters.setVisibility(cgFilters.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            if (cgFilters.getVisibility() == View.VISIBLE) cgSorts.setVisibility(View.GONE);
        });

        // Enter (Search) -> show grid with related products, plus filters & sort
        etSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                String q = etSearch.getText().toString().trim();
                if (!q.isEmpty()) {
                    saveRecentQuery(q);
                    currentQueryText = q;
                    selectedCategories = getSelectedCategoriesFromChipGroup();
                    selectedSortOption = getSelectedSortFromChipGroup();
                    lastVisible = null;
                    allLoaded = false;
                    currentResults.clear();
                    setupRecyclerGridMode();
                    performFirestoreSearchGrid(true);
                    hideKeyboard();
                }
                return true;
            }
            return false;
        });

        // live typing behaviour
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                String q = s == null ? "" : s.toString().trim();
                if (q.length() == 0) {
                    if (gridMode) setupRecyclerListMode();
                    adapter.setItems(new ArrayList<>(cachedItems));
                    showNoResults(false);
                } else if (q.length() < 3) {
                    if (gridMode) setupRecyclerListMode();
                    adapter.setItems(filterLocal(q));
                    showNoResults(adapter.getItemCount() == 0);
                } else {
                    if (gridMode) setupRecyclerListMode();
                    performFirestoreListSearch(q);
                }
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        ivMic.setOnClickListener(v -> {
            String text = etSearch.getText().toString();
            if (!text.isEmpty()) etSearch.setText("");
            else { /* optional: voice search */ }
        });

        // chipGroup listeners (re-run grid if user toggles while in grid)
        if (cgFilters != null) {
            cgFilters.setOnCheckedChangeListener((group, checkedId) -> {
                if (gridMode) {
                    selectedCategories = getSelectedCategoriesFromChipGroup();
                    resetAndRunGridQuery();
                }
            });
        }
        if (cgSorts != null) {
            cgSorts.setOnCheckedChangeListener((group, checkedId) -> {
                if (gridMode) {
                    selectedSortOption = getSelectedSortFromChipGroup();
                    resetAndRunGridQuery();
                }
            });
        }
    }

    private void resetAndRunGridQuery() {
        lastVisible = null;
        allLoaded = false;
        currentResults.clear();
        performFirestoreSearchGrid(true);
    }

    // ---------- Data loading ----------
    private void loadInitialProducts() {
        showProgress(true);
        productsRef.limit(50).get()
                .addOnSuccessListener((QuerySnapshot snap) -> {
                    cachedItems.clear();
                    for (DocumentSnapshot ds : snap.getDocuments()) {
                        SearchModel m = mapDocumentToModel(ds);
                        cachedItems.add(m);
                    }
                    adapter.setItems(new ArrayList<>(cachedItems));
                    showProgress(false);

                    // populate filter/sort chips
                    populateCategoryChipsFromCache();
                    populateSortChips();
                    updateResultsHeaderAndCount();
                })
                .addOnFailureListener(e -> showProgress(false));
    }

    private List<SearchModel> filterLocal(String q) {
        List<SearchModel> out = new ArrayList<>();
        if (q == null || q.isEmpty()) return out;
        String lower = q.toLowerCase(Locale.ROOT);
        for (SearchModel m : cachedItems) {
            if (m.getName() != null && m.getName().toLowerCase(Locale.ROOT).contains(lower)) out.add(m);
            else if (m.getCategory() != null && m.getCategory().toLowerCase(Locale.ROOT).contains(lower)) out.add(m);
        }
        return out;
    }

    private void performFirestoreListSearch(String query) {
        if (query == null) query = "";
        String q = query.trim();
        if (q.isEmpty()) {
            adapter.setItems(new ArrayList<>(cachedItems));
            return;
        }

        showProgress(true);
        String startLower = q.toLowerCase(Locale.ROOT);
        String endLower = startLower + "\uf8ff";

        Query baseQuery;
        try {
            baseQuery = productsRef.orderBy("name_lower").startAt(startLower).endAt(endLower).limit(50);
        } catch (Exception ex) {
            baseQuery = productsRef.orderBy("name").startAt(q).endAt(q + "\uf8ff").limit(50);
        }

        baseQuery.get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    List<SearchModel> list = new ArrayList<>();
                    for (DocumentSnapshot ds : queryDocumentSnapshots.getDocuments()) {
                        SearchModel m = mapDocumentToModel(ds);
                        list.add(m);
                    }
                    if (list.isEmpty()) list = filterLocal(q);
                    adapter.setItems(list);
                    showNoResults(list.isEmpty());
                    showProgress(false);
                    currentQueryText = q;
                    updateResultsHeaderAndCount();
                })
                .addOnFailureListener(e -> {
                    adapter.setItems(filterLocal(q));
                    showNoResults(adapter.getItemCount() == 0);
                    showProgress(false);
                    currentQueryText = q;
                    updateResultsHeaderAndCount();
                });
    }

    // ---------- Grid-mode Firestore search with pagination, filters & sort ----------
    private void performFirestoreSearchGrid(boolean reset) {
        if (currentQueryText == null) currentQueryText = "";
        String q = currentQueryText.trim();
        if (q.isEmpty()) {
            adapter.setItems(new ArrayList<>(cachedItems));
            showNoResults(false);
            updateResultsHeaderAndCount();
            return;
        }

        if (reset) {
            currentResults.clear();
            adapter.setItems(new ArrayList<>());
            lastVisible = null;
            allLoaded = false;
        }

        showProgress(true);
        isLoadingMore = true;

        Query query = buildGridQuery(q);
        if (lastVisible != null) query = query.startAfter(lastVisible);

        query.limit(PAGE_SIZE).get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    List<SearchModel> page = new ArrayList<>();
                    for (DocumentSnapshot ds : queryDocumentSnapshots.getDocuments()) {
                        SearchModel m = mapDocumentToModel(ds);
                        page.add(m);
                    }

                    if (!page.isEmpty()) {
                        currentResults.addAll(page);
                        adapter.setItems(new ArrayList<>(currentResults));
                    } else if (lastVisible == null) {
                        currentResults.clear();
                        currentResults.addAll(filterLocal(q));
                        adapter.setItems(new ArrayList<>(currentResults));
                    }

                    int fetched = queryDocumentSnapshots.size();
                    if (fetched < PAGE_SIZE) allLoaded = true;
                    else lastVisible = queryDocumentSnapshots.getDocuments().get(queryDocumentSnapshots.size() - 1);

                    showNoResults(adapter.getItemCount() == 0);
                    showProgress(false);
                    isLoadingMore = false;

                    updateResultsHeaderAndCount();
                })
                .addOnFailureListener(e -> {
                    if (lastVisible == null) {
                        currentResults.clear();
                        currentResults.addAll(filterLocal(q));
                        adapter.setItems(new ArrayList<>(currentResults));
                        showNoResults(adapter.getItemCount() == 0);
                    }
                    showProgress(false);
                    isLoadingMore = false;
                    updateResultsHeaderAndCount();
                });
    }

    private Query buildGridQuery(String q) {
        String qLower = q.toLowerCase(Locale.ROOT);
        Query query;
        try {
            query = productsRef.orderBy("name_lower").startAt(qLower).endAt(qLower + "\uf8ff");
        } catch (Exception ex) {
            query = productsRef.orderBy("name").startAt(q).endAt(q + "\uf8ff");
        }

        if (selectedCategories != null && !selectedCategories.isEmpty()) {
            if (selectedCategories.size() == 1) query = query.whereEqualTo("category", selectedCategories.get(0));
            else if (selectedCategories.size() <= 10) query = query.whereIn("category", selectedCategories);
        }

        if ("price_asc".equals(selectedSortOption)) query = query.orderBy("price", Query.Direction.ASCENDING);
        else if ("price_desc".equals(selectedSortOption)) query = query.orderBy("price", Query.Direction.DESCENDING);
        else if ("popularity".equals(selectedSortOption)) query = query.orderBy("popularity", Query.Direction.DESCENDING);

        return query;
    }

    private void loadMoreGrid() {
        if (isLoadingMore || allLoaded) return;
        performFirestoreSearchGrid(false);
    }

    // ---------- UI helpers ----------
    private void showProgress(boolean show) {
        pbSearching.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private void showNoResults(boolean show) {
        layoutNoResults.setVisibility(show ? View.VISIBLE : View.GONE);
        rvSearchResults.setVisibility(show ? View.GONE : View.VISIBLE);
    }

    private void updateResultsHeaderAndCount() {
        int count = adapter == null ? 0 : adapter.getItemCount();
        if (tvResultsHeader != null) {
            if (currentQueryText == null || currentQueryText.isEmpty()) tvResultsHeader.setVisibility(View.GONE);
            else {
                tvResultsHeader.setVisibility(View.VISIBLE);
                tvResultsHeader.setText("Results for \"" + currentQueryText + "\"");
            }
        }
        if (tvShowingCount != null) {
            tvShowingCount.setVisibility(count > 0 ? View.VISIBLE : View.GONE);
            tvShowingCount.setText(String.format(Locale.getDefault(), "%d products", count));
        }
    }

    // ---------- Recent chips (SharedPreferences) ----------
    private void populateRecentChips() {
        llSuggestions.removeAllViews();
        String[] chips = getRecentQueries();
        if (chips.length == 0) chips = new String[]{"Earpods", "Headphones", "Charger", "Mobile Accessories" , "Cables"};
        for (String s : chips) addSuggestionChip(s);
    }

    private void addSuggestionChip(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        int pad = dpToPx(10);
        t.setPadding(pad, pad/2, pad, pad/2);
        t.setBackgroundResource(R.drawable.suggestion_chip_bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0,0,dpToPx(8),0);
        t.setLayoutParams(lp);
        t.setOnClickListener(v -> {
            etSearch.setText(s);
            etSearch.setSelection(s.length());
            performFirestoreListSearch(s);
            hideKeyboard();
        });
        llSuggestions.addView(t);
    }

    private void saveRecentQuery(String q) {
        if (q == null || q.trim().isEmpty()) return;
        SharedPreferences prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String joined = prefs.getString(KEY_RECENTS, "");
        LinkedList<String> list = new LinkedList<>();
        if (!joined.isEmpty()) list.addAll(Arrays.asList(joined.split("\\|\\|")));
        String lower = q.toLowerCase(Locale.ROOT);
        list.removeIf(x -> x.toLowerCase(Locale.ROOT).equals(lower));
        list.addFirst(q);
        while (list.size() > MAX_RECENTS) list.removeLast();
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (String it : list) {
            if (!first) sb.append("||");
            sb.append(it);
            first = false;
        }
        prefs.edit().putString(KEY_RECENTS, sb.toString()).apply();
        populateRecentChips();
    }

    private String[] getRecentQueries() {
        SharedPreferences prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String joined = prefs.getString(KEY_RECENTS, "");
        if (joined.isEmpty()) return new String[0];
        return joined.split("\\|\\|");
    }

    // ---------- Filters & Sort chip helpers ----------
    private void populateCategoryChipsFromCache() {
        if (cgFilters == null) return;

        // keep any existing static chips (like "All"), but remove dynamically added ones
        int staticCount = cgFilters.getChildCount() > 0 ? 1 : 0; // assume first is static if present
        while (cgFilters.getChildCount() > staticCount) cgFilters.removeViewAt(staticCount);

        List<String> cats = new ArrayList<>();
        for (SearchModel m : cachedItems) {
            if (m.getCategory() != null) {
                String c = m.getCategory().trim();
                if (!c.isEmpty() && !cats.contains(c)) cats.add(c);
            }
        }

        for (String c : cats) {
            boolean exists = false;
            for (int i = 0; i < cgFilters.getChildCount(); i++) {
                View v = cgFilters.getChildAt(i);
                if (v instanceof Chip) {
                    if (((Chip) v).getText().toString().equalsIgnoreCase(c)) { exists = true; break; }
                }
            }
            if (exists) continue;

            Chip chip = new Chip(this);
            chip.setText(c);
            chip.setCheckable(true);
            chip.setClickable(true);
            chip.setTextColor(ContextCompat.getColor(this, R.color.textBlack));
            chip.setChipCornerRadius(dpToPx(16));
            chip.setChipStrokeWidth(1f);
            chip.setChipStrokeColor(android.content.res.ColorStateList.valueOf(ContextCompat.getColor(this, R.color.textGray)));
            chip.setChipMinHeight(dpToPx(32));
            chip.setPadding(dpToPx(12), 0, dpToPx(12), 0);
            cgFilters.addView(chip);
        }
    }

    private void populateSortChips() {
        if (cgSorts == null) return;
        if (cgSorts.getChildCount() > 0) return; // keep XML chips if present
        cgSorts.removeAllViews();
        cgSorts.addView(createSortChip("Price: Low → High", "price_asc"));
        cgSorts.addView(createSortChip("Price: High ← Low", "price_desc"));
        cgSorts.addView(createSortChip("Popularity", "popularity"));
    }

    private Chip createSortChip(String text, String tag) {
        Chip chip = new Chip(this);
        chip.setText(text);
        chip.setCheckable(true);
        chip.setClickable(true);
        chip.setTextColor(ContextCompat.getColor(this, R.color.textBlack));
        chip.setChipCornerRadius(dpToPx(16));
        chip.setChipStrokeWidth(1f);
        chip.setChipStrokeColor(android.content.res.ColorStateList.valueOf(ContextCompat.getColor(this, R.color.textGray)));
        chip.setChipMinHeight(dpToPx(32));
        chip.setPadding(dpToPx(12), 0, dpToPx(12), 0);
        chip.setTag(tag);
        return chip;
    }

    private List<String> getSelectedCategoriesFromChipGroup() {
        List<String> cats = new ArrayList<>();
        if (cgFilters == null) return cats;
        for (int i = 0; i < cgFilters.getChildCount(); i++) {
            View v = cgFilters.getChildAt(i);
            if (v instanceof Chip) {
                Chip c = (Chip) v;
                if (c.isChecked()) cats.add(c.getText().toString());
            }
        }
        return cats;
    }

    private String getSelectedSortFromChipGroup() {
        if (cgSorts == null) return "";
        int checkedId = cgSorts.getCheckedChipId();
        if (checkedId == View.NO_ID) return "";
        View v = cgSorts.findViewById(checkedId);
        if (v instanceof Chip) {
            Object tag = ((Chip) v).getTag();
            return tag == null ? "" : tag.toString();
        }
        return "";
    }

    // ---------- Firestore document mapping (robust) ----------
    private SearchModel mapDocumentToModel(DocumentSnapshot ds) {
        SearchModel m = new SearchModel();
        m.setId(ds.getId());

        // strings
        m.setName(ds.contains("name") ? ds.getString("name") : "");
        m.setDescription(ds.contains("description") ? ds.getString("description") : "");
        m.setImageUrl(ds.contains("imageUrl") ? ds.getString("imageUrl") : "");
        m.setCategory(ds.contains("category") ? ds.getString("category") : "");

        // price
        Double price = null;
        if (ds.contains("buyerPrice")) {
            Object o = ds.get("buyerPrice");
            if (o instanceof Number) price = ((Number) o).doubleValue();
            else if (o instanceof String) {
                try { price = Double.parseDouble(((String) o).replaceAll("[^\\d.]", "")); }
                catch (Exception ignored) { price = null; }
            }
        }
        m.setPrice(price);

        Double mrp = null;
        if (ds.contains("mrpPrice")) {
            Object o = ds.get("mrpPrice");
            if (o instanceof Number) mrp = ((Number) o).doubleValue();
            else if (o instanceof String) {
                try { mrp = Double.parseDouble(((String) o).replaceAll("[^\\d.]", "")); }
                catch (Exception ignored) { mrp = null; }
            }
        }
        m.setMrp(mrp);

        Double disc = null;
        if (ds.contains("discountPercent")) {
            Object o = ds.get("discountPercent");
            if (o instanceof Number) disc = ((Number) o).doubleValue();
            else if (o instanceof String) {
                try { disc = Double.parseDouble(((String) o).replaceAll("[^\\d.]", "")); }
                catch (Exception ignored) { disc = null; }
            }
        }
        m.setDiscountPercent(disc);

        Long pop = null;
        if (ds.contains("popularity")) {
            Object o = ds.get("popularity");
            if (o instanceof Number) pop = ((Number) o).longValue();
            else if (o instanceof String) {
                try { pop = Long.parseLong(((String) o).replaceAll("[^\\d]", "")); }
                catch (Exception ignored) { pop = null; }
            }
        }
        m.setPopularity(pop);

        return m;
    }

    // ---------- Utility ----------
    private void hideKeyboard() {
        View view = this.getCurrentFocus();
        if (view != null) {
            InputMethodManager imm = (InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE);
            imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
        }
    }

    private int dpToPx(int dp) {
        float density = getResources().getDisplayMetrics().density;
        return Math.round(dp * density);
    }
}
