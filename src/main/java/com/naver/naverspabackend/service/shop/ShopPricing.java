package com.naver.naverspabackend.service.shop;

import com.naver.naverspabackend.mybatis.mapper.ShopMapper;
import com.naver.naverspabackend.util.EsimAccessUtil;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import java.util.ArrayList;

/**
 * 자사몰 eSIM 자동 가격. 스마트스토어 ApiPurchaseListScheduler.doPriceChange()/getRealSamePrice() 와 같은 계산,
 * 규칙도 스마트스토어와 같은 TB_ESIM_PRICE(공급사별) / TB_ESIM_PRICE_PRODUCT(상품별, 스마트스토어 상품번호 → 자사몰 상품 코드).
 *   원가 = TB_API_PURCHASE_ITEM.api_purchase_krw_price (매일 새벽 공급사 가격 × 환율 × 환율 가중치로 갱신)
 *          상품별 환율이 있으면 공급사 통화 가격 × 그 환율 × 환율 가중치. ESIMACCESS 데일리는 × 일수 × 장기 할인
 *   판매가 = round(원가 × min(원가 구간 배수, 일수 구간 배수) / 100) × 100
 * 옵션에 고정 가격이 있으면 그 값. 주문 금액도 반드시 이 클래스로 다시 계산해야 화면 가격과 결제 금액이 같음
 */
@Component
@RequiredArgsConstructor
public class ShopPricing {

    public static final Map<String, String> SUPPLIER_BY_ESIM_TYPE = new HashMap<>();
    static {
        SUPPLIER_BY_ESIM_TYPE.put("03", "TSIM");
        SUPPLIER_BY_ESIM_TYPE.put("05", "TUGE");
        SUPPLIER_BY_ESIM_TYPE.put("06", "WORLDMOVE");
        SUPPLIER_BY_ESIM_TYPE.put("07", "ESIMACCESS");
    }

    private final ShopMapper shopMapper;

    /** 공급사 규칙(환율 가중치 + weight1~5) 또는 상품별 규칙(환율 + weight1~5) */
    public static class Rule {
        public final Double exchangeWeight; // 공급사 규칙만
        public final Double exchangeRate;   // 상품별 규칙만 (null = 공급사 환율)
        public final Double[] w;             // weight1~5
        public double shopDiscount;          // 자사몰 할인율(%) — 공급사 규칙만. 스마트스토어 가격엔 안 씀

        public Rule(Double exchangeWeight, Double exchangeRate, Double... w) {
            this.exchangeWeight = exchangeWeight;
            this.exchangeRate = exchangeRate;
            this.w = w;
        }

        boolean hasWeights() {
            if (w == null || w.length < 5) return false;
            for (Double d : w) if (d == null) return false;
            return true;
        }
    }

    /** 공급사(type) 규칙 + 상품별(code) 규칙 */
    public static class Rules {
        public final Map<String, Rule> byType = new HashMap<>();
        public final Map<String, Rule> byCode = new HashMap<>();
    }

    public Rules rules() {
        Rules r = new Rules();
        for (Map<String, Object> m : shopMapper.selectPriceRules()) {
            Rule t = new Rule(dbl(m.get("exchangeWeight")), null, weights(m));
            Double d = dbl(m.get("shopDiscount"));
            t.shopDiscount = d == null ? 0 : d;
            r.byType.put(String.valueOf(m.get("type")), t);
        }
        for (Map<String, Object> m : shopMapper.selectPriceProductRules())
            r.byCode.put(String.valueOf(m.get("code")), new Rule(null, dbl(m.get("exchangeRate")), weights(m)));
        return r;
    }

    /** 고정 가격 있으면 그 값, 없으면 자동 가격. 일수 선택 옵션은 최소 일수 가격. 둘 다 없으면 null (= 팔 수 없음) */
    public static Integer price(Map<String, Object> row, Rules rules) {
        if (isPerDay(row)) return priceForDays(row, rules, (int) num(row.get("minDays"), 1));
        if (row.get("price") != null) return (int) num(row.get("price"), 0);
        return autoPrice(row, rules);
    }

    /** 일수 선택 옵션 (ESIMACCESS 데일리, min_days~max_days 중 손님이 고름). 원가 표가 총량제면 아님 */
    public static boolean isPerDay(Map<String, Object> row) {
        return "07".equals(String.valueOf(row.get("esimType"))) && num(row.get("daily"), 0) != 0
            && row.get("minDays") != null && row.get("maxDays") != null;
    }

    /**
     * 일수 선택 옵션의 그 일수 가격 (범위 밖이면 null). 주문 금액도 이걸로 다시 계산.
     * 고정 가격은 최소 일수에만 적용 (최저가 노출용). 나머지 일수는 늘 원가에서 자동 계산 — 최소가 × 일수가 아님
     */
    public static Integer priceForDays(Map<String, Object> row, Rules rules, int days) {
        if (!isPerDay(row) || days < num(row.get("minDays"), 1) || days > num(row.get("maxDays"), 0)) return null;
        if (days == (int) num(row.get("minDays"), 1) && row.get("price") != null) return (int) num(row.get("price"), 0);
        return autoPriceForDays(row, rules, days);
    }

    /** 일수 선택 옵션의 자동 가격 (고정 가격 무시) */
    static Integer autoPriceForDays(Map<String, Object> row, Rules rules, int days) {
        Map<String, Object> r = new HashMap<>(row);
        r.put("esimProductDays", days);
        r.put("price", null);
        return autoPrice(r, rules);
    }

    /** row: code, esimType, daily, days(원가 표 일수), esimProductDays, costKrw(가중치 포함 원화 원가), rawPrice(공급사 통화 가격) */
    public static Integer autoPrice(Map<String, Object> row, Rules rules) {
        Rule type = rules.byType.get(SUPPLIER_BY_ESIM_TYPE.get(String.valueOf(row.get("esimType"))));
        if (type == null) return null;
        Rule product = rules.byCode.get(String.valueOf(row.get("code")));
        Rule weights = product != null && product.hasWeights() ? product : type;
        Double cost = cost(row, product, type.exchangeWeight);
        if (cost == null || !weights.hasWeights()) return null;
        Double[] w = weights.w;

        double priceWeight = cost <= 5000 ? w[0] : cost <= 10000 ? w[1] : cost <= 15000 ? w[2] : cost <= 20000 ? w[3] : w[4];
        double weight = priceWeight;
        if (num(row.get("daily"), 0) != 0) {
            int days = ruleDays(row);
            double daysWeight = days <= 9 ? w[0] : days <= 19 ? w[1] : days <= 25 ? w[2] : w[4]; // 기존 코드와 동일 (weight4 는 일수 구간에 없음)
            weight = Math.min(priceWeight, daysWeight);
        }
        // 자사몰 할인: 스토어 규칙 가격에서 공급사 할인율만큼. 원가(환율 가중치 포함) 밑으로는 안 내림
        double disc = Math.max(0, Math.min(type.shopDiscount, 50));
        int price = (int) (Math.round(cost * weight * (1 - disc / 100) / 100.0) * 100);
        return disc > 0 && price < cost ? (int) (Math.ceil(cost / 100.0) * 100) : price;
    }

    /** ESIMACCESS 데일리 일수 (하루치 원가 × 일수로 발급되는 옵션). 총량제(원가 표 daily=0)·그 외 공급사는 0 */
    static int esimAccessDays(Map<String, Object> row) {
        if (!"07".equals(String.valueOf(row.get("esimType"))) || num(row.get("daily"), 0) == 0) return 0;
        return (int) num(row.get("esimProductDays"), 0);
    }

    /** 일수 구간을 고르는 일수: ESIMACCESS 는 데일리 일수, 나머지는 원가 표의 상품 일수 */
    static int ruleDays(Map<String, Object> row) {
        int d = esimAccessDays(row);
        return d > 0 ? d : (int) num(row.get("days"), 1);
    }

    /**
     * 가격 계산용 원가(원). 원가 표의 api_purchase_krw_price(환율 가중치 포함). 상품별 환율이 있으면 공급사 통화 가격 × 그 환율 × 환율 가중치.
     * ESIMACCESS 데일리는 × 일수 × EsimAccessUtil.discountRatio (스마트스토어 주문 원가 계산과 같음). 원가 없으면 null
     */
    static Double cost(Map<String, Object> row, Rule product, Double exchangeWeight) {
        double cost = num(row.get("costKrw"), 0);
        double raw = num(row.get("rawPrice"), 0);
        if (product != null && product.exchangeRate != null && raw > 0) cost = raw * product.exchangeRate * (exchangeWeight == null ? 1 : exchangeWeight);
        return days(row, cost);
    }

    /** 실제 원가(원, 환율 가중치 없음) — 화면 표시용 */
    static Double realCost(Map<String, Object> row, Rule product) {
        double cost = num(row.get("originKrw"), 0);
        double raw = num(row.get("rawPrice"), 0);
        if (product != null && product.exchangeRate != null && raw > 0) cost = raw * product.exchangeRate;
        return days(row, cost);
    }

    private static Double days(Map<String, Object> row, double cost) {
        if (cost <= 0) return null;
        int d = esimAccessDays(row);
        return d > 0 ? cost * d * EsimAccessUtil.discountRatio(String.valueOf(d)) : cost;
    }

    /** 여러 옵션 줄에 autoPrice(자동), effectivePrice(실제 판매가), totalCost(실제 원가, 환율 가중치 없음) 채움 */
    public void fill(List<Map<String, Object>> rows) {
        Rules r = rules();
        for (Map<String, Object> row : rows) {
            if (isPerDay(row)) { // 일수별 가격표 [{days, price}] (최대 365개)
                List<Map<String, Object>> table = new ArrayList<>();
                int from = (int) num(row.get("minDays"), 1), to = Math.min((int) num(row.get("maxDays"), 1), from + 364);
                for (int d = from; d <= to; d++) {
                    Integer p = priceForDays(row, r, d);
                    if (p == null) continue;
                    Map<String, Object> e = new HashMap<>();
                    e.put("days", d);
                    e.put("price", p);
                    table.add(e);
                }
                row.put("priceByDays", table);
            }
            row.put("autoPrice", isPerDay(row) ? autoPriceForDays(row, r, (int) num(row.get("minDays"), 1)) : autoPrice(row, r));
            row.put("effectivePrice", price(row, r));
            Map<String, Object> costRow = row;
            if (isPerDay(row)) { // 원가 표시는 하루치
                costRow = new HashMap<>(row);
                costRow.put("esimProductDays", 1);
            }
            Double c = realCost(costRow, r.byCode.get(String.valueOf(row.get("code"))));
            row.put("totalCost", c == null ? null : Math.round(c));
        }
    }

    /** rows 를 key(code / listingId) 별로 묶은 최저 판매가 (가격을 못 매기는 줄은 제외) */
    public Map<String, Integer> minPriceBy(List<Map<String, Object>> rows, String key) {
        Rules r = rules();
        Map<String, Integer> min = new HashMap<>();
        for (Map<String, Object> row : rows) {
            Integer p = price(row, r);
            if (p != null) min.merge(String.valueOf(row.get(key)), p, Math::min);
        }
        return min;
    }

    private static Double[] weights(Map<String, Object> m) {
        return new Double[] {dbl(m.get("weight1")), dbl(m.get("weight2")), dbl(m.get("weight3")), dbl(m.get("weight4")), dbl(m.get("weight5"))};
    }

    private static Double dbl(Object o) {
        return o == null ? null : num(o, 0);
    }

    static double num(Object o, double dflt) {
        if (o == null) return dflt;
        if (o instanceof Number) return ((Number) o).doubleValue();
        if (o instanceof Boolean) return (Boolean) o ? 1 : 0;
        try {
            return Double.parseDouble(o.toString().trim());
        } catch (NumberFormatException e) {
            return dflt;
        }
    }
}
