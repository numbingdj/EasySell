package com.easysell;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.easysell.databinding.ActivityRewardsConfigBinding;
import com.easysell.databinding.DialogAddRewardBinding;
import com.easysell.databinding.ItemRewardBinding;
import com.easysell.paymentadmin.PaymentAdminRepository;
import com.easysell.paymentadmin.model.StoreClaimSyncResult;
import com.easysell.utils.EdgeToEdgeHelper;
import com.easysell.utils.MotionHelper;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.color.MaterialColors;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public class RewardsConfigActivity extends AppCompatActivity {

    private ActivityRewardsConfigBinding binding;
    private FirebaseFirestore db;
    private PaymentAdminRepository paymentAdminRepository;
    private String userId;
    private String storeHandle = "";

    private final List<Map<String, Object>> rewardItems = new ArrayList<>();
    private RewardAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdgeHelper.enableLight(this);
        super.onCreate(savedInstanceState);
        binding = ActivityRewardsConfigBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        EdgeToEdgeHelper.applyTopInsetPadding(binding.appBarLayout);
        EdgeToEdgeHelper.applyImeAndBottomInsetPadding(binding.saveFooter);

        db = FirebaseFirestore.getInstance();
        paymentAdminRepository = new PaymentAdminRepository();
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            finish();
            return;
        }
        userId = user.getUid();

        binding.toolbar.setNavigationOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
        binding.btnAddReward.setOnClickListener(v -> showAddRewardDialog());
        binding.btnSave.setOnClickListener(v -> saveConfig());
        MotionHelper.applyPressFeedback(binding.btnAddReward, binding.btnSave);

        setupRecyclerView();
        setupPreviewUpdater();
        setupSwipeRefresh();
        MotionHelper.startShimmer(binding.skeletonLoading.getRoot());
        binding.scrollContent.setVisibility(View.GONE);
        loadConfig();
    }

    private void setupSwipeRefresh() {
        binding.swipeRefresh.setColorSchemeColors(MaterialColors.getColor(
                binding.swipeRefresh, androidx.appcompat.R.attr.colorPrimary));
        binding.swipeRefresh.setOnRefreshListener(this::loadConfig);
    }

    private void setupRecyclerView() {
        adapter = new RewardAdapter(
                position -> {
                    if (position >= 0 && position < rewardItems.size()) {
                        rewardItems.remove(position);
                        submitRewardSnapshot();
                        updateEmptyState();
                    }
                },
                (position, active) -> {
                    if (position >= 0 && position < rewardItems.size()) {
                        rewardItems.get(position).put("active", active);
                    }
                }
        );
        binding.rvRewards.setLayoutManager(new LinearLayoutManager(this));
        binding.rvRewards.setAdapter(adapter);
        MotionHelper.configureRecyclerItemAnimator(binding.rvRewards);
    }

    private void submitRewardSnapshot() {
        List<Map<String, Object>> snapshot = new ArrayList<>(rewardItems.size());
        for (Map<String, Object> item : rewardItems) {
            snapshot.add(new HashMap<>(item));
        }
        adapter.submitList(snapshot);
    }

    private void setupPreviewUpdater() {
        binding.etPointsPerRupee.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {
                binding.tilPointsPerRupee.setError(null);
            }
            @Override
            public void afterTextChanged(Editable s) {
                updatePreview();
            }
        });
    }

    private void updatePreview() {
        try {
            String raw = binding.etPointsPerRupee.getText() != null
                    ? binding.etPointsPerRupee.getText().toString().trim() : "";
            double rate = Double.parseDouble(raw);
            int earned = (int) (1000 * rate);
            binding.tvPreview.setText(getString(R.string.rewards_example_preview_format, earned));
        } catch (NumberFormatException e) {
            binding.tvPreview.setText(R.string.rewards_example_preview_empty);
        }
    }

    private void loadConfig() {
        db.collection("users").document(userId).get()
                .addOnSuccessListener(doc -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (doc.exists()) {
                        String handle = doc.getString("storeHandle");
                        if (handle != null) {
                            storeHandle = handle.trim().toLowerCase(Locale.ROOT);
                        }
                        Double ppr = doc.getDouble("rewardsPointsPerRupee");
                        Long minR = doc.getLong("rewardsMinRedeem");
                        Long wb = doc.getLong("rewardsWelcomeBonus");
                        Boolean checkout = doc.getBoolean("rewardsAllowCheckoutRedeem");

                        if (ppr != null) binding.etPointsPerRupee.setText(String.valueOf(ppr));
                        if (minR != null) binding.etMinRedeem.setText(String.valueOf(minR));
                        if (wb != null) binding.etWelcomeBonus.setText(String.valueOf(wb));
                        binding.switchCheckoutRedeem.setChecked(checkout == null || checkout);

                        updatePreview();
                    }
                });

        // Load reward items
        db.collection("users").document(userId).collection("reward_items")
                .get()
                .addOnSuccessListener(snap -> {
                    if (isFinishing() || isDestroyed()) return;
                    rewardItems.clear();
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        if (d.getData() != null) {
                            Map<String, Object> item = new HashMap<>(d.getData());
                            item.put("id", d.getId());
                            rewardItems.add(item);
                        }
                    }
                    submitRewardSnapshot();
                    updateEmptyState();
                    binding.swipeRefresh.setRefreshing(false);
                    MotionHelper.stopShimmer(binding.skeletonLoading.getRoot());
                    MotionHelper.crossfade(binding.scrollContent, null);
                })
                .addOnFailureListener(e -> {
                    if (isFinishing() || isDestroyed()) return;
                    binding.swipeRefresh.setRefreshing(false);
                    MotionHelper.stopShimmer(binding.skeletonLoading.getRoot());
                    MotionHelper.crossfade(binding.scrollContent, null);
                    Toast.makeText(this, getString(R.string.rewards_load_items_failed, e.getMessage()), Toast.LENGTH_SHORT).show();
                });
    }

    private void saveConfig() {
        String pprStr = binding.etPointsPerRupee.getText() != null
                ? binding.etPointsPerRupee.getText().toString().trim() : "";
        String minStr = binding.etMinRedeem.getText() != null
                ? binding.etMinRedeem.getText().toString().trim() : "";
        String wbStr = binding.etWelcomeBonus.getText() != null
                ? binding.etWelcomeBonus.getText().toString().trim() : "";

        if (pprStr.isEmpty()) {
            binding.tilPointsPerRupee.setError(getString(R.string.rewards_error_rate_required));
            Toast.makeText(this, R.string.rewards_error_rate_required, Toast.LENGTH_SHORT).show();
            return;
        }

        Map<String, Object> config = new HashMap<>();
        try {
            config.put("rewardsPointsPerRupee", Double.parseDouble(pprStr));
            config.put("rewardsMinRedeem", minStr.isEmpty() ? 0 : Long.parseLong(minStr));
            config.put("rewardsWelcomeBonus", wbStr.isEmpty() ? 0 : Long.parseLong(wbStr));
        } catch (NumberFormatException e) {
            Toast.makeText(this, R.string.rewards_error_invalid_numbers, Toast.LENGTH_SHORT).show();
            return;
        }
        config.put("rewardsAllowCheckoutRedeem", binding.switchCheckoutRedeem.isChecked());

        binding.btnSave.setEnabled(false);
        binding.btnSave.setText(getString(R.string.rewards_saving));

        db.collection("users").document(userId).set(config, SetOptions.merge())
                .addOnSuccessListener(v -> {
                    if (isFinishing() || isDestroyed()) return;
                    saveRewardItems(config);
                })
                .addOnFailureListener(e -> {
                    if (isFinishing() || isDestroyed()) return;
                    binding.btnSave.setEnabled(true);
                    binding.btnSave.setText(getString(R.string.rewards_save_settings));
                    Toast.makeText(this, getString(R.string.rewards_save_failed, e.getMessage()), Toast.LENGTH_SHORT).show();
                });
    }

    private void saveRewardItems(Map<String, Object> config) {
        db.collection("users").document(userId).collection("reward_items")
                .get()
                .addOnSuccessListener(snap -> {
                    if (isFinishing() || isDestroyed()) return;
                    com.google.firebase.firestore.WriteBatch batch = db.batch();
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        batch.delete(d.getReference());
                    }

                    for (Map<String, Object> item : rewardItems) {
                        String id = (String) item.get("id");
                        if (id == null) id = UUID.randomUUID().toString();

                        Map<String, Object> data = new HashMap<>(item);
                        data.remove("id");

                        batch.set(
                                db.collection("users").document(userId)
                                        .collection("reward_items").document(id),
                                data
                        );
                    }

                    batch.commit()
                            .addOnSuccessListener(unused -> {
                                Map<String, Object> storeMeta = new HashMap<>();
                                storeMeta.put("rewardsPointsPerRupee", config.get("rewardsPointsPerRupee"));
                                storeMeta.put("rewardsAllowCheckoutRedeem", config.get("rewardsAllowCheckoutRedeem"));
                                paymentAdminRepository.syncCurrentSellerClaim(
                                        storeHandle,
                                        storeMeta,
                                        new PaymentAdminRepository.ResultCallback<StoreClaimSyncResult>() {
                                            @Override
                                            public void onSuccess(StoreClaimSyncResult data) {
                                                runOnUiThread(() -> {
                                                    if (isFinishing() || isDestroyed()) return;
                                                    binding.btnSave.setEnabled(true);
                                                    binding.btnSave.setText(getString(R.string.rewards_save_settings));
                                                    Toast.makeText(RewardsConfigActivity.this, R.string.rewards_saved_success, Toast.LENGTH_SHORT).show();
                                                    finish();
                                                });
                                            }

                                            @Override
                                            public void onError(String message, String code) {
                                                runOnUiThread(() -> {
                                                    if (isFinishing() || isDestroyed()) return;
                                                    binding.btnSave.setEnabled(true);
                                                    binding.btnSave.setText(getString(R.string.rewards_save_settings));
                                                    Toast.makeText(
                                                            RewardsConfigActivity.this,
                                                            getString(R.string.rewards_saved_sync_pending, message),
                                                            Toast.LENGTH_LONG
                                                    ).show();
                                                    finish();
                                                });
                                            }
                                        });
                            })
                            .addOnFailureListener(e -> {
                                if (isFinishing() || isDestroyed()) return;
                                binding.btnSave.setEnabled(true);
                                binding.btnSave.setText(getString(R.string.rewards_save_settings));
                                Toast.makeText(this, getString(R.string.rewards_save_items_failed, e.getMessage()), Toast.LENGTH_SHORT).show();
                            });
                })
                .addOnFailureListener(e -> {
                    if (isFinishing() || isDestroyed()) return;
                    binding.btnSave.setEnabled(true);
                    binding.btnSave.setText(getString(R.string.rewards_save_settings));
                    Toast.makeText(this, getString(R.string.rewards_load_items_failed, e.getMessage()), Toast.LENGTH_SHORT).show();
                });
    }

    private void showAddRewardDialog() {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        DialogAddRewardBinding dialogBinding = DialogAddRewardBinding.inflate(getLayoutInflater());
        dialog.setContentView(dialogBinding.getRoot());
        EdgeToEdgeHelper.applyImeAndBottomInsetPadding(dialogBinding.getRoot());
        try {
            dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        } catch (Exception ignored) {
        }

        MotionHelper.applyPressFeedback(dialogBinding.btnAddReward);

        final String[] selectedType = {"custom"};

        dialogBinding.etRewardTitle.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                dialogBinding.tilRewardTitle.setError(null);
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        dialogBinding.etRewardPoints.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                dialogBinding.tilRewardPoints.setError(null);
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        dialogBinding.chipGroupType.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            if (id == R.id.chip_custom) {
                selectedType[0] = "custom";
                MotionHelper.crossfade(null, dialogBinding.tilRewardValue);
            } else if (id == R.id.chip_percent_off) {
                selectedType[0] = "percent_off";
                dialogBinding.tilRewardValue.setHint(getString(R.string.rewards_dialog_hint_percent_off));
                MotionHelper.crossfade(dialogBinding.tilRewardValue, null);
            } else if (id == R.id.chip_flat_off) {
                selectedType[0] = "flat_off";
                dialogBinding.tilRewardValue.setHint(getString(R.string.rewards_dialog_hint_flat_off));
                MotionHelper.crossfade(dialogBinding.tilRewardValue, null);
            } else if (id == R.id.chip_free_shipping) {
                selectedType[0] = "free_shipping";
                MotionHelper.crossfade(null, dialogBinding.tilRewardValue);
            }
        });

        dialogBinding.btnAddReward.setOnClickListener(v -> {
            String title = dialogBinding.etRewardTitle.getText() != null
                    ? dialogBinding.etRewardTitle.getText().toString().trim() : "";
            String points = dialogBinding.etRewardPoints.getText() != null
                    ? dialogBinding.etRewardPoints.getText().toString().trim() : "";
            String desc = dialogBinding.etRewardDescription.getText() != null
                    ? dialogBinding.etRewardDescription.getText().toString().trim() : "";
            String valueStr = dialogBinding.etRewardValue.getText() != null
                    ? dialogBinding.etRewardValue.getText().toString().trim() : "";

            if (title.isEmpty()) {
                dialogBinding.tilRewardTitle.setError(getString(R.string.rewards_error_name_required));
                Toast.makeText(this, R.string.rewards_error_name_required, Toast.LENGTH_SHORT).show();
                return;
            }
            if (points.isEmpty()) {
                dialogBinding.tilRewardPoints.setError(getString(R.string.rewards_error_points_required));
                Toast.makeText(this, R.string.rewards_error_points_required, Toast.LENGTH_SHORT).show();
                return;
            }

            Map<String, Object> reward = new HashMap<>();
            reward.put("id", UUID.randomUUID().toString());
            reward.put("title", title);
            reward.put("description", desc);
            try {
                reward.put("pointsCost", Long.parseLong(points));
                reward.put("value", valueStr.isEmpty() ? 0.0 : Double.parseDouble(valueStr));
            } catch (NumberFormatException e) {
                Toast.makeText(this, R.string.rewards_error_invalid_points_value, Toast.LENGTH_SHORT).show();
                return;
            }
            reward.put("type", selectedType[0]);
            reward.put("active", true);

            rewardItems.add(reward);
            submitRewardSnapshot();
            updateEmptyState();
            dialog.dismiss();
        });

        dialog.show();
    }

    private void updateEmptyState() {
        if (rewardItems.isEmpty()) {
            MotionHelper.crossfade(binding.emptyRewards, binding.rvRewards);
        } else {
            MotionHelper.crossfade(binding.rvRewards, binding.emptyRewards);
        }
    }

    // --- Inner Adapter ---
    private static final DiffUtil.ItemCallback<Map<String, Object>> REWARD_DIFF =
            new DiffUtil.ItemCallback<Map<String, Object>>() {
                @Override
                public boolean areItemsTheSame(@NonNull Map<String, Object> oldItem, @NonNull Map<String, Object> newItem) {
                    return Objects.equals(oldItem.get("id"), newItem.get("id"));
                }

                @Override
                public boolean areContentsTheSame(@NonNull Map<String, Object> oldItem, @NonNull Map<String, Object> newItem) {
                    return Objects.equals(oldItem, newItem);
                }
            };

    static class RewardAdapter extends ListAdapter<Map<String, Object>, RewardAdapter.VH> {
        private final OnDeleteListener deleteListener;
        private final OnToggleListener toggleListener;

        interface OnDeleteListener { void onDelete(int position); }
        interface OnToggleListener { void onToggle(int position, boolean active); }

        RewardAdapter(OnDeleteListener del, OnToggleListener tog) {
            super(REWARD_DIFF);
            this.deleteListener = del;
            this.toggleListener = tog;
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            ItemRewardBinding itemBinding = ItemRewardBinding.inflate(
                    LayoutInflater.from(parent.getContext()), parent, false);
            return new VH(itemBinding);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            Map<String, Object> item = getItem(position);
            android.content.Context context = h.itemView.getContext();

            Object titleObj = item.get("title");
            h.itemBinding.tvRewardTitle.setText(titleObj != null
                    ? String.valueOf(titleObj)
                    : context.getString(R.string.rewards_item_untitled));

            String type = item.get("type") != null ? String.valueOf(item.get("type")) : "custom";
            int typeLabelRes;
            switch (type) {
                case "percent_off":
                    typeLabelRes = R.string.rewards_type_percent_label;
                    break;
                case "flat_off":
                    typeLabelRes = R.string.rewards_type_flat_label;
                    break;
                case "free_shipping":
                    typeLabelRes = R.string.rewards_type_shipping_label;
                    break;
                default:
                    typeLabelRes = R.string.rewards_type_custom_label;
                    break;
            }
            h.itemBinding.tvRewardType.setText(typeLabelRes);

            long pts = item.get("pointsCost") instanceof Number
                    ? ((Number) item.get("pointsCost")).longValue() : 0L;
            h.itemBinding.tvPointsCost.setText(context.getString(R.string.rewards_item_points_format, pts));

            String desc = item.get("description") != null ? String.valueOf(item.get("description")) : "";
            if (!desc.isEmpty()) {
                h.itemBinding.tvRewardDescription.setText(desc);
                h.itemBinding.tvRewardDescription.setVisibility(View.VISIBLE);
            } else {
                h.itemBinding.tvRewardDescription.setVisibility(View.GONE);
            }

            Boolean active = item.get("active") instanceof Boolean ? (Boolean) item.get("active") : Boolean.TRUE;
            h.itemBinding.switchActive.setOnCheckedChangeListener(null);
            h.itemBinding.switchActive.setChecked(Boolean.TRUE.equals(active));
            h.itemBinding.switchActive.setOnCheckedChangeListener((b, c) -> {
                int pos = h.getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) toggleListener.onToggle(pos, c);
            });

            h.itemBinding.btnDelete.setOnClickListener(v -> {
                int pos = h.getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) deleteListener.onDelete(pos);
            });
        }

        static class VH extends RecyclerView.ViewHolder {
            final ItemRewardBinding itemBinding;

            VH(ItemRewardBinding itemBinding) {
                super(itemBinding.getRoot());
                this.itemBinding = itemBinding;
                MotionHelper.applyPressFeedback(itemBinding.btnDelete);
            }
        }
    }
}
