package com.easysell.viewmodel;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

/**
 * Survives configuration changes (such as Auto/Light/Dark theme switches) so ProfileActivity
 * preserves loaded seller data without flashing placeholders or issuing duplicate network calls.
 */
public class ProfileViewModel extends ViewModel {

    public static final class UiState {
        public final boolean loading;
        @Nullable public final DocumentSnapshot snapshot;
        @Nullable public final String errorMessage;

        public UiState(boolean loading, @Nullable DocumentSnapshot snapshot, @Nullable String errorMessage) {
            this.loading = loading;
            this.snapshot = snapshot;
            this.errorMessage = errorMessage;
        }
    }

    private final MutableLiveData<UiState> uiState = new MutableLiveData<>();
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private boolean hasLoadedOnce = false;
    private boolean inFlight = false;

    @NonNull
    public LiveData<UiState> getUiState() {
        return uiState;
    }

    public boolean hasSnapshot() {
        UiState current = uiState.getValue();
        return current != null && current.snapshot != null;
    }

    public void loadProfile(@NonNull String userId, boolean forceRefresh) {
        if (inFlight && !forceRefresh) {
            return;
        }
        if (hasLoadedOnce && !forceRefresh) {
            return;
        }
        inFlight = true;
        UiState prev = uiState.getValue();
        uiState.setValue(new UiState(true, prev != null ? prev.snapshot : null, null));

        db.collection("users").document(userId).get()
                .addOnSuccessListener(doc -> {
                    inFlight = false;
                    hasLoadedOnce = true;
                    uiState.setValue(new UiState(false, doc, null));
                })
                .addOnFailureListener(e -> {
                    inFlight = false;
                    UiState current = uiState.getValue();
                    uiState.setValue(new UiState(
                            false,
                            current != null ? current.snapshot : null,
                            e.getMessage() != null ? e.getMessage() : "load_failed"
                    ));
                });
    }

    public void invalidateCacheFlag() {
        hasLoadedOnce = false;
    }
}
