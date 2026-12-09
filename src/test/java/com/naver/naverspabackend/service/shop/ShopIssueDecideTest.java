package com.naver.naverspabackend.service.shop;

import static com.naver.naverspabackend.service.shop.ShopOrderService.Issue.*;
import static com.naver.naverspabackend.service.shop.ShopOrderService.decide;
import static com.naver.naverspabackend.service.shop.ShopOrderService.esimEarn;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ShopIssueDecideTest {
    @Test
    void decide_issue_status() {
        assertEquals(WAIT, decide("0", null, null, 3));
        assertEquals(WAIT, decide("0", null, "REQ1", 3));          // ESIMACCESS 1차: 요청만 나감
        assertEquals(DONE, decide("1", "8982", "REQ1", 3));
        assertEquals(DONE, decide("2", "8982", null, 3));           // 알림톡·메일 중 일부 실패여도 발급은 됨
        assertEquals(CHECK, decide("1", null, null, 3));            // 발송은 됐는데 iccid 없음
        assertEquals(REFUND, decide("3", null, null, 3));           // 요청 전 실패 → 환불
        assertEquals(CHECK, decide("3", null, "REQ1", 3));          // 공급사 요청 후 실패 → 사람이 확인
        assertEquals(REFUND, decide("0", null, null, 301));         // 배치가 끝내 못 집음
        assertEquals(CHECK, decide("0", null, "REQ1", 301));
    }

    @Test
    void esim_earn_point() {
        assertEquals(49, esimEarn(4900, 1));
        assertEquals(1, esimEarn(100, 1));       // 부동소수 오차로 0 이 되지 않음
        assertEquals(0, esimEarn(99, 1));        // 1P 미만 버림
        assertEquals(0, esimEarn(0, 1));         // 포인트로만 결제
        assertEquals(0, esimEarn(50000, 0));        // 적립률 0 = 지급 안 함
        assertEquals(122, esimEarn(4900, 2.5));
        assertEquals(1150, esimEarn(115000, 1));
    }
}
