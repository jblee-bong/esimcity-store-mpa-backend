package com.naver.naverspabackend.controller;

import com.naver.naverspabackend.service.shop.ShopOrderService;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** 자사몰 결제창 (PayUp). CityFi 결제 화면(wifi/pay)을 같이 씀. 승인은 /external/payup/success 에서 SH 주문번호로 나눔 */
@Controller
@RequiredArgsConstructor
public class ShopPageController {

    private final ShopOrderService orderService;

    @Value("${shop.appUrl:https://www.esimcity.co.kr/shop}")
    private String shopAppUrl;

    @GetMapping("/external/shop/pay")
    public String pay(@RequestParam String orderNo, Model model) {
        Map<String, Object> m = orderService.payPageModel(orderNo);
        if (m == null) return "redirect:" + shopAppUrl + "/order/" + orderNo; // 이미 결제됐거나 없는 주문
        model.addAllAttributes(m);
        // 결제 취소 시 PayUp 이 orderNumber 없이 돌아오므로 주문번호를 돌아올 주소에 실어 보냄
        String back = String.valueOf(m.get("redirectUrl"));
        model.addAttribute("redirectUrl", back + (back.contains("?") ? "&" : "?") + "sh=" + orderNo);
        return "wifi/pay";
    }
}
