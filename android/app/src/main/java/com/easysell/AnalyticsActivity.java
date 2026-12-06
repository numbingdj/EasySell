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
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.easysell.databinding.ActivityAnalyticsBinding;
import com.easysell.databinding.ItemAnalyticsListBinding;
import com.easysell.utils.EdgeToEdgeHelper;
import com.github.mikephil.charting.components.Legend;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.components.YAxis;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.data.LineData;
import com.github.mikephil.charting.data.LineDataSet;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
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

public class AnalyticsActivity extends AppCompatActivity {

    private static final String TAG = "AnalyticsActivity";

    private ActivityAnalyticsBinding binding;

    private FirebaseFirestore db;
    private FirebaseUser currentUser;

    private String storeHandle = "";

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

        binding.toolbar.setNavigationOnClickListener(v -> finish());

        setupCoachingDialogs();
        setupDropdown();
        setupRecyclerViews();

        if (currentUser != null) {
            db.collection("users").document(currentUser.getUid()).get()
                    .addOnSuccessListener(snap -> {
                        if (isFinishing() || isDestroyed()) return;
                        String rawHandle = snap.exists() ? snap.getString("storeHandle") : null;
                        if (rawHandle != null && !rawHandle.trim().isEmpty()) {
                            storeHandle = rawHandle.trim().toLowerCase(Locale.ROOT);
                            loadAnalyticsData(7);
                        } else {
                            Toast.makeText(this, getString(R.string.analytics_toast_set_handle), Toast.LENGTH_SHORT).show();
                        }
                    });
        }
    }

    private void setupDropdown() {
        String[] options = {
                getString(R.string.analytics_filter_today),
                getString(R.string.analytics_filter_7_days),
                getString(R.string.analytics_filter_30_days)
        };
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, options);
        binding.dropdownTimeFilter.setAdapter(adapter);
        binding.dropdownTimeFilter.setText(options[1], false);

        binding.dropdownTimeFilter.setOnItemClickListener((parent, view, position, id) -> {
            if (position == 0) {
                loadAnalyticsData(1);
            } else if (position == 1) {
                loadAnalyticsData(7);
            } else {
                loadAnalyticsData(30);
            }
        });
    }

    private void setupRecyclerViews() {
        binding.rvTopBuyers.setLayoutManager(new LinearLayoutManager(this));
        binding.rvTopProducts.setLayoutManager(new LinearLayoutManager(this));
    }

    private void setupCoachingDialogs() {
        binding.infoGMV.setOnClickListener(v -> showCoachingDialog(
                getString(R.string.analytics_coach_gmv_title),
                getString(R.string.analytics_coach_gmv_msg)));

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
                    binding.tvGMV.setText(format.format(totalGMV));
                    binding.tvAbandonedValue.setText(format.format(totalAbandoned));
                    binding.tvOrdersCount.setText(String.valueOf(totalOrders));
                    binding.tvVisitors.setText(String.valueOf(totalVisits));

                    updateChart(chartEntries, xLabels);
                })
                .addOnFailureListener(e -> Log.e(TAG, "Failed daily stats", e));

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
                        buyers.add(new TopItem(name, ltv));
                    }
                    binding.rvTopBuyers.setAdapter(new TopListAdapter(buyers));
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
                        prods.add(new TopItem(name, rev));
                    }
                    binding.rvTopProducts.setAdapter(new TopListAdapter(prods));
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
            return;
        }

        LineDataSet dataSet = new LineDataSet(entries, getString(R.string.analytics_chart_revenue_label));
        dataSet.setColor(primaryColor);
        dataSet.setCircleColor(primaryColor);
        dataSet.setCircleHoleColor(surfaceLowest);
        dataSet.setValueTextColor(onSurface);
        dataSet.setDrawFilled(true);
        dataSet.setFillColor(primaryContainer);
        dataSet.setFillAlpha(80);
        dataSet.setLineWidth(3f);
        dataSet.setCircleRadius(5f);
        dataSet.setDrawValues(false);
        dataSet.setMode(LineDataSet.Mode.CUBIC_BEZIER);

        LineData lineData = new LineData(dataSet);
        binding.growthChart.setData(lineData);

        XAxis xAxis = binding.growthChart.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setValueFormatter(new IndexAxisValueFormatter(xLabels));
        xAxis.setGranularity(1f);
        xAxis.setLabelCount(Math.min(xLabels.size(), 7));
        xAxis.setTextColor(onSurfaceVariant);
        xAxis.setAxisLineColor(outlineVariant);
        xAxis.setGridColor(outlineVariant);

        YAxis leftAxis = binding.growthChart.getAxisLeft();
        leftAxis.setTextColor(onSurfaceVariant);
        leftAxis.setAxisLineColor(outlineVariant);
        leftAxis.setGridColor(outlineVariant);

        Legend legend = binding.growthChart.getLegend();
        legend.setTextColor(onSurface);

        binding.growthChart.getDescription().setEnabled(false);
        binding.growthChart.getAxisRight().setEnabled(false);
        binding.growthChart.animateX(1000);
        binding.growthChart.invalidate();
    }

    // --- HELPER CLASSES FOR LISTS ---
    static class TopItem {
        String name;
        double value;

        TopItem(String n, double v) {
            name = n;
            value = v;
        }
    }

    class TopListAdapter extends RecyclerView.Adapter<TopListAdapter.ViewHolder> {
        List<TopItem> items;
        NumberFormat format = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));

        TopListAdapter(List<TopItem> items) {
            this.items = items;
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
            TopItem item = items.get(position);
            holder.itemBinding.tvItemTitle.setText(
                    item.name != null ? item.name : getString(R.string.analytics_unknown_item));
            holder.itemBinding.tvItemValue.setText(format.format(item.value));
        }

        @Override
        public int getItemCount() {
            return items.size();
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
