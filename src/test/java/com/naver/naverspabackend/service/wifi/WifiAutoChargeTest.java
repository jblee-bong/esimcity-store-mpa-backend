package com.naver.naverspabackend.service.wifi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.naver.naverspabackend.dto.WifiOrderDto;
import com.naver.naverspabackend.dto.WifiProductDto;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class WifiAutoChargeTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 12, 0);

    private static WifiOrderDto order(String plan, String end, Integer usageMb) {
        WifiOrderDto o = new WifiOrderDto();
        o.setTopupStatus("DONE");
        o.setPaymentStatus("PAID");
        o.setPlanStatus(plan);
        o.setPlanEndDt(end);
        o.setDataUsageMb(usageMb);
        o.setOrderPeriod(1);
        return o;
    }

    /** 30일 30GB 끊김형 */
    private static WifiProductDto stop30gb() {
        WifiProductDto p = new WifiProductDto();
        p.setProductType("MULTIPLEMONTHS");
        p.setDataTotal("30");
        p.setDataUnit("GB");
        p.setAfterUse("STOP");
        return p;
    }

    @Test
    void period() {
        assertEquals("PERIOD", WifiAutoCharge.decide(order("INUSE", "2026-12-11 11:59", 0), stop30gb(), NOW)); // 24시간 안
        assertNull(WifiAutoCharge.decide(order("INUSE", "2026-12-11 12:01", 0), stop30gb(), NOW));
    }

    @Test
    void dataOnlyForStopPlans() {
        int at85 = 30 * 1024 * 85 / 100;
        assertEquals("DATA", WifiAutoCharge.decide(order("INUSE", "2026-12-30 23:59", at85), stop30gb(), NOW));
        assertNull(WifiAutoCharge.decide(order("INUSE", "2026-12-30 23:59", at85 - 1), stop30gb(), NOW));
        WifiProductDto slow = stop30gb();
        slow.setAfterUse("SLOW"); // 저속형은 기간으로만
        assertNull(WifiAutoCharge.decide(order("INUSE", "2026-12-30 23:59", 30 * 1024), slow, NOW));
    }

    @Test
    void recoverAndSkip() {
        assertEquals("RECOVER", WifiAutoCharge.decide(order("USED", null, null), stop30gb(), NOW));
        assertEquals("RECOVER", WifiAutoCharge.decide(order("EXPIRED", null, null), stop30gb(), NOW));
        assertNull(WifiAutoCharge.decide(order("NOTACTIVE", null, null), stop30gb(), NOW)); // 안 켜면 결제 안 함
        WifiOrderDto refunded = order("USED", null, null);
        refunded.setPaymentStatus("REFUNDED");
        assertNull(WifiAutoCharge.decide(refunded, stop30gb(), NOW));
        WifiOrderDto charging = order("INUSE", "2026-12-10 13:00", 0);
        charging.setTopupStatus("RETRY");
        assertNull(WifiAutoCharge.decide(charging, stop30gb(), NOW));
        WifiOrderDto topupFailed = order("INUSE", null, 0);
        topupFailed.setTopupStatus("FAILED");      // 자동결제 후 충전 실패(결제 취소됨) → 다시 시도
        topupFailed.setPaymentStatus("REFUNDED");
        assertEquals("RECOVER", WifiAutoCharge.decide(topupFailed, stop30gb(), NOW));
    }

    @Test
    void 남은양_1GB_이하면_결제_작은용량은_절반() {
        WifiProductDto p5 = stop30gb();
        p5.setDataTotal("5");                       // 5GB = 5120MB: 85% = 4352, 남은 1GB = 4096 부터
        assertEquals("DATA", WifiAutoCharge.decide(order("INUSE", "2026-12-25 00:00", 4100), p5, NOW));
        assertNull(WifiAutoCharge.decide(order("INUSE", "2026-12-25 00:00", 4000), p5, NOW));
        WifiProductDto p1 = stop30gb();
        p1.setDataTotal("1");                       // 1GB: 남은 1GB 기준이면 바로 결제되므로 절반(512MB)부터
        assertNull(WifiAutoCharge.decide(order("INUSE", "2026-12-25 00:00", 0), p1, NOW));
        assertEquals("DATA", WifiAutoCharge.decide(order("INUSE", "2026-12-25 00:00", 512), p1, NOW));
    }

    @Test
    void 데일리는_저속형_5일이상만() {
        WifiProductDto d = new WifiProductDto();
        d.setProductType("DAILY");
        d.setDays(1);
        d.setDataLimited("N");                      // 저속형
        assertNull(WifiAutoCharge.blockReason(d, 5));
        assertNotNull(WifiAutoCharge.blockReason(d, 4));
        d.setDataLimited("Y");                      // 끊김형
        assertNotNull(WifiAutoCharge.blockReason(d, 30));
        assertNull(WifiAutoCharge.blockReason(stop30gb(), 1));
    }
}
