package com.naver.naverspabackend.service.shop;

import static com.naver.naverspabackend.service.shop.ShopReviewService.naverDate;
import static com.naver.naverspabackend.service.shop.ShopReviewService.notReviewable;
import static com.naver.naverspabackend.service.shop.ShopReviewService.reviewPoint;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.naver.naverspabackend.dto.ShopOrderDto;
import java.text.SimpleDateFormat;
import java.util.Date;
import org.junit.jupiter.api.Test;

class ShopReviewServiceTest {
    @Test
    void naverExcel() throws Exception {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        assertEquals("2026-12-08 11:31:28", f.format(naverDate("2026.12.08. 11:31:28")));
        assertEquals("2026-12-08 00:00:00", f.format(naverDate("2026.12.08.")));
    }

    @Test
    void point() {
        assertEquals(900, reviewPoint(88000, 1, 100, 5000));     // 880 → 100 단위 반올림
        assertEquals(2600, reviewPoint(88000, 3, 100, 5000));
        assertEquals(100, reviewPoint(5500, 1, 100, 5000));      // 최소
        assertEquals(5000, reviewPoint(470000, 3, 100, 5000));   // 최대
        assertEquals(14100, reviewPoint(470000, 3, 100, 0));     // 한도 없음
        assertEquals(0, reviewPoint(88000, 0, 100, 5000));       // 비율 0 = 지급 안 함
    }

    @Test
    void reviewable() {
        Date now = new Date();
        ShopOrderDto o = new ShopOrderDto();
        o.setPaymentStatus("PAID");
        o.setIssueStatus("READY");
        assertNotNull(notReviewable(o, now));
        o.setIssueStatus("DONE");
        assertNull(notReviewable(o, now));
        o.setRefundStatus("REQUESTED");
        assertNotNull(notReviewable(o, now));
        o.setRefundStatus(null);
        o.setPaymentStatus("REFUNDED");
        assertNotNull(notReviewable(o, now));

        ShopOrderDto d = new ShopOrderDto();
        d.setPaymentStatus("PAID");
        d.setProductType("DEVICE");
        d.setShipStatus("SHIPPED");
        d.setShippedDt(new Date(now.getTime() - 86_400_000L));
        assertNotNull(notReviewable(d, now));              // 발송 1일
        d.setShippedDt(new Date(now.getTime() - 3 * 86_400_000L));
        assertNull(notReviewable(d, now));                 // 발송 3일 지나면
        d.setShipStatus("DELIVERED");
        assertNull(notReviewable(d, now));
    }
}
