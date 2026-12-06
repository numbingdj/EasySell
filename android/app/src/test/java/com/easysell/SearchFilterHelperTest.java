package com.easysell;

import com.easysell.utils.SearchFilterHelper;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;

public class SearchFilterHelperTest {

    @Test
    public void filterUserRequests_matchesNamePhoneAndBusinessCaseInsensitively() {
        UserRequest r1 = new UserRequest();
        r1.setUid("u1");
        r1.setDisplayName("Aarav Sharma");
        r1.setBusinessName("Sharma Traders");
        r1.setPhoneNumber("+919876543210");

        UserRequest r2 = new UserRequest();
        r2.setUid("u2");
        r2.setDisplayName("Meera Patel");
        r2.setBusinessName("PatelMart");
        r2.setPhoneNumber("+919111222333");

        List<UserRequest> all = Arrays.asList(r1, r2);
        assertEquals(2, SearchFilterHelper.filterUserRequests(all, "  ").size());
        assertEquals(1, SearchFilterHelper.filterUserRequests(all, "traders").size());
        assertEquals("u2", SearchFilterHelper.filterUserRequests(all, "911122").get(0).getUid());
    }

    @Test
    public void filterRewardClaims_matchesBuyerRewardAndDocId() {
        RewardClaimRequest c1 = new RewardClaimRequest();
        c1.setDocId("claim_01");
        c1.setBuyerName("Divyan");
        c1.setRewardTitle("Gift Hamper");

        RewardClaimRequest c2 = new RewardClaimRequest();
        c2.setDocId("claim_02");
        c2.setBuyerName("Rohan");
        c2.setRewardTitle("Free Shipping");

        List<RewardClaimRequest> all = Arrays.asList(c1, c2);
        assertEquals(1, SearchFilterHelper.filterRewardClaims(all, "hamper").size());
        assertEquals("claim_02", SearchFilterHelper.filterRewardClaims(all, "rohan").get(0).getDocId());
    }

    @Test
    public void filterOrders_matchesShortOrderPrefixAndBuyerPhone() {
        Order o1 = new Order();
        o1.setId("fizx0phk9999");
        Order.ShippingAddress addr = new Order.ShippingAddress();
        addr.setName("Divyan Jain");
        addr.setPhone("9876500000");
        o1.setShippingAddress(addr);

        List<Order> all = Arrays.asList(o1);
        assertEquals(1, SearchFilterHelper.filterOrders(all, "#ORD-FIZX").size());
        assertEquals(1, SearchFilterHelper.filterOrders(all, "98765").size());
        assertEquals(0, SearchFilterHelper.filterOrders(all, "nomatch").size());
    }
}
