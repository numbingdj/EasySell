package com.easysell;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.ArrayAdapter;
import android.widget.PopupMenu;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.bumptech.glide.Glide;
import com.easysell.databinding.ActivityOrderDetailBinding;
import com.easysell.utils.EdgeToEdgeHelper;
import com.easysell.utils.MotionHelper;
import com.easysell.utils.OrderPresentationHelper;
import com.easysell.viewmodel.OrderDetailViewModel;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;

import java.io.File;
import java.text.NumberFormat;
import java.util.Date;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class OrderDetailActivity extends AppCompatActivity {

    private static final String TAG = "OrderDetailActivity";
    private ActivityOrderDetailBinding binding;
    private FirebaseFirestore db;
    private String orderId;
    private String catalogueId;
    private OrderDetailItemAdapter itemAdapter;
    private List<OrderItem> orderItems;
    private DocumentReference orderRef;

    private Order currentOrder;
    private OrderDetailViewModel orderViewModel;
    private String currentStoreHandle = "";
    private String displayOrderId; // nested order ID (for display consistency)
    private String paymentOrderId; // payment root order ID (if this is a payment order)
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private final String[] statusOptions = { "Placed", "Processing", "Shipped", "Delivered", "Cancelled" };
    private String selectedStatus = statusOptions[0];

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdgeHelper.enableLight(this);
        binding = ActivityOrderDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        EdgeToEdgeHelper.applyTopInsetPadding(binding.appBarLayout);
        EdgeToEdgeHelper.applyBottomInsetPadding(binding.nestedScrollView);
        EdgeToEdgeHelper.applyBottomInsetPadding(binding.bottomActionsBar);

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle(R.string.order_detail_title);
        }

        db = FirebaseFirestore.getInstance();
        orderViewModel = new ViewModelProvider(this).get(OrderDetailViewModel.class);
        orderId = getIntent().getStringExtra("ORDER_ID");
        catalogueId = getIntent().getStringExtra("CATALOGUE_ID");

        if (orderId == null) {
            Toast.makeText(this, "Error: Missing Order ID", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        setupRecyclerView();
        setupStatusDropdown();
        loadOrderDetails();

        MotionHelper.applyPressFeedback(
                binding.btnUpdateStatus,
                binding.btnShareInvoice,
                binding.btnOpenPaymentManager
        );

        binding.btnUpdateStatus.setOnClickListener(v -> updateOrderStatus());
        binding.btnShareInvoice.setOnClickListener(v -> prepareAndShareInvoice());
        binding.btnOpenPaymentManager.setOnClickListener(v -> openPaymentManagerForCurrentOrder());
    }

    private void setupRecyclerView() {
        orderItems = new ArrayList<>();
        itemAdapter = new OrderDetailItemAdapter(orderItems);
        binding.recyclerOrderItems.setLayoutManager(new LinearLayoutManager(this));
        binding.recyclerOrderItems.setAdapter(itemAdapter);
        binding.recyclerOrderItems.setNestedScrollingEnabled(false);
        MotionHelper.configureRecyclerItemAnimator(binding.recyclerOrderItems);
    }

    private void setupStatusDropdown() {
        selectedStatus = statusOptions[0];
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, R.layout.spinner_dropdown_item, statusOptions);
        binding.dropdownStatus.setAdapter(adapter);
        binding.dropdownStatus.setText(selectedStatus, false);
        binding.dropdownStatus.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < statusOptions.length) {
                selectedStatus = statusOptions[position];
            }
        });
    }

    private String buildOrderCacheKey() {
        return (catalogueId != null ? catalogueId : "root") + ":" + (orderId != null ? orderId : "");
    }

    private void loadOrderDetails() {
        String cacheKey = buildOrderCacheKey();
        if (orderViewModel != null && orderViewModel.hasCachedOrder(cacheKey)) {
            this.orderRef = orderViewModel.getCachedOrderRef();
            this.displayOrderId = orderViewModel.getCachedDisplayOrderId();
            this.paymentOrderId = orderViewModel.getCachedPaymentOrderId();
            populateUI(orderViewModel.getCachedOrder());
            return;
        }
        if (catalogueId != null && !catalogueId.isEmpty()) {
            orderRef = db.collection("catalogues").document(catalogueId)
                    .collection("orders").document(orderId);
            fetchOrder(orderRef);
        } else {
            findOrderAndFetch();
        }
    }

    private void findOrderAndFetch() {
        boolean isPaymentOrder = getIntent().getBooleanExtra("IS_PAYMENT_ORDER", false);
        
        if (isPaymentOrder) {
            loadPaymentOrderDirect();
        } else {
            // Catalogue order: requires catalogueId to fetch directly
            // Cannot use collectionGroup(documentId) as it requires full path
            Toast.makeText(this, "Error: Catalogue ID is required for catalogue orders. Please pass it via Intent.", Toast.LENGTH_LONG).show();
            Log.e(TAG, "Catalogue order requested without catalogueId. Use loadOrderDetails() with catalogueId set.");
            finish();
        }
    }

    private void loadPaymentOrderDirect() {
        db.collection("orders").document(orderId).get()
                .addOnSuccessListener(doc -> {
                    if (doc.exists()) {
                        orderRef = doc.getReference();
                        paymentOrderId = doc.getId(); // store payment order id
                        Order order = doc.toObject(Order.class);
                        if (order != null) {
                            order.setId(doc.getId());
                            // Try to find a linked nested catalogue order by paymentOrderId
                            db.collectionGroup("orders")
                                    .whereEqualTo("paymentOrderId", orderId)
                                    .limit(1)
                                    .get()
                                    .addOnSuccessListener((QuerySnapshot snapshots) -> {
                                        if (snapshots != null && !snapshots.isEmpty()) {
                                            DocumentSnapshot nested = snapshots.getDocuments().get(0);
                                            // fetch full nested document (to ensure all fields)
                                            nested.getReference().get()
                                                    .addOnSuccessListener(ns -> {
                                                        if (ns.exists()) {
                                                            Order nestedOrder = ns.toObject(Order.class);
                                                            if (nestedOrder != null) {
                                                                nestedOrder.setId(ns.getId());
                                                                displayOrderId = ns.getId(); // use nested order id for display
                                                                Order merged = mergeOrders(order, nestedOrder);
                                                                // prefer nested document reference for future updates
                                                                orderRef = ns.getReference();
                                                                populateUI(merged);
                                                                return;
                                                            }
                                                        }
                                                        // fallback to payment-only order
                                                        displayOrderId = paymentOrderId; // no nested order found, use payment id
                                                        populateUI(order);
                                                    })
                                                    .addOnFailureListener(e -> {
                                                        Log.w(TAG, "Failed to fetch nested order doc; showing payment-only order", e);
                                                        displayOrderId = paymentOrderId;
                                                        populateUI(order);
                                                    });
                                        } else {
                                            // no linked nested order found
                                            displayOrderId = paymentOrderId;
                                            populateUI(order);
                                        }
                                    })
                                    .addOnFailureListener(e -> {
                                        // collectionGroup may be blocked by rules for some stores; fallback
                                        Log.w(TAG, "collectionGroup lookup for paymentOrderId failed, falling back to payment doc", e);
                                        displayOrderId = paymentOrderId;
                                        populateUI(order);
                                    });
                        }
                    } else {
                        Toast.makeText(this, "Order not found.", Toast.LENGTH_SHORT).show();
                        Log.w(TAG, "Payment order document not found: " + orderId);
                    }
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Failed to load payment order", e);
                    Toast.makeText(this, "Failed to load order.", Toast.LENGTH_LONG).show();
                });
    }

    private Order mergeOrders(Order paymentOrder, Order nestedOrder) {
        if (nestedOrder == null) return paymentOrder;
        // Start with nested order (has items, shipping etc.) and copy payment fields onto it
        Order merged = nestedOrder;
        // copy payment-specific fields
        if (paymentOrder.getBucketId() != null) merged.setBucketId(paymentOrder.getBucketId());
        if (paymentOrder.getUniquePayableAmount() != null) merged.setUniquePayableAmount(paymentOrder.getUniquePayableAmount());
        if (paymentOrder.getPaymentStatus() != null) merged.setPaymentStatus(paymentOrder.getPaymentStatus());
        if (paymentOrder.getUtrNumber() != null) merged.setUtrNumber(paymentOrder.getUtrNumber());
        // orderAmount is a primitive double; treat <= 0 as 'missing' and prefer payment's positive value
        if (paymentOrder.getOrderAmount() > 0d && merged.getOrderAmount() <= 0d) {
            merged.setOrderAmount(paymentOrder.getOrderAmount());
        }
        if (paymentOrder.getCreatedAt() != null) merged.setCreatedAt(paymentOrder.getCreatedAt());
        return merged;
    }

    private void fetchOrder(DocumentReference ref) {
        ref.get().addOnSuccessListener(documentSnapshot -> {
            if (documentSnapshot.exists()) {
                Order order = documentSnapshot.toObject(Order.class);
                if (order != null) {
                    order.setId(documentSnapshot.getId());
                    displayOrderId = documentSnapshot.getId(); // set display ID for catalogue orders
                    populateUI(order);
                }
            } else {
                findOrderAndFetch();
            }
        }).addOnFailureListener(e -> {
            Log.e(TAG, "Fetch failed", e);
            findOrderAndFetch();
        });
    }

    private void populateUI(Order order) {
        this.currentOrder = order;
        if (orderViewModel != null) {
            orderViewModel.setCachedOrder(buildOrderCacheKey(), order, orderRef, displayOrderId, paymentOrderId);
        }
        // Use displayOrderId if set (from payment lookup), otherwise use order.getId()
        String idToDisplay = (displayOrderId != null && !displayOrderId.isEmpty()) ? displayOrderId : order.getId();
        String displayId = idToDisplay.length() > 8 ? idToDisplay.substring(0, 8).toUpperCase(Locale.ROOT) : idToDisplay;
        String idLabel = (paymentOrderId != null && !paymentOrderId.isEmpty() && !paymentOrderId.equals(idToDisplay))
                ? ("#ORD-" + displayId + " (Payment: " + (paymentOrderId.length() > 6 ? paymentOrderId.substring(0, 6) : paymentOrderId) + ")")
                : ("#ORD-" + displayId);
        binding.textOrderId.setText(idLabel);

        // Use resolved date that covers both catalogue orders (orderDate) and payment orders (createdAt)
        Date resolvedDate = order.getResolvedDate();
        if (resolvedDate != null) {
            SimpleDateFormat sdf = new SimpleDateFormat("MMM dd, yyyy • hh:mm a", Locale.getDefault());
            binding.textOrderDate.setText(sdf.format(resolvedDate));
        } else {
            binding.textOrderDate.setText(R.string.order_date_unavailable);
        }

        String currentStatus = OrderPresentationHelper.formatOrderStatusLabel(order.getStatus());
        binding.statusBadge.setText(currentStatus);
        setStatusStyle(currentStatus);
        updateFulfillmentTimeline(currentStatus);

        String matchedStatus = null;
        for (String option : statusOptions) {
            if (option.equalsIgnoreCase(currentStatus)) {
                matchedStatus = option;
                break;
            }
        }
        selectedStatus = matchedStatus != null ? matchedStatus : statusOptions[0];
        binding.dropdownStatus.setText(selectedStatus, false);

        if (order.getShippingAddress() != null) {
            Order.ShippingAddress addr = order.getShippingAddress();
            String customerName = addr.getName() != null ? addr.getName() : "Guest";
            binding.textCustomerName.setText(customerName);
            String phone = addr.getPhone() != null ? addr.getPhone() : "N/A";
            binding.textCustomerPhone.setText(phone);
            if (!phone.equals("N/A")) {
                enablePhoneRow(phone);
            } else {
                disablePhoneRow();
            }
            String fullAddress = OrderPresentationHelper.formatShippingAddress(
                    addr.getAddress(),
                    addr.getCity(),
                    addr.getPincode()
            );
            binding.textShippingAddress.setText(fullAddress);
            if (!fullAddress.isEmpty()) {
                enableAddressRow(fullAddress);
            } else {
                disableAddressRow();
            }

            setupCustomerNameNavigation(order, customerName, phone);
        } else {
            // No shipping address available. Try to resolve customer name from user profile if present.
            binding.textShippingAddress.setText(R.string.order_address_unavailable);
            disableAddressRow();
            disablePhoneRow();
            String userIdFallback = order.getUserId();
            if (userIdFallback != null && !userIdFallback.trim().isEmpty()) {
                binding.textCustomerName.setText(R.string.order_customer_loading);
                db.collection("users").document(userIdFallback.trim()).get()
                        .addOnSuccessListener(doc -> {
                            if (isFinishing() || isDestroyed()) return;
                            if (doc.exists()) {
                                String name = doc.getString("displayName");
                                String phone = doc.getString("phone");
                                binding.textCustomerName.setText(name != null && !name.trim().isEmpty() ? name : getString(R.string.customer_default_name));
                                if (phone != null && !phone.trim().isEmpty()) {
                                    binding.textCustomerPhone.setText(phone);
                                    enablePhoneRow(phone);
                                } else {
                                    disablePhoneRow();
                                }
                                setupCustomerNameNavigation(order, name != null ? name : getString(R.string.customer_default_name), phone);
                            } else {
                                String unknownName = getString(R.string.order_customer_unknown);
                                binding.textCustomerName.setText(unknownName);
                                setupCustomerNameNavigation(order, unknownName, null);
                            }
                        })
                        .addOnFailureListener(e -> {
                            if (isFinishing() || isDestroyed()) return;
                            Log.w(TAG, "Failed to fetch user profile for name fallback", e);
                            String unknownName = getString(R.string.order_customer_unknown);
                            binding.textCustomerName.setText(unknownName);
                            setupCustomerNameNavigation(order, unknownName, null);
                        });
            } else {
                String unknownName = getString(R.string.order_customer_unknown);
                binding.textCustomerName.setText(unknownName);
                setupCustomerNameNavigation(order, unknownName, null);
            }
        }

        resolveStoreHandle(order);

        if (order.getTransportName() != null && !order.getTransportName().trim().isEmpty()) {
            binding.rowTransport.setVisibility(View.VISIBLE);
            binding.textTransportName.setText(order.getTransportName());
        } else {
            binding.rowTransport.setVisibility(View.GONE);
        }

        boolean isWithBill = "withBill".equalsIgnoreCase(order.getBillingType());
        if (isWithBill) {
            binding.textBillingType.setText(R.string.order_label_gst_invoice);
            binding.textBillingType.setVisibility(View.VISIBLE);
            binding.textBillingType.setBackgroundResource(R.drawable.bg_chip_blue);
            binding.textBillingType.setTextColor(ContextCompat.getColor(this, R.color.md_theme_onInfoContainer));
        } else {
            binding.textBillingType.setText(R.string.order_label_no_bill);
            binding.textBillingType.setVisibility(View.VISIBLE);
            binding.textBillingType.setBackgroundResource(R.drawable.bg_chip_gray);
            binding.textBillingType.setTextColor(ContextCompat.getColor(this, R.color.md_theme_onSurfaceVariant));
        }

        NumberFormat currencyFormat = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));
        String paymentStatus = order.getResolvedPaymentStatus();
        if (paymentStatus == null || paymentStatus.trim().isEmpty()) {
            binding.textPaymentStatusBadge.setText(R.string.order_payment_status_unavailable);
        } else {
            binding.textPaymentStatusBadge.setText(formatPaymentStatusLabel(paymentStatus));
        }
        setPaymentStatusStyle(paymentStatus);

        String utrNumber = order.getResolvedUtrNumber();
        binding.textPaymentUtr.setText((utrNumber != null && !utrNumber.trim().isEmpty()) ? utrNumber : "-");
        binding.textPaymentPayableAmount.setText(currencyFormat.format(order.getResolvedPayableAmount()));

        // Some payment orders may not have orderSubtotal/orderTax populated — fallback to orderAmount or resolved payable
        double subtotal = order.getOrderSubtotal();
        if (subtotal <= 0d) {
            subtotal = order.getOrderAmount() > 0d ? order.getOrderAmount() : order.getResolvedPayableAmount();
        }
        binding.textSubtotal.setText(currencyFormat.format(subtotal));

        double rewardDiscount = order.getRewardDiscount();
        Order.RewardRedeemed redeemedReward = order.getRewardRedeemed();
        if (rewardDiscount > 0) {
            binding.rowRewardDiscount.setVisibility(View.VISIBLE);
            binding.textRewardDiscount.setText(getString(R.string.order_reward_discount_format, currencyFormat.format(rewardDiscount)));
            if (redeemedReward != null && redeemedReward.getTitle() != null && !redeemedReward.getTitle().trim().isEmpty()) {
                StringBuilder rewardLabel = new StringBuilder(redeemedReward.getTitle().trim());
                if (redeemedReward.getType() != null && !redeemedReward.getType().trim().isEmpty()) {
                    rewardLabel.append(" • ").append(redeemedReward.getType().replace('_', ' '));
                }
                binding.textRewardLabel.setText(rewardLabel.toString());
                binding.textRewardLabel.setVisibility(View.VISIBLE);
            } else {
                binding.textRewardLabel.setVisibility(View.GONE);
            }
        } else {
            binding.rowRewardDiscount.setVisibility(View.GONE);
        }

        if (isWithBill || order.getOrderTax() > 0) {
            binding.rowTax.setVisibility(View.VISIBLE);
            binding.textTax.setText(getString(R.string.order_tax_format, currencyFormat.format(order.getOrderTax())));
        } else {
            binding.rowTax.setVisibility(View.GONE);
        }

        double totalAmount = order.getTotalAmount();
        if (totalAmount <= 0d) {
            // Prefer resolved payable amount for payment orders
            totalAmount = order.getResolvedPayableAmount();
        }
        binding.textTotalAmount.setText(currencyFormat.format(totalAmount));

        if (order.getItems() != null) {
            itemAdapter.updateItems(order.getItems());
        }
    }

    private void resolveStoreHandle(Order order) {
        if (order == null) {
            currentStoreHandle = "";
            return;
        }

        // Payment order documents carry storeHandle directly
        String directHandle = order.getStoreHandle();
        if (directHandle != null && !directHandle.trim().isEmpty()) {
            currentStoreHandle = directHandle.trim().toLowerCase(Locale.ROOT);
            return;
        }

        // Catalogue orders: resolve via seller's user profile
        if (order.getSellerId() == null || order.getSellerId().trim().isEmpty()) {
            currentStoreHandle = "";
            return;
        }

        db.collection("users").document(order.getSellerId().trim()).get()
                .addOnSuccessListener(snapshot -> {
                    String storeHandle = snapshot.getString("storeHandle");
                    currentStoreHandle = storeHandle != null ? storeHandle.trim().toLowerCase(Locale.ROOT) : "";
                });
    }

    private void openPaymentManagerForCurrentOrder() {
        if (currentOrder == null) {
            Toast.makeText(this, "Order not loaded.", Toast.LENGTH_SHORT).show();
            return;
        }

        if (currentStoreHandle == null || currentStoreHandle.trim().isEmpty()) {
            Toast.makeText(this, "Loading payment manager context...", Toast.LENGTH_SHORT).show();
            resolveStoreHandle(currentOrder);
            return;
        }

        String paymentOrderId = currentOrder.getPaymentOrderId();
        if (paymentOrderId == null || paymentOrderId.trim().isEmpty()) {
            Toast.makeText(this, "This order does not have a payment record.", Toast.LENGTH_SHORT).show();
            return;
        }

        // Open PaymentDetailActivity with the payment order ID
        Intent intent = new Intent(this, PaymentDetailActivity.class);
        intent.putExtra(PaymentDetailActivity.EXTRA_ORDER_ID, paymentOrderId);
        intent.putExtra(PaymentDetailActivity.EXTRA_STORE_HANDLE, currentStoreHandle);
        if (currentOrder.getBucketId() != null && !currentOrder.getBucketId().trim().isEmpty()) {
            intent.putExtra(PaymentDetailActivity.EXTRA_BUCKET_ID, currentOrder.getBucketId());
        }
        MotionHelper.startActivityTransition(this, intent);
    }

    private void enablePhoneRow(String phone) {
        binding.textCustomerPhone.setTextColor(ContextCompat.getColor(this, R.color.md_theme_primary));
        binding.rowCustomerPhone.setClickable(true);
        binding.rowCustomerPhone.setFocusable(true);
        binding.rowCustomerPhone.setOnClickListener(v -> showPhoneOptions(v, phone));
        binding.chevronCustomerPhone.setVisibility(View.VISIBLE);
        binding.textPhoneHint.setVisibility(View.VISIBLE);
    }

    private void disablePhoneRow() {
        binding.textCustomerPhone.setTextColor(ContextCompat.getColor(this, R.color.md_theme_onSurface));
        binding.rowCustomerPhone.setClickable(false);
        binding.rowCustomerPhone.setFocusable(false);
        binding.rowCustomerPhone.setOnClickListener(null);
        binding.chevronCustomerPhone.setVisibility(View.GONE);
        binding.textPhoneHint.setVisibility(View.GONE);
    }

    private void enableAddressRow(String fullAddress) {
        binding.rowShippingAddress.setClickable(true);
        binding.rowShippingAddress.setFocusable(true);
        binding.rowShippingAddress.setOnClickListener(v -> showAddressOptions(v, fullAddress));
        binding.chevronShippingAddress.setVisibility(View.VISIBLE);
        binding.textAddressHint.setVisibility(View.VISIBLE);
    }

    private void disableAddressRow() {
        binding.rowShippingAddress.setClickable(false);
        binding.rowShippingAddress.setFocusable(false);
        binding.rowShippingAddress.setOnClickListener(null);
        binding.chevronShippingAddress.setVisibility(View.GONE);
        binding.textAddressHint.setVisibility(View.GONE);
    }

    private void showPhoneOptions(View v, String phoneNumber) {
        PopupMenu popup = new PopupMenu(this, v);
        popup.getMenu().add("Call Customer");
        popup.getMenu().add("Chat on WhatsApp");
        popup.setOnMenuItemClickListener(item -> {
            if (item.getTitle().equals("Call Customer")) {
                Intent intent = new Intent(Intent.ACTION_DIAL);
                intent.setData(Uri.parse("tel:" + phoneNumber));
                startActivity(intent);
            } else if (item.getTitle().equals("Chat on WhatsApp")) {
                String cleanNumber = phoneNumber.replace("+", "").replace(" ", "").replace("-", "");
                if (!cleanNumber.startsWith("91") && cleanNumber.length() == 10)
                    cleanNumber = "91" + cleanNumber;
                Intent intent = new Intent(Intent.ACTION_VIEW);
                intent.setData(Uri.parse("https://wa.me/" + cleanNumber));
                startActivity(intent);
            }
            return true;
        });
        popup.show();
    }

    private void setupCustomerNameNavigation(Order order, String customerName, String customerPhone) {
        String customerUserId = order != null && order.getUserId() != null ? order.getUserId().trim() : "";
        if (customerUserId.isEmpty()) {
            binding.rowCustomerName.setClickable(false);
            binding.rowCustomerName.setFocusable(false);
            binding.rowCustomerName.setOnClickListener(null);
            binding.chevronCustomerName.setVisibility(View.GONE);
            binding.textCustomerHint.setVisibility(View.GONE);
            binding.textCustomerName.setTextColor(ContextCompat.getColor(this, R.color.md_theme_onSurface));
            return;
        }

        binding.textCustomerName.setTextColor(ContextCompat.getColor(this, R.color.md_theme_primary));
        binding.chevronCustomerName.setVisibility(View.VISIBLE);
        binding.textCustomerHint.setVisibility(View.VISIBLE);
        binding.rowCustomerName.setClickable(true);
        binding.rowCustomerName.setFocusable(true);
        binding.rowCustomerName.setOnClickListener(v -> {
            Intent intent = new Intent(this, CustomerDetailsActivity.class);
            intent.putExtra(CustomerDetailsActivity.EXTRA_CUSTOMER_USER_ID, customerUserId);
            intent.putExtra(CustomerDetailsActivity.EXTRA_CUSTOMER_NAME_FALLBACK, customerName);
            intent.putExtra(CustomerDetailsActivity.EXTRA_CUSTOMER_PHONE_FALLBACK, customerPhone);
            MotionHelper.startActivityTransition(this, intent);
        });
    }

    private void showAddressOptions(View v, String address) {
        PopupMenu popup = new PopupMenu(this, v);
        popup.getMenu().add("View on Google Maps");
        popup.getMenu().add("Copy Address");
        popup.setOnMenuItemClickListener(item -> {
            if (item.getTitle().equals("View on Google Maps")) {
                Uri gmmIntentUri = Uri.parse("geo:0,0?q=" + Uri.encode(address));
                Intent mapIntent = new Intent(Intent.ACTION_VIEW, gmmIntentUri);
                mapIntent.setPackage("com.google.android.apps.maps");
                if (mapIntent.resolveActivity(getPackageManager()) != null)
                    startActivity(mapIntent);
                else
                    startActivity(new Intent(Intent.ACTION_VIEW,
                            Uri.parse("https://www.google.com/maps/search/?api=1&query=" + Uri.encode(address))));
            } else if (item.getTitle().equals("Copy Address")) {
                ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                ClipData clip = ClipData.newPlainText("Shipping Address", address);
                clipboard.setPrimaryClip(clip);
                Toast.makeText(this, "Address copied", Toast.LENGTH_SHORT).show();
            }
            return true;
        });
        popup.show();
    }

    // --- UPDATED PDF & SHARE LOGIC ---

    private void prepareAndShareInvoice() {
        if (currentOrder == null) {
            Toast.makeText(this, "Order not loaded.", Toast.LENGTH_SHORT).show();
            return;
        }

        String userId;
        if (FirebaseAuth.getInstance().getCurrentUser() != null) {
            userId = FirebaseAuth.getInstance().getCurrentUser().getUid();
        } else {
            Toast.makeText(this, "Login required to share.", Toast.LENGTH_SHORT).show();
            return;
        }

        binding.btnShareInvoice.setEnabled(false);
        binding.btnShareInvoice.setText(R.string.order_action_fetching_invoice);
        Toast.makeText(this, "Preparing Invoice...", Toast.LENGTH_SHORT).show();

        executor.execute(() -> {
            try {
                // 1. Fetch Seller Profile from Firestore
                DocumentSnapshot userDoc = Tasks.await(db.collection("users").document(userId).get());
                SellerProfile profile = userDoc.exists() ? userDoc.toObject(SellerProfile.class) : new SellerProfile();

                // 2. Download Logo and Signature if available
                Bitmap logoBitmap = null;
                Bitmap signatureBitmap = null;

                if (profile != null) {
                    if (profile.getProfileImageUrl() != null && !profile.getProfileImageUrl().isEmpty()) {
                        try {
                            logoBitmap = Glide.with(getApplicationContext())
                                    .asBitmap()
                                    .load(profile.getProfileImageUrl())
                                    .submit()
                                    .get();
                        } catch (Exception e) {
                            Log.e(TAG, "Failed to load logo", e);
                        }
                    }

                    if (profile.getSignatureImageUrl() != null && !profile.getSignatureImageUrl().isEmpty()) {
                        try {
                            signatureBitmap = Glide.with(getApplicationContext())
                                    .asBitmap()
                                    .load(profile.getSignatureImageUrl())
                                    .submit()
                                    .get();
                        } catch (Exception e) {
                            Log.e(TAG, "Failed to load signature", e);
                        }
                    }
                }

                // 3. Download Product Images
                Map<String, Bitmap> imageCache = new HashMap<>();
                if (currentOrder.getItems() != null) {
                    for (OrderItem item : currentOrder.getItems()) {
                        String url = item.getImageUrl();
                        if (url != null && !url.isEmpty() && !imageCache.containsKey(url)) {
                            try {
                                Bitmap bitmap = Glide.with(getApplicationContext())
                                        .asBitmap()
                                        .load(url)
                                        .submit()
                                        .get();
                                imageCache.put(url, bitmap);
                            } catch (Exception e) {
                                Log.e(TAG, "Failed to load item image: " + url, e);
                            }
                        }
                    }
                }

                // 4. Generate PDF with all data
                // Need final versions for lambda
                SellerProfile finalProfile = profile;
                Bitmap finalLogo = logoBitmap;
                Bitmap finalSign = signatureBitmap;

                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    File pdfFile = PdfGenerator.generateInvoice(
                            OrderDetailActivity.this,
                            currentOrder,
                            imageCache,
                            finalProfile,
                            finalLogo,
                            finalSign);

                    binding.btnShareInvoice.setEnabled(true);
                    binding.btnShareInvoice.setText(R.string.order_action_share_invoice);

                    if (pdfFile != null && pdfFile.exists()) {
                        sharePdfFile(pdfFile);
                    } else {
                        Toast.makeText(OrderDetailActivity.this, "Failed to generate PDF.", Toast.LENGTH_SHORT).show();
                    }
                });

            } catch (Exception e) {
                Log.e(TAG, "Error generating invoice data", e);
                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    binding.btnShareInvoice.setEnabled(true);
                    binding.btnShareInvoice.setText(R.string.order_action_share_invoice);
                    Toast.makeText(OrderDetailActivity.this, "Error preparing invoice: " + e.getMessage(),
                            Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private void sharePdfFile(File file) {
        try {
            Uri uri = FileProvider.getUriForFile(
                    this,
                    getApplicationContext().getPackageName() + ".provider",
                    file);

            String orderIdText = currentOrder.getId() != null ? currentOrder.getId().toUpperCase(Locale.ROOT) : "N/A";
            StringBuilder msg = new StringBuilder();
            msg.append("Invoice for Order #").append(orderIdText).append("\n\n");
            NumberFormat currency = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));
            msg.append("Total Amount: ").append(currency.format(currentOrder.getTotalAmount())).append("\n");
            msg.append("Please find the invoice attached.");

            ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData clip = ClipData.newPlainText("Invoice Message", msg.toString());
            clipboard.setPrimaryClip(clip);
            Toast.makeText(this, "Message copied! Paste it in WhatsApp.", Toast.LENGTH_LONG).show();

            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("application/pdf");
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            intent.putExtra(Intent.EXTRA_SUBJECT, "Invoice - #" + currentOrder.getId());
            intent.putExtra(Intent.EXTRA_TEXT, msg.toString());
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, "Share Invoice"));
        } catch (Exception e) {
            Log.e(TAG, "Error sharing file", e);
            Toast.makeText(this, "Error sharing file.", Toast.LENGTH_SHORT).show();
        }
    }

    private void updateOrderStatus() {
        if (orderRef == null) {
            Toast.makeText(this, "Order reference not loaded yet.", Toast.LENGTH_SHORT).show();
            return;
        }
        String newStatus = selectedStatus;
        if (newStatus == null || newStatus.trim().isEmpty()) {
            String dropdownText = binding.dropdownStatus.getText() != null
                    ? binding.dropdownStatus.getText().toString().trim()
                    : "";
            newStatus = dropdownText.isEmpty() ? statusOptions[0] : dropdownText;
        }
        final String resolvedStatus = newStatus;
        binding.btnUpdateStatus.setEnabled(false);
        binding.btnUpdateStatus.setText(R.string.order_action_updating);

        orderRef.update("status", resolvedStatus)
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(this, "Status updated!", Toast.LENGTH_SHORT).show();
                    selectedStatus = resolvedStatus;
                    if (currentOrder != null) {
                        currentOrder.setStatus(resolvedStatus);
                    }
                    animateStatusBadgeUpdate(resolvedStatus);
                    binding.btnUpdateStatus.setEnabled(true);
                    binding.btnUpdateStatus.setText(R.string.order_action_update);
                })
                .addOnFailureListener(e -> {
                    Toast.makeText(this, "Update failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    binding.btnUpdateStatus.setEnabled(true);
                    binding.btnUpdateStatus.setText(R.string.order_action_update);
                });
    }

    private void setStatusStyle(String status) {
        int bgRes = R.drawable.bg_chip_gray;
        int colorRes = R.color.md_theme_onSurfaceVariant;
        if (status != null) {
            switch (status.toLowerCase(Locale.ROOT)) {
                case "placed":
                case "pending":
                    bgRes = R.drawable.bg_chip_blue;
                    colorRes = R.color.md_theme_onInfoContainer;
                    break;
                case "processing":
                case "shipped":
                    bgRes = R.drawable.bg_chip_orange;
                    colorRes = R.color.md_theme_onWarningContainer;
                    break;
                case "delivered":
                case "completed":
                    bgRes = R.drawable.bg_chip_green;
                    colorRes = R.color.md_theme_onTertiaryContainer;
                    break;
                case "cancelled":
                case "failed":
                    bgRes = R.drawable.bg_chip_red;
                    colorRes = R.color.md_theme_onErrorContainer;
                    break;
            }
        }
        binding.statusBadge.setBackgroundResource(bgRes);
        binding.statusBadge.setTextColor(ContextCompat.getColor(this, colorRes));
    }

    private void animateStatusBadgeUpdate(String newStatus) {
        if (!MotionHelper.areAnimationsEnabled(this)) {
            binding.statusBadge.setText(newStatus);
            setStatusStyle(newStatus);
            updateFulfillmentTimeline(newStatus);
            return;
        }
        binding.statusBadge.animate().cancel();
        binding.statusBadge.animate()
                .alpha(0.3f)
                .scaleX(0.94f)
                .scaleY(0.94f)
                .setDuration(100)
                .withEndAction(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    binding.statusBadge.setText(newStatus);
                    setStatusStyle(newStatus);
                    updateFulfillmentTimeline(newStatus);
                    MotionHelper.hapticConfirm(binding.statusBadge);
                    binding.statusBadge.animate()
                            .alpha(1f)
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(160)
                            .start();
                })
                .start();
    }

    private void updateFulfillmentTimeline(String status) {
        int stage = OrderPresentationHelper.resolveTimelineStage(status);
        if (stage == OrderPresentationHelper.STAGE_CANCELLED) {
            MotionHelper.crossfade(binding.timelineCancelledNote, binding.fulfillmentTimelineRow);
            return;
        }
        MotionHelper.crossfade(binding.fulfillmentTimelineRow, binding.timelineCancelledNote);

        int primary = ContextCompat.getColor(this, R.color.md_theme_primary);
        int muted = ContextCompat.getColor(this, R.color.md_theme_onSurfaceVariant);
        int lineOff = ContextCompat.getColor(this, R.color.md_theme_outlineVariant);

        binding.timelineDot1.setBackgroundResource(stage >= OrderPresentationHelper.STAGE_PLACED ? R.drawable.bg_step_active : R.drawable.bg_step_inactive);
        binding.timelineDot2.setBackgroundResource(stage >= OrderPresentationHelper.STAGE_PROCESSING ? R.drawable.bg_step_active : R.drawable.bg_step_inactive);
        binding.timelineDot3.setBackgroundResource(stage >= OrderPresentationHelper.STAGE_SHIPPED ? R.drawable.bg_step_active : R.drawable.bg_step_inactive);
        binding.timelineDot4.setBackgroundResource(stage >= OrderPresentationHelper.STAGE_DELIVERED ? R.drawable.bg_step_active : R.drawable.bg_step_inactive);

        binding.timelineDot1.setImageResource(stage >= OrderPresentationHelper.STAGE_PLACED ? R.drawable.ic_check : 0);
        binding.timelineDot2.setImageResource(stage >= OrderPresentationHelper.STAGE_PROCESSING ? R.drawable.ic_check : 0);
        binding.timelineDot3.setImageResource(stage >= OrderPresentationHelper.STAGE_SHIPPED ? R.drawable.ic_check : 0);
        binding.timelineDot4.setImageResource(stage >= OrderPresentationHelper.STAGE_DELIVERED ? R.drawable.ic_check : 0);

        binding.timelineLabel1.setTextColor(stage >= OrderPresentationHelper.STAGE_PLACED ? primary : muted);
        binding.timelineLabel2.setTextColor(stage >= OrderPresentationHelper.STAGE_PROCESSING ? primary : muted);
        binding.timelineLabel3.setTextColor(stage >= OrderPresentationHelper.STAGE_SHIPPED ? primary : muted);
        binding.timelineLabel4.setTextColor(stage >= OrderPresentationHelper.STAGE_DELIVERED ? primary : muted);

        binding.timelineLine1.setBackgroundColor(stage >= OrderPresentationHelper.STAGE_PROCESSING ? primary : lineOff);
        binding.timelineLine2.setBackgroundColor(stage >= OrderPresentationHelper.STAGE_SHIPPED ? primary : lineOff);
        binding.timelineLine3.setBackgroundColor(stage >= OrderPresentationHelper.STAGE_DELIVERED ? primary : lineOff);
    }

    private String formatPaymentStatusLabel(String status) {
        return OrderPresentationHelper.formatPaymentStatusLabel(status);
    }

    private void setPaymentStatusStyle(String status) {
        int bgRes = R.drawable.bg_chip_gray;
        int colorRes = R.color.md_theme_onSurfaceVariant;

        String normalized = status != null ? status.trim().toUpperCase(Locale.ROOT) : "";
        switch (normalized) {
            case "PENDING":
            case "UTR_SUBMITTED":
            case "PAYMENT_UNDER_REVIEW":
                bgRes = R.drawable.bg_chip_orange;
                colorRes = R.color.md_theme_onWarningContainer;
                break;
            case "RECONCILED":
                bgRes = R.drawable.bg_chip_green;
                colorRes = R.color.md_theme_onTertiaryContainer;
                break;
            case "DISPUTED":
                bgRes = R.drawable.bg_chip_red;
                colorRes = R.color.md_theme_onErrorContainer;
                break;
            case "EXPIRED":
            case "CANCELLED_BY_BUYER":
                bgRes = R.drawable.bg_chip_gray;
                colorRes = R.color.md_theme_onSurfaceVariant;
                break;
            default:
                if (!normalized.isEmpty()) {
                    bgRes = R.drawable.bg_chip_blue;
                    colorRes = R.color.md_theme_onInfoContainer;
                }
                break;
        }

        binding.textPaymentStatusBadge.setBackgroundResource(bgRes);
        binding.textPaymentStatusBadge.setTextColor(ContextCompat.getColor(this, colorRes));
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        mainHandler.removeCallbacksAndMessages(null);
        executor.shutdownNow();
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            getOnBackPressedDispatcher().onBackPressed();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}