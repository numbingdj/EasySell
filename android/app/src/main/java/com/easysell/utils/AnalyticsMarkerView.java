package com.easysell.utils;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;

import androidx.annotation.NonNull;

import com.easysell.R;
import com.easysell.databinding.MarkerAnalyticsChartBinding;
import com.github.mikephil.charting.components.MarkerView;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.highlight.Highlight;
import com.github.mikephil.charting.utils.MPPointF;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;

/**
 * Interactive MPAndroidChart tooltip marker showing the formatted revenue and date on touch.
 */
public class AnalyticsMarkerView extends MarkerView {

    private final MarkerAnalyticsChartBinding binding;
    private final List<String> xLabels;
    private final NumberFormat currencyFormat = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));
    private MPPointF offset;

    public AnalyticsMarkerView(@NonNull Context context, @NonNull List<String> xLabels) {
        super(context, R.layout.marker_analytics_chart);
        this.xLabels = xLabels;
        View root = findViewById(R.id.tvMarkerDate) != null ? this : null;
        if (root != null) {
            // Standard MarkerView inflates R.layout.marker_analytics_chart into child 0
            binding = MarkerAnalyticsChartBinding.bind(getChildAt(0));
        } else {
            binding = MarkerAnalyticsChartBinding.inflate(LayoutInflater.from(context), this, false);
        }
    }

    @Override
    public void refreshContent(Entry e, Highlight highlight) {
        int idx = Math.round(e.getX());
        String label = (idx >= 0 && idx < xLabels.size()) ? xLabels.get(idx) : "";
        binding.tvMarkerDate.setText(label);
        binding.tvMarkerValue.setText(currencyFormat.format(e.getY()));
        super.refreshContent(e, highlight);
    }

    @Override
    public MPPointF getOffset() {
        if (offset == null) {
            offset = new MPPointF(-(getWidth() / 2f), -getHeight() - 12f);
        }
        return offset;
    }
}
