package com.naver.naverspabackend.service.shop;

import static com.naver.naverspabackend.service.shop.ShopOrderService.Issue.*;
import static com.naver.naverspabackend.service.shop.ShopOrderService.decide;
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
}
