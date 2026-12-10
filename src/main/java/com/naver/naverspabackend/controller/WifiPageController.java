package com.naver.naverspabackend.controller;

import com.naver.naverspabackend.service.wifi.WifiAutoCharge;
import com.naver.naverspabackend.service.wifi.WifiService;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.util.UriUtils;

/** PayUp 결제창 호출용 Thymeleaf 페이지. React 앱(pm2) 에서 location.href 로 들어옴 */
@Controller
@RequiredArgsConstructor
public class WifiPageController {

    private final WifiService wifiService;
    private final WifiAutoCharge autoCharge;

    /** React 앱 주소 (운영 https://www.esimcity.co.kr/wifi) */
    @Value("${wifi.appUrl:https://www.esimcity.co.kr/wifi}")
    private String appUrl = "https://www.esimcity.co.kr/wifi";

    @GetMapping("/external/wifi/pay")
    public String pay(@RequestParam String orderNo, Model model) {
        Map<String, Object> m = wifiService.payPageModel(orderNo);
        if (m == null) return "redirect:" + appUrl + "/result?orderNo=" + orderNo; // 이미 결제됐거나 없는 주문
        model.addAllAttributes(m);
        // 결제 취소 시 PayUp 이 orderNumber 없이 돌아오므로, 우리 주문번호를 돌아올 주소에 실어 보냄
        String back = String.valueOf(m.get("redirectUrl"));
        model.addAttribute("redirectUrl", back + (back.contains("?") ? "&" : "?") + "wf=" + orderNo);
        return "wifi/pay";
    }

    /** 자동충전 카드등록 (PayUp 빌링 → NICE 카드등록 창) */
    @GetMapping("/external/wifi/billing")
    public String billing(@RequestParam String orderNo, @RequestHeader(value = "User-Agent", required = false) String ua, Model model) {
        Map<String, Object> m = autoCharge.cardPage(orderNo, ua);
        if (m == null) return "redirect:" + appUrl + "/result?orderNo=" + orderNo; // 이미 등록했거나 자동충전 주문이 아님
        model.addAllAttributes(m);
        return "wifi/billing";
    }

    /** 카드등록 창에서 돌아옴 (규격서에 GET/POST 둘 다 나와서 둘 다 받음) */
    @RequestMapping(value = "/external/wifi/billing/return", method = {RequestMethod.GET, RequestMethod.POST})
    public String billingReturn(@RequestParam Map<String, String> params) {
        Map<String, String> r = autoCharge.onCardRegistered(params);
        if (r.get("orderNo") == null) return "redirect:" + appUrl + "/";
        return "redirect:" + appUrl + "/result?orderNo=" + r.get("orderNo")
            + (r.get("fail") == null ? "" : "&fail=" + UriUtils.encode(r.get("fail"), StandardCharsets.UTF_8));
    }

    /* ---------- dev 테스트 (wifi.tugeFake=true 일 때만 동작) ---------- */

    /** 예: /external/wifi/dev/plan?sn=장비번호&status=INUSE&endHours=23  /  &pct=90  /  &status=USED */
    @GetMapping("/external/wifi/dev/plan")
    @ResponseBody
    public Map<String, Object> devPlan(@RequestParam(required = false) String sn, @RequestParam(required = false) String orderNo,
                                       @RequestParam(required = false) String status, @RequestParam(required = false) Integer endHours,
                                       @RequestParam(required = false) Integer pct, @RequestParam(required = false) Integer usageMb) {
        return autoCharge.devSetPlan(sn, orderNo, status, endHours, pct, usageMb);
    }

    /** 자동충전 매시간 판단 + 재시도를 지금 실행 */
    @GetMapping("/external/wifi/dev/run")
    @ResponseBody
    public Map<String, Object> devRun() {
        return autoCharge.devRunNow();
    }
}
