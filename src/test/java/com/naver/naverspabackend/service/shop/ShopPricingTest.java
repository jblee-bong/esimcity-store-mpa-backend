package com.naver.naverspabackend.service.shop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 스마트스토어 getRealSamePrice() 와 같은 계산인지 */
class ShopPricingTest {

    private final ShopPricing.Rules rules = new ShopPricing.Rules();
    {
        // weight1~5 = 원가 ~5천 / ~1만 / ~1.5만 / ~2만 / 그 이상 (일수 ~9 / ~19 / ~25 / - / 26~)
        rules.byType.put("TSIM", new ShopPricing.Rule(1.05, null, 1.5, 1.4, 1.3, 1.25, 1.2));
        rules.byType.put("ESIMACCESS", new ShopPricing.Rule(1.05, null, 1.5, 1.4, 1.3, 1.25, 1.2));
    }

    private static Map<String, Object> row(String code, String type, Object daily, Object days, Object productDays, String costKrw, String raw, Object fixed) {
        Map<String, Object> r = new HashMap<>();
        r.put("code", code);
        r.put("esimType", type);
        r.put("daily", daily);
        r.put("days", days);
        r.put("esimProductDays", productDays);
        r.put("costKrw", costKrw == null ? null : new BigDecimal(costKrw));
        r.put("rawPrice", raw == null ? null : new BigDecimal(raw));
        r.put("price", fixed);
        return r;
    }

    @Test
    void shopDiscountOnAutoPriceOnly() {
        ShopPricing.Rules r = new ShopPricing.Rules();
        ShopPricing.Rule t = new ShopPricing.Rule(1.05, null, 1.5, 1.4, 1.3, 1.25, 1.2);
        t.shopDiscount = 10;
        r.byType.put("TSIM", t);
        assertEquals(5400, ShopPricing.price(row("TS A", "03", 0, "30", null, "4000", "3", null), r));    // 4,000 × 1.5 × 0.9
        assertEquals(7000, ShopPricing.price(row("TS A", "03", 0, "30", null, "4000", "3", 7000), r));    // 고정 가격은 할인 안 함
        t.shopDiscount = 50;
        assertEquals(4000, ShopPricing.price(row("TS A", "03", 0, "30", null, "4000", "3", null), r));    // 3,000 < 원가 → 원가로
    }

    @Test
    void totalPlanUsesPriceBandWeight() {
        assertEquals(6000, ShopPricing.price(row("TS A", "03", 0, "30", null, "4000", "3", null), rules));    // 4,000 × 1.5
        assertEquals(15600, ShopPricing.price(row("TS A", "03", 0, "30", null, "12000", "9", null), rules));  // 12,000 × 1.3
        assertEquals(26400, ShopPricing.price(row("TS A", "03", 0, "30", null, "22000", "16", null), rules)); // 22,000 × 1.2
    }

    @Test
    void dailyUsesSmallerOfPriceAndDaysWeight() {
        // 원가 4,000 → 1.5 / 15일 → 1.4 → 작은 1.4 = 5,600
        assertEquals(5600, ShopPricing.price(row("TS A", "03", 1, "15", null, "4000", "3", null), rules));
        // 26일 이상은 weight5(1.2), 원가 구간 weight1(1.5) → 1.2 = 4,800
        assertEquals(4800, ShopPricing.price(row("TS A", "03", 1, "30", null, "4000", "3", null), rules));
    }

    @Test
    void roundsToNearest100LikeExistingCode() {
        assertEquals(5000, ShopPricing.price(row("TS A", "03", 0, "7", null, "3333", "2", null), rules)); // 4,999.5 → 5,000
        assertEquals(5000, ShopPricing.price(row("TS A", "03", 0, "7", null, "3300", "2", null), rules)); // 4,950 → 5,000 (반올림)
        assertEquals(4800, ShopPricing.price(row("TS A", "03", 0, "7", null, "3220", "2", null), rules)); // 4,830 → 4,800
    }

    @Test
    void esimAccessDailyIsPerDayCostTimesDaysWithDiscount() {
        // 하루 1,000 × 7일 × 0.92 = 6,440 → 원가 구간 1.4, 7일 → 1.5 → 1.4 = 9,016 → 9,000
        assertEquals(9000, ShopPricing.price(row("EA A", "07", 1, "1", "7", "1000", "0.6", null), rules));
        // TSIM 은 데일리 일수가 있어도 원가를 곱하지 않음
        assertEquals(6000, ShopPricing.price(row("TS A", "03", 0, "5", "9", "4000", "3", null), rules));
    }

    @Test
    void perDayOptionPricesEachDayAndListsMinimum() {
        Map<String, Object> r = row("EA A", "07", 1, "1", null, "1000", "0.6", null);
        r.put("minDays", 1);
        r.put("maxDays", 30);
        assertEquals(true, ShopPricing.isPerDay(r));
        // 7일: 1,000 × 7 × 0.92 = 6,440 → min(1.4, 1.5) = 9,016 → 9,000 (일수 고정 옵션과 같은 계산)
        assertEquals(9000, ShopPricing.priceForDays(r, rules, 7));
        // 1일: 1,000 × 1 × 0.96 = 960 × 1.5 = 1,440 → 1,400 = 목록 최저가
        assertEquals(1400, ShopPricing.priceForDays(r, rules, 1));
        assertEquals(1400, ShopPricing.price(r, rules));
        assertNull(ShopPricing.priceForDays(r, rules, 31)); // 범위 밖
        assertNull(ShopPricing.priceForDays(r, rules, 0));
    }

    @Test
    void perDayFixedPriceOnlyForMinimumDayOthersFromCost() {
        Map<String, Object> r = row("EA A", "07", 1, "1", null, "1000", "0.6", 990); // 1일 최저가 990원 고정 (자동이면 1,400)
        r.put("minDays", 1);
        r.put("maxDays", 30);
        assertEquals(990, ShopPricing.priceForDays(r, rules, 1));
        assertEquals(990, ShopPricing.price(r, rules));            // 목록 최저가도 990
        assertEquals(2900, ShopPricing.priceForDays(r, rules, 2)); // 990 × 2 가 아니라 원가: 1,000 × 2 × 0.96 = 1,920 × 1.5 = 2,880 → 2,900
        assertEquals(9000, ShopPricing.priceForDays(r, rules, 7));
    }

    @Test
    void esimAccessTotalPlanIgnoresProductDays() {
        // 총량제(daily=0)에 MatchInfo 일수 "1" 이 있어도 × 일수 × 장기 할인 안 함: 4,000 × 1.5 = 6,000 (0.96 적용되면 5,800)
        assertEquals(6000, ShopPricing.price(row("EA A", "07", 0, "30", "1", "4000", "3", null), rules));
        Map<String, Object> r = row("EA A", "07", 0, "30", null, "4000", "3", null);
        r.put("minDays", 1);
        r.put("maxDays", 1);
        assertEquals(false, ShopPricing.isPerDay(r)); // 총량제는 일수 선택 옵션이 될 수 없음
    }

    @Test
    void productRuleOverridesWeightsAndExchangeRate() {
        rules.byCode.put("TS 미국", new ShopPricing.Rule(null, 1500.0, 1.9, 1.8, 1.7, 1.6, 1.5));
        // 공급사 가격 10 × 상품 환율 1,500 × 환율 가중치 1.05 = 15,750 → 상품 weight4 1.6 = 25,200
        assertEquals(25200, ShopPricing.price(row("TS 미국", "03", 0, "30", null, "99999", "10", null), rules));
    }

    @Test
    void fixedPriceWinsAndMissingRuleOrCostMeansNotSellable() {
        assertEquals(12345, ShopPricing.price(row("TS A", "03", 0, "30", null, "4000", "3", 12345), rules));
        assertNull(ShopPricing.price(row("TS A", "03", 0, "30", null, null, null, null), rules)); // 원가 없음
        assertNull(ShopPricing.price(row("TG A", "05", 0, "30", null, "4000", "3", null), rules)); // TUGE 규칙 없음
        rules.byType.put("WORLDMOVE", new ShopPricing.Rule(1.0, null, 1.5, null, 1.3, 1.2, 1.1));
        assertNull(ShopPricing.price(row("WO A", "06", 0, "30", null, "4000", "3", null), rules)); // weight 하나라도 비면 계산 안 함
    }
}
