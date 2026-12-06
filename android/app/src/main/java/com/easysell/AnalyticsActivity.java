package com.easysell;

import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.easysell.databinding.ActivityAnalyticsBinding;
import com.easysell.databinding.ItemAnalyticsListBinding;
import com.easysell.utils.AnalyticsMarkerView;
import com.easysell.utils.EdgeToEdgeHelper;
import com.easysell.utils.MotionHelper;
import com.github.mikephil.charting.components.Legend;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.components.YAxis;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.data.LineData;
import com.github.mikephil.charting.data.LineDataSet;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.divider.MaterialDividerItemDecoration;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class AnalyticsActivity extends AppCompatActivity {

    private static final String TAG = "AnalyticsActivity";

    private ActivityAnalyticsBinding binding;

    private FirebaseFirestore db;
    private FirebaseUser currentUser;

    private String storeHandle = "";
    private int currentDaysBound = 7;
    private TopListAdapter buyersAdapter;
    private TopListAdapter productsAdapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdgeHelper.enableLight(this);
        super.onCreate(savedInstanceState);
        binding = ActivityAnalyticsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        EdgeToEdgeHelper.applyTopInsetPadding(binding.appBarLayout);
        EdgeToEdgeHelper.applyBottomInsetPadding(binding.nestedScrollView);

        db = FirebaseFirestore.getInstance();
        currentUser = FirebaseAuth.getInstance().getCurrentUser();

        binding.toolbar.setNavigationOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());

        setupCoachingDialogs();
        setupTimeFilter();
        setupSwipeRefresh();
        setupRecyclerViews();
        binding.growthChart.setNoDataTextColor(
                ContextCompat.getColor(this, R.color.md_theme_onSurfaceVariant)
        );

        if (currentUser != null) {
            db.collection("users").document(currentUser.getUid()).get()
                    .addOnSuccessListener(snap -> {
                        if (isFinishing() || isDestroyed()) return;
                        String rawHandle = snap.exists() ? snap.getString("storeHandle") : null;
                        if (rawHandle != null && !rawHandle.trim().isEmpty()) {
                            storeHandle = rawHandle.trim().toLowerCase(Locale.ROOT);
                            loadAnalyticsData(currentDaysBound);
                        } else {
                            binding.swipeRefresh.setRefreshing(false);
                            Toast.makeText(this, getString(R.string.analytics_toast_set_handle), Toast.LENGTH_SHORT).show();
                            showEmptyStates();
                        }
                    })
                    .addOnFailureListener(e -> {
                        if (isFinishing() || isDestroyed()) return;
                        binding.swipeRefresh.setRefreshing(false);
                        Log.e(TAG, "Failed user lookup", e);
                        Toast.makeText(this, getString(R.string.analytics_load_error), Toast.LENGTH_SHORT).show();
                        showEmptyStates();
                    });
        } else {
            showEmptyStates();
        }
    }

    private void setupSwipeRefresh() {
        binding.swipeRefresh.setColorSchemeColors(ContextCompat.getColor(this, R.color.md_theme_primary));
        binding.swipeRefresh.setOnRefreshListener(() -> {
            if (storeHandle != null && !storeHandle.isEmpty()) {
                loadAnalyticsData(currentDaysBound);
            } else {
                binding.swipeRefresh.setRefreshing(false);
            }
        });
    }

    private void showEmptyStates() {
        MotionHelper.crossfade(binding.tvEmptyChart, binding.growthChart);
        MotionHelper.crossfade(binding.tvEmptyTopBuyers, binding.rvTopBuyers);
        MotionHelper.crossfade(binding.tvEmptyTopProducts, binding.rvTopProducts);
    }

    private void setupTimeFilter() {
        binding.toggleTimeFilter.check(R.id.btn_filter_7d);
        binding.toggleTimeFilter.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) {
                return;
            }
            MotionHelper.hapticTap(group);
            if (checkedId == R.id.btn_filter_today) {
                currentDaysBound = 1;
                binding.tvChartTitle.setText(R.string.analytics_revenue_growth_today);
            } else if (checkedId == R.id.btn_filter_30d) {
                currentDaysBound = 30;
                binding.tvChartTitle.setText(R.string.analytics_revenue_growth_30_days);
            } else {
                currentDaysBound = 7;
                binding.tvChartTitle.setText(R.string.analytics_revenue_growth_7_days);
            }
            loadAnalyticsData(currentDaysBound);
        });
    }

    private void setupRecyclerViews() {
        buyersAdapter = new TopListAdapter();
        productsAdapter = new TopListAdapter();

        MaterialDividerItemDecoration buyerDivider = new MaterialDividerItemDecoration(
                this, MaterialDividerItemDecoration.VERTICAL);
        buyerDivider.setDividerColor(ContextCompat.getColor(this, R.color.md_theme_outlineVariant));
        buyerDivider.setLastItemDecorated(false);

        MaterialDividerItemDecoration productDivider = new MaterialDividerItemDecoration(
                this, MaterialDividerItemDecoration.VERTICAL);
        productDivider.setDividerColor(ContextCompat.getColor(this, R.color.md_theme_outlineVariant));
        productDivider.setLastItemDecorated(false);

        binding.rvTopBuyers.setLayoutManager(new LinearLayoutManager(this));
        binding.rvTopBuyers.addItemDecoration(buyerDivider);
        binding.rvTopBuyers.setAdapter(buyersAdapter);
        MotionHelper.configureRecyclerItemAnimator(binding.rvTopBuyers);

        binding.rvTopProducts.setLayoutManager(new LinearLayoutManager(this));
        binding.rvTopProducts.addItemDecoration(productDivider);
        binding.rvTopProducts.setAdapter(productsAdapter);
        MotionHelper.configureRecyclerItemAnimator(binding.rvTopProducts);
    }

    private void setupCoachingDialogs() {
        MotionHelper.applyPressFeedback(binding.infoGMV, binding.infoOrders, binding.infoVisitors, binding.infoAbandoned);

        binding.infoGMV.setOnClickListener(v -> showCoachingDialog(
                getString(R.string.analytics_coach_gmv_title),
                getString(R.string.analytics_coach_gmv_msg)));

        binding.infoOrders.setOnClickListener(v -> showCoachingDialog(
                getString(R.string.analytics_coach_orders_title),
                getString(R.string.analytics_coach_orders_msg)));

        binding.infoVisitors.setOnClickListener(v -> showCoachingDialog(
                getString(R.string.analytics_coach_visitors_title),
                getString(R.string.analytics_coach_visitors_msg)));

        binding.infoAbandoned.setOnClickListener(v -> showCoachingDialog(
                getString(R.string.analytics_coach_abandoned_title),
                getString(R.string.analytics_coach_abandoned_msg)));
    }

    private void showCoachingDialog(String title, String message) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(getString(R.string.analytics_dialog_got_it), null)
                .show();
    }

    private void loadAnalyticsData(int daysBound) {
        if (storeHandle == null || storeHandle.isEmpty())
            return;

        // 1. Fetch Daily Aggregations for line chart and main cards
        db.collection("analytics").document(storeHandle).collection("daily")
                .orderBy("date", Query.Direction.DESCENDING)
                .limit(daysBound)
                .get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    if (isFinishing() || isDestroyed()) return;
                    double totalGMV = 0, totalAbandoned = 0;
                    int totalOrders = 0, totalVisits = 0;

                    List<Entry> chartEntries = new ArrayList<>();
                    List<String> xLabels = new ArrayList<>();

                    // Firestore returns newest first. We need oldest first for the chart.
                    List<QueryDocumentSnapshot> docs = new ArrayList<>();
                    for (QueryDocumentSnapshot d : queryDocumentSnapshots)
                        docs.add(d);
                    Collections.reverse(docs);

                    int index = 0;
                    for (QueryDocumentSnapshot doc : docs) {
                        double gmv = doc.getDouble("gmv") != null ? doc.getDouble("gmv") : 0;
                        double abValue = doc.getDouble("abandonedValue") != null ? doc.getDouble("abandonedValue") : 0;
                        int orders = doc.getLong("orders") != null ? doc.getLong("orders").intValue() : 0;
                        int visits = doc.getLong("visits") != null ? doc.getLong("visits").intValue() : 0;
                        String dateStr = doc.getString("date"); // YYYY-MM-DD

                        totalGMV += gmv;
                        totalAbandoned += abValue;
                        totalOrders += orders;
                        totalVisits += visits;

                        chartEntries.add(new Entry(index, (float) gmv));
                        // Format date to MM-DD for x-axis
                        if (dateStr != null && dateStr.length() == 10) {
                            xLabels.add(dateStr.substring(5));
                        } else {
                            xLabels.add("");
                        }
                        index++;
                    }

                    NumberFormat format = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));
                    MotionHelper.animateCurrencyCount(binding.tvGMV, totalGMV, format);
                    MotionHelper.animateCurrencyCount(binding.tvAbandonedValue, totalAbandoned, format);
                    MotionHelper.animateIntCount(binding.tvOrdersCount, totalOrders);
                    MotionHelper.animateIntCount(binding.tvVisitors, totalVisits);

                    binding.swipeRefresh.setRefreshing(false);
                    updateChart(chartEntries, xLabels);
                })
                .addOnFailureListener(e -> {
                    if (isFinishing() || isDestroyed()) return;
                    binding.swipeRefresh.setRefreshing(false);
                    Log.e(TAG, "Failed daily stats", e);
                    MotionHelper.crossfade(binding.tvEmptyChart, binding.growthChart);
                });

        // 2. Fetch Top Buyers
        db.collection("analytics").document(storeHandle).collection("topBuyers")
                .orderBy("ltv", Query.Direction.DESCENDING)
                .limit(5)
                .get()
                .addOnSuccessListener(snap -> {
                    if (isFinishing() || isDestroyed()) return;
                    List<TopItem> buyers = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : snap) {
                        String name = doc.getString("name");
                        if (name == null || name.isEmpty())
                            name = doc.getString("email");
                        double ltv = doc.getDouble("ltv") != null ? doc.getDouble("ltv") : 0;
                        buyers.add(new TopItem(doc.getId(), name, ltv));
                    }
                    buyersAdapter.submitList(buyers);
                    if (buyers.isEmpty()) {
                        MotionHelper.crossfade(binding.tvEmptyTopBuyers, binding.rvTopBuyers);
                    } else {
                        MotionHelper.crossfade(binding.rvTopBuyers, binding.tvEmptyTopBuyers);
                    }
                })
                .addOnFailureListener(e -> {
                    if (isFinishing() || isDestroyed()) return;
                    Log.e(TAG, "Failed top buyers", e);
                    buyersAdapter.submitList(Collections.emptyList());
                    MotionHelper.crossfade(binding.tvEmptyTopBuyers, binding.rvTopBuyers);
                });

        // 3. Fetch Top Products
        db.collection("analytics").document(storeHandle).collection("topProducts")
                .orderBy("revenueGenerated", Query.Direction.DESCENDING)
                .limit(5)
                .get()
                .addOnSuccessListener(snap -> {
                    if (isFinishing() || isDestroyed()) return;
                    List<TopItem> prods = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : snap) {
                        String name = doc.getString("name");
                        double rev = doc.getDouble("revenueGenerated") != null ? doc.getDouble("revenueGenerated") : 0;
                        prods.add(new TopItem(doc.getId(), name, rev));
                    }
                    productsAdapter.submitList(prods);
                    if (prods.isEmpty()) {
                        MotionHelper.crossfade(binding.tvEmptyTopProducts, binding.rvTopProducts);
                    } else {
                        MotionHelper.crossfade(binding.rvTopProducts, binding.tvEmptyTopProducts);
                    }
                })
                .addOnFailureListener(e -> {
                    if (isFinishing() || isDestroyed()) return;
                    Log.e(TAG, "Failed top products", e);
                    productsAdapter.submitList(Collections.emptyList());
                    MotionHelper.crossfade(binding.tvEmptyTopProducts, binding.rvTopProducts);
                });
    }

    private void updateChart(List<Entry> entries, List<String> xLabels) {
        int primaryColor = ContextCompat.getColor(this, R.color.md_theme_primary);
        int primaryContainer = ContextCompat.getColor(this, R.color.md_theme_primaryContainer);
        int onSurface = ContextCompat.getColor(this, R.color.md_theme_onSurface);
        int onSurfaceVariant = ContextCompat.getColor(this, R.color.md_theme_onSurfaceVariant);
        int outlineVariant = ContextCompat.getColor(this, R.color.md_theme_outlineVariant);
        int surfaceLowest = ContextCompat.getColor(this, R.color.md_theme_surfaceContainerLowest);

        binding.growthChart.setNoDataTextColor(onSurfaceVariant);

        if (entries.isEmpty()) {
            binding.growthChart.clear();
            MotionHelper.crossfade(binding.tvEmptyChart, binding.growthChart);
            return;
        }

        MotionHelper.crossfade(binding.growthChart, binding.tvEmptyChart);

        LineDataSet dataSet = new LineDataSet(entries, getString(R.string.analytics_chart_revenue_label));
        dataSet.setColor(primaryColor);
        dataSet.setCircleColor(primaryColor);
        dataSet.setCircleHoleColor(surfaceLowest);
        dataSet.setDrawCircleHole(true);
        dataSet.setValueTextColor(onSurface);
        dataSet.setDrawFilled(true);
        dataSet.setFillColor(primaryContainer);
        dataSet.setFillAlpha(90);
        dataSet.setLineWidth(2.5f);
        dataSet.setCircleRadius(4.5f);
        dataSet.setCircleHoleRadius(2f);
        dataSet.setDrawValues(false);
        dataSet.setMode(LineDataSet.Mode.CUBIC_BEZIER);

        LineData lineData = new LineData(dataSet);
        binding.growthChart.setData(lineData);
        binding.growthChart.setExtraOffsets(4f, 8f, 8f, 8f);
        binding.growthChart.setDrawGridBackground(false);

        XAxis xAxis = binding.growthChart.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setValueFormatter(new IndexAxisValueFormatter(xLabels));
        xAxis.setGranularity(1f);
        xAxis.setLabelCount(Math.min(xLabels.size(), 7));
        xAxis.setTextColor(onSurfaceVariant);
        xAxis.setAxisLineColor(outlineVariant);
        xAxis.setDrawGridLines(false);

        YAxis leftAxis = binding.growthChart.getAxisLeft();
        leftAxis.setTextColor(onSurfaceVariant);
        leftAxis.setAxisLineColor(outlineVariant);
        leftAxis.setGridColor(outlineVariant);
        leftAxis.enableGridDashedLine(8f, 6f, 0f);
        leftAxis.setAxisMinimum(0f);

        Legend legend = binding.growthChart.getLegend();
        legend.setTextColor(onSurface);

        binding.growthChart.getDescription().setEnabled(false);
        binding.growthChart.getAxisRight().setEnabled(false);
        binding.growthChart.setTouchEnabled(true);
        binding.growthChart.setHighlightPerDragEnabled(true);
        binding.growthChart.setMarker(new AnalyticsMarkerView(this, xLabels));
        if (MotionHelper.areAnimationsEnabled(this)) {
            binding.growthChart.animateX(600);
        }
        binding.growthChart.invalidate();
    }

    // --- HELPER CLASSES FOR LISTS ---
    static class TopItem {
        final String id;
        final String name;
        final double value;

        TopItem(String id, String name, double value) {
            this.id = id != null ? id : "";
            this.name = name;
            this.value = value;
        }
    }

    private static final DiffUtil.ItemCallback<TopItem> TOP_ITEM_DIFF = new DiffUtil.ItemCallback<TopItem>() {
        @Override
        public boolean areItemsTheSame(@NonNull TopItem oldItem, @NonNull TopItem newItem) {
            return Objects.equals(oldItem.id, newItem.id);
        }

        @Override
        public boolean areContentsTheSame(@NonNull TopItem oldItem, @NonNull TopItem newItem) {
            return Objects.equals(oldItem.name, newItem.name)
                    && Double.compare(oldItem.value, newItem.value) == 0;
        }
    };

    class TopListAdapter extends ListAdapter<TopItem, TopListAdapter.ViewHolder> {
        private final NumberFormat format = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));

        TopListAdapter() {
            super(TOP_ITEM_DIFF);
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            ItemAnalyticsListBinding itemBinding = ItemAnalyticsListBinding.inflate(
                    LayoutInflater.from(parent.getContext()), parent, false);
            return new ViewHolder(itemBinding);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            TopItem item = getItem(position);
            holder.itemBinding.tvItemTitle.setText(
                    item.name != null ? item.name : getString(R.string.analytics_unknown_item));
            holder.itemBinding.tvItemValue.setText(format.format(item.value));
        }

        class ViewHolder extends RecyclerView.ViewHolder {
            final ItemAnalyticsListBinding itemBinding;

            ViewHolder(ItemAnalyticsListBinding itemBinding) {
                super(itemBinding.getRoot());
                this.itemBinding = itemBinding;
            }
        }
    }
}
