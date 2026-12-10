package com.naver.naverspabackend.service.wifi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class WifiCouponTest {

    @Test
    void normalizeCoupon() {
        assertEquals("ABCD2345WXYZ", WifiService.normalizeCoupon(" abcd-2345-wxyz "));
        assertNull(WifiService.normalizeCoupon("ABCD-2345-WXY"));   // 11자리
        assertNull(WifiService.normalizeCoupon("ABCD-2345-WXY0"));  // 0 은 안 쓰는 글자
        assertNull(WifiService.normalizeCoupon(null));
    }
}
