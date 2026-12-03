package com.naver.naverspabackend.controller;

import com.naver.naverspabackend.dto.ShopOrderDto;
import com.naver.naverspabackend.dto.WifiMemberDto;
import com.naver.naverspabackend.exception.WifiException;
import com.naver.naverspabackend.mybatis.mapper.ShopMapper;
import com.naver.naverspabackend.response.ApiResult;
import com.naver.naverspabackend.service.shop.ShopOrderService;
import com.naver.naverspabackend.service.shop.ShopPricing;
import com.naver.naverspabackend.service.shop.ShopReviewService;
import com.naver.naverspabackend.service.common.CommonService;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.beans.factory.annotation.Value;
import com.naver.naverspabackend.service.wifi.WifiAuthService;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 자사몰(Next.js) 공개 조회 API. 외부 주소: https://www.esimcity.co.kr/api/shop-api/...
 * 가격 = 옵션 고정 가격, 없으면 ShopPricing 자동 가격(공급사별 마진). 주문 금액도 같은 계산으로 다시 구해야 함
 */
@RestController
@RequestMapping("/shop-api")
@RequiredArgsConstructor
public class ShopController {

    /** 손님에게 보내지 않는 내부 값 (원가·공급사) */
    private static final List<String> INTERNAL = Arrays.asList("esimType", "esimProductDays", "costKrw", "originKrw", "rawPrice", "autoPrice",
        "effectivePrice", "totalCost", "listingSkuId", "esimProductId", "code");

    private final ShopMapper shopMapper;
    private final ShopPricing pricing;
    private final WifiAuthService authService; // 로그인은 CityFi 와 같은 WIFI_SESSION 쿠키 (/api/wifi-api/auth/*)
    private final ShopOrderService shopOrderService;
    private final ShopReviewService shopReviewService;
    private final CommonService commonService;

    @Value("${server-origin}")
    private String serverOrigin;

    /** 상품 목록 + 최저가. q = 상품명·판매자코드·나라 이름 검색 */
    @GetMapping("/products")
    public ApiResult<?> products(@RequestParam(required = false) String q) {
        Map<String, Integer> minByCode = pricing.minPriceBy(shopMapper.selectPriceRows(true), "code");
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> p : shopMapper.selectProducts(StringUtils.trimToNull(q))) {
            Integer min = minByCode.get(String.valueOf(p.get("code")));
            if (min == null) continue; // 가격을 매길 수 있는 옵션이 없음
            p.put("minPrice", min);
            out.add(p);
        }
        return ApiResult.succeed(out, null);
    }

    /** 장비 목록 (CityFi T8 등) */
    @GetMapping("/devices")
    public ApiResult<?> devices() {
        return ApiResult.succeed(shopMapper.selectDevices(), null);
    }

    /** 장비 상세 + 묶음 옵션. 숨김·없는 코드는 404 */
    @GetMapping("/devices/{code}")
    public ResponseEntity<?> device(@PathVariable String code) {
        Map<String, Object> d = shopMapper.selectDevice(code);
        if (d == null) return notFound();
        d.put("skus", shopMapper.selectDeviceSkus(code));
        return ResponseEntity.ok(ApiResult.succeed(d, null));
    }

    /** 홈 배너 [{title, imageUrl, mobileImageUrl, url}] (켜짐 + 기간 안, 순서대로) */
    @GetMapping("/banners")
    public ApiResult<?> banners() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Map<String, Object> b : shopMapper.selectBanners(true)) {
            Map<String, Object> r = new HashMap<>();
            for (String k : new String[] {"title", "imageUrl", "mobileImageUrl", "url"}) r.put(k, b.get(k));
            list.add(r);
        }
        return ApiResult.succeed(list, null);
    }

    /** 카테고리 (지역 parentId=null > 나라·패키지). 빈 카테고리는 화면에서 숨김 */
    @GetMapping("/categories")
    public ApiResult<?> categories() {
        return ApiResult.succeed(shopMapper.selectCategories(), null);
    }

    /** 상품 상세: 상품 + 스펙표(데일리/총량제) + 팔 수 있는 옵션(가격 포함). 숨김·판매중지·없는 코드는 404 (Next.js 가 notFound 처리) */
    @GetMapping("/products/{code}")
    public ResponseEntity<?> product(@PathVariable String code) {
        Map<String, Object> product = shopMapper.selectProduct(code);
        if (product == null) return notFound();
        List<Map<String, Object>> skus = shopMapper.selectSkus(code);
        pricing.fill(skus);
        List<Map<String, Object>> sellable = new ArrayList<>();
        for (Map<String, Object> s : skus) {
            if (s.get("effectivePrice") == null) continue;
            boolean perDay = ShopPricing.isPerDay(s);
            s.put("perDay", perDay); // true 면 손님이 minDays~maxDays 중 일수를 고름, 가격은 priceByDays
            s.put("price", s.get("effectivePrice")); // 일수 선택 옵션은 최소 일수 가격
            // 일수 고정 데일리(ESIMACCESS 일수 지정)만 그 일수, 총량제는 일수 없음 (원가 표 일수 = 유효기간이라 표시 안 함)
            boolean daily = s.get("daily") != null && !"0".equals(String.valueOf(s.get("daily"))) && !"false".equals(String.valueOf(s.get("daily")));
            s.put("days", perDay || !daily ? null : s.get("esimProductDays") != null ? s.get("esimProductDays") : s.get("days"));
            if (!perDay) {
                s.remove("minDays");
                s.remove("maxDays");
            }
            INTERNAL.forEach(s::remove);
            sellable.add(s);
        }
        if (sellable.isEmpty()) return notFound(); // 팔 수 있는 옵션이 없으면 상품도 없는 것으로
        Map<String, Object> r = new HashMap<>(product);
        r.put("specs", shopMapper.selectSpecs(code));
        r.put("skus", sellable);
        return ResponseEntity.ok(ApiResult.succeed(r, null));
    }

    /* ---------- 주문 (로그인 필요) ---------- */

    /** 주문 만들기: {code, skuId, days(일수 선택 옵션), email, tel, usePoint} → {orderNo, payRequired, payUrl} */
    @PostMapping("/orders")
    public ApiResult<?> createOrder(@RequestBody Map<String, Object> body, HttpServletRequest req, HttpServletResponse res) {
        WifiMemberDto member = authService.requireMember(req, res);
        Object skuId = body.get("skuId");
        if ("DEVICE".equals(body.get("type"))) {
            if (skuId == null || !StringUtils.isNumeric(skuId.toString())) throw new WifiException("옵션을 골라 주세요.");
            Integer pt = body.get("usePoint") == null ? 0 : num(body.get("usePoint").toString());
            Object ship = body.get("ship");
            @SuppressWarnings("unchecked")
            Map<String, Object> shipMap = ship instanceof Map ? (Map<String, Object>) ship : null;
            return ApiResult.succeed(shopOrderService.createDeviceOrder(member, String.valueOf(body.get("code")), Long.parseLong(skuId.toString()),
                (String) body.get("tel"), shipMap, pt == null ? 0 : pt), null);
        }
        Object days = body.get("days");
        if (skuId == null || !StringUtils.isNumeric(skuId.toString())) throw new WifiException("옵션을 골라 주세요.");
        Integer d = days == null || StringUtils.isBlank(days.toString()) ? null : num(days.toString());
        Integer usePoint = body.get("usePoint") == null ? 0 : num(body.get("usePoint").toString());
        return ApiResult.succeed(shopOrderService.createOrder(member, String.valueOf(body.get("code")), Long.parseLong(skuId.toString()), d,
            (String) body.get("email"), (String) body.get("tel"), usePoint == null ? 0 : usePoint), null);
    }

    @GetMapping("/orders/{orderNo}")
    public ApiResult<?> order(@PathVariable String orderNo, HttpServletRequest req, HttpServletResponse res) {
        return ApiResult.succeed(view(shopOrderService.ownOrder(authService.requireMember(req, res), orderNo)), null);
    }

    @GetMapping("/me/orders")
    public ApiResult<?> myOrders(HttpServletRequest req, HttpServletResponse res) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (ShopOrderDto o : shopOrderService.myOrders(authService.requireMember(req, res))) out.add(view(o));
        return ApiResult.succeed(out, null);
    }

    /* ---------- 리뷰 ---------- */

    /** 상품 리뷰 (eSIM·장비 공통, 판매자코드) */
    @GetMapping("/products/{code}/reviews")
    public ApiResult<?> reviews(@PathVariable String code) {
        return ApiResult.succeed(shopReviewService.productReviews(code), null);
    }

    /** 내 주문의 리뷰 + 쓸 수 있는지 + 받을 포인트 */
    @GetMapping("/orders/{orderNo}/review")
    public ApiResult<?> myReview(@PathVariable String orderNo, HttpServletRequest req, HttpServletResponse res) {
        return ApiResult.succeed(shopReviewService.myReview(authService.requireMember(req, res), orderNo), null);
    }

    /** 리뷰 쓰기·고치기 {rating, content, images: [url]} */
    @PostMapping("/orders/{orderNo}/review")
    public ApiResult<?> saveReview(@PathVariable String orderNo, @RequestBody Map<String, Object> body, HttpServletRequest req, HttpServletResponse res) {
        Object rating = body.get("rating");
        Object imgs = body.get("images");
        List<String> images = new ArrayList<>();
        if (imgs instanceof List) for (Object o : (List<?>) imgs) images.add(String.valueOf(o));
        shopReviewService.save(authService.requireMember(req, res), orderNo, rating == null ? null : num(rating.toString()),
            (String) body.get("content"), images);
        return ApiResult.succeed(null, null);
    }

    @PostMapping("/orders/{orderNo}/review/delete")
    public ApiResult<?> deleteReview(@PathVariable String orderNo, HttpServletRequest req, HttpServletResponse res) {
        shopReviewService.delete(authService.requireMember(req, res), orderNo);
        return ApiResult.succeed(null, null);
    }

    /** 리뷰 사진 올리기 (로그인 회원, 10MB 이하 이미지) → {location} */
    @PostMapping("/review/upload")
    public ApiResult<?> uploadReviewImage(@RequestParam(name = "file") MultipartFile file, HttpServletRequest req, HttpServletResponse res) throws Exception {
        authService.requireMember(req, res);
        if (file.isEmpty() || file.getSize() > 10L * 1024 * 1024) throw new WifiException("사진은 10MB 이하로 올려 주세요.");
        Map<String, Object> r = new HashMap<>();
        r.put("location", serverOrigin + "/file/" + commonService.insertFile(file));
        return ApiResult.succeed(r, null);
    }

    /** 환불 신청 (사용 여부 확인 후 관리자가 처리) */
    @PostMapping("/orders/{orderNo}/refund")
    public ApiResult<?> requestRefund(@PathVariable String orderNo, @RequestBody Map<String, Object> body,
                                      HttpServletRequest req, HttpServletResponse res) {
        shopOrderService.requestRefund(authService.requireMember(req, res), orderNo, body.get("reason") == null ? null : String.valueOf(body.get("reason")));
        return ApiResult.succeed(null, null);
    }

    /** 주문서 기본값: 지난 주문의 이메일·휴대폰, 없으면 로그인 번호 (본인에게만, 가림 없이) */
    @GetMapping("/me/checkout")
    public ApiResult<?> checkoutDefaults(HttpServletRequest req, HttpServletResponse res) {
        WifiMemberDto member = authService.requireMember(req, res);
        List<ShopOrderDto> orders = shopOrderService.myOrders(member);
        Map<String, Object> m = new HashMap<>();
        m.put("email", orders.isEmpty() ? null : orders.get(0).getEmail());
        m.put("tel", orders.isEmpty() ? member.getTel() : orders.get(0).getTel());
        return ApiResult.succeed(m, null);
    }

    /** 손님에게 보여줄 주문 값만 */
    private static Map<String, Object> view(ShopOrderDto o) {
        Map<String, Object> m = new HashMap<>();
        m.put("orderNo", o.getOrderNo());
        m.put("productCode", o.getProductCode());
        m.put("productName", o.getProductName());
        m.put("totalKrw", o.getTotalKrw());
        m.put("shipKrw", o.getShipKrw());
        m.put("pointUsed", o.getPointUsed());
        m.put("payKrw", o.getPayKrw());
        m.put("email", o.getEmail());
        m.put("tel", WifiAuthService.maskTel(o.getTel()));
        m.put("paymentStatus", o.getPaymentStatus());
        m.put("issueStatus", o.getIssueStatus());
        m.put("registDt", o.getRegistDt());
        m.put("refundStatus", o.getRefundStatus());
        m.put("productType", o.getProductType());
        m.put("unitCount", o.getUnitCount());
        m.put("earnPoint", o.getEarnPoint());
        m.put("shipName", o.getShipName());
        m.put("shipAddr", StringUtils.trimToEmpty(o.getShipAddr1()) + " " + StringUtils.trimToEmpty(o.getShipAddr2()));
        m.put("shipStatus", o.getShipStatus());
        m.put("courier", o.getCourier());
        m.put("trackingNo", o.getTrackingNo());
        m.put("refundKrw", o.getRefundKrw());
        m.put("refundPoint", o.getRefundPoint());
        return m;
    }

    private static Integer num(String s) {
        return s.matches("\\d{1,6}") ? Integer.parseInt(s) : null;
    }

    @ExceptionHandler(WifiException.class)
    public ResponseEntity<ApiResult<?>> shopError(WifiException e) {
        return ResponseEntity.status(e.getResponseCode().getHttpStatus()).body(ApiResult.failed(e.getMessage(), e.getResponseCode()));
    }

    private static ResponseEntity<?> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResult.succeed(null, null));
    }
}
