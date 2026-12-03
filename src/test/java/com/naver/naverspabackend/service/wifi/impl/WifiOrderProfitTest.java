package com.naver.naverspabackend.service.wifi.impl;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.naver.naverspabackend.dto.WifiOrderDto;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class WifiOrderProfitTest {

    @Test
    void profit() {
        WifiAdminServiceImpl s = new WifiAdminServiceImpl();
        ReflectionTestUtils.setField(s, "feeRate", 0.0198);
        // 결제 10,000원, 원가 5,800원 → 수수료 198, 정산 9,802, 순익 4,002
        assertArrayEquals(new int[] {198, 9802, 5800, 4002}, s.profit(10000, 5800));
        // 포인트 전액 결제(현금 0) → 원가만큼 마이너스
        assertArrayEquals(new int[] {0, 0, 5800, -5800}, s.profit(0, 5800));
        // 전액 환불: 결제 - 환불 = 0, 원가 0 → 순익 0
        assertArrayEquals(new int[] {0, 0, 0, 0}, s.profit(0, 0));
    }

    @Test
    void costKrw() {
        WifiOrderDto o = new WifiOrderDto();
        o.setTopupStatus("DONE");
        o.setPaymentStatus("PAID");
        o.setSettlementUsd(new BigDecimal("4"));
        assertEquals(5800, WifiAdminServiceImpl.costKrw(o, 1450));   // 저장값 없음 → 현재 환율
        o.setCostKrw(5600);
        assertEquals(5600, WifiAdminServiceImpl.costKrw(o, 1450));   // 주문 시점 저장값 우선
        o.setPaymentStatus("REFUNDED");
        assertEquals(0, WifiAdminServiceImpl.costKrw(o, 1450));      // 전액 환불 → 0
        o.setPaymentStatus("PARTIAL_REFUNDED");
        assertEquals(5600, WifiAdminServiceImpl.costKrw(o, 1450));   // 부분 환불은 원가 유지
        o.setTopupStatus("FAILED");
        assertEquals(0, WifiAdminServiceImpl.costKrw(o, 1450));      // 충전 안 됨 → 0
    }
}
