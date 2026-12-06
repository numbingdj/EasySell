package com.easysell.viewmodel;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModel;

import com.easysell.Catalogue;
import com.easysell.CatalogueFilterHelper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Retains loaded dashboard catalogues, search/sort filters, and summary counts across
 * Activity configuration changes so HomeActivity renders immediately after rotation or theme changes.
 */
public class HomeCatalogViewModel extends ViewModel {

    @Nullable
    private String cachedUserId;

    @NonNull
    private final List<Catalogue> cachedCatalogues = new ArrayList<>();

    @Nullable
    private String cachedOrdersCountText;

    @Nullable
    private Integer cachedPendingRequestCount;

    @NonNull
    private String cachedQuery = "";

    @NonNull
    private CatalogueFilterHelper.SortOrder cachedSortOrder = CatalogueFilterHelper.SortOrder.NEWEST;

    private boolean hasCataloguesSnapshot = false;

    public boolean hasCachedCatalogues(@Nullable String userId) {
        return hasCataloguesSnapshot && userId != null && userId.equals(cachedUserId);
    }

    public void setCatalogues(@Nullable String userId, @Nullable List<Catalogue> catalogues) {
        if (userId == null) {
            return;
        }
        if (!userId.equals(cachedUserId)) {
            clearCache();
            cachedUserId = userId;
        }
        cachedCatalogues.clear();
        if (catalogues != null) {
            cachedCatalogues.addAll(catalogues);
        }
        hasCataloguesSnapshot = true;
    }

    @NonNull
    public List<Catalogue> getCachedCatalogues() {
        return Collections.unmodifiableList(cachedCatalogues);
    }

    public void setOrdersCountText(@Nullable String userId, @Nullable String ordersCountText) {
        if (userId == null || !userId.equals(cachedUserId)) {
            cachedUserId = userId;
        }
        this.cachedOrdersCountText = ordersCountText;
    }

    @Nullable
    public String getCachedOrdersCountText(@Nullable String userId) {
        return userId != null && userId.equals(cachedUserId) ? cachedOrdersCountText : null;
    }

    public void setPendingRequestCount(@Nullable String userId, int pendingCount) {
        if (userId != null && !userId.equals(cachedUserId)) {
            cachedUserId = userId;
        }
        this.cachedPendingRequestCount = Math.max(0, pendingCount);
    }

    @Nullable
    public Integer getCachedPendingRequestCount(@Nullable String userId) {
        return userId != null && userId.equals(cachedUserId) ? cachedPendingRequestCount : null;
    }

    public void setFilterState(@Nullable String query, @Nullable CatalogueFilterHelper.SortOrder sortOrder) {
        this.cachedQuery = query == null ? "" : query;
        this.cachedSortOrder = sortOrder == null ? CatalogueFilterHelper.SortOrder.NEWEST : sortOrder;
    }

    @NonNull
    public String getCachedQuery() {
        return cachedQuery;
    }

    @NonNull
    public CatalogueFilterHelper.SortOrder getCachedSortOrder() {
        return cachedSortOrder;
    }

    public void clearCache() {
        cachedUserId = null;
        cachedCatalogues.clear();
        cachedOrdersCountText = null;
        cachedPendingRequestCount = null;
        cachedQuery = "";
        cachedSortOrder = CatalogueFilterHelper.SortOrder.NEWEST;
        hasCataloguesSnapshot = false;
    }
}
