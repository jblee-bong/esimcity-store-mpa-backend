package com.naver.naverspabackend.controller;

import com.naver.naverspabackend.mybatis.mapper.ShopMapper;
import com.naver.naverspabackend.response.ApiResult;
import com.naver.naverspabackend.service.shop.ShopPricing;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.naver.naverspabackend.annotation.TokenUser;
import com.naver.naverspabackend.dto.UserDto;
import com.naver.naverspabackend.service.shop.ShopOrderService;
import com.naver.naverspabackend.service.shop.ShopReviewService;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;

/** 자사몰 상품 관리 (관리자 Vue). /shop-admin/** 는 ROLE_ADMIN (SecurityConfig). SHOP 채널 행만 바꿈 */
@RestController
@RequestMapping("/shop-admin")
@RequiredArgsConstructor
public class ShopAdminController {

    private final ShopMapper shopMapper;
    private final ShopPricing pricing;
    private final ShopOrderService shopOrderService;
    private final ShopReviewService shopReviewService;

    @PostMapping("/product/list")
    public ApiResult<?> productList(@RequestBody Map<String, Object> param) {
        List<Map<String, Object>> list = shopMapper.adminSelectProducts(StringUtils.trimToNull(str(param.get("q"))));
        Map<String, Integer> min = pricing.minPriceBy(shopMapper.selectPriceRows(false), "listingId");
        list.forEach(r -> r.put("minPrice", min.get(String.valueOf(r.get("listingId")))));
        return ApiResult.succeed(list, null);
    }

    /** 옵션 전체 (autoPrice = 자동 가격, effectivePrice = 실제 판매가) + 스펙표 */
    @PostMapping("/product/detail")
    public ApiResult<?> productDetail(@RequestBody Map<String, Object> param) {
        Map<String, Object> r = new HashMap<>();
        List<Map<String, Object>> skus = shopMapper.adminSelectSkus(id(param, "listingId"));
        pricing.fill(skus);
        r.put("skus", skus);
        r.put("specs", shopMapper.selectSpecs(str(param.get("code"))));
        return ApiResult.succeed(r, null);
    }

    @PostMapping("/product/visible")
    public ApiResult<?> visible(@RequestBody Map<String, Object> param) {
        String yn = str(param.get("visibleYn"));
        if (!"Y".equals(yn) && !"N".equals(yn)) throw new IllegalArgumentException("visibleYn 은 Y / N");
        if (shopMapper.adminUpdateVisible(id(param, "listingId"), yn) == 0) throw new IllegalArgumentException("자사몰 상품이 아닙니다");
        return ApiResult.succeed(null, null);
    }

    @PostMapping("/sku/usable")
    public ApiResult<?> skuUsable(@RequestBody Map<String, Object> param) {
        boolean on = Boolean.parseBoolean(str(param.get("usable")));
        if (shopMapper.adminUpdateSkuUsable(id(param, "listingSkuId"), on ? 1 : 0) == 0) throw new IllegalArgumentException("자사몰 옵션이 아닙니다");
        return ApiResult.succeed(null, null);
    }

    /** 상품명·대표 이미지 (자사몰에 보이는 값만) */
    @PostMapping("/product/update")
    public ApiResult<?> productUpdate(@RequestBody Map<String, Object> param) {
        String name = StringUtils.trimToNull(str(param.get("name")));
        if (name == null) throw new IllegalArgumentException("상품명을 입력해 주세요");
        String cat = StringUtils.trimToNull(str(param.get("categoryId")));
        if (cat != null && !cat.matches("\\d{1,18}")) throw new IllegalArgumentException("카테고리를 다시 골라 주세요");
        if (shopMapper.adminUpdateListing(id(param, "listingId"), name, StringUtils.trimToNull(str(param.get("imageUrl"))),
                cat == null ? null : Long.valueOf(cat)) == 0)
            throw new IllegalArgumentException("자사몰 상품이 아닙니다");
        return ApiResult.succeed(null, null);
    }

    /** 페이업 수수료 1.8% + 부가세 = 1.98% (OrderController 와 같은 값) */
    @Value("${payup.feeRate:0.0198}")
    private double feeRate;

    /** 자사몰 주문 목록 (결제 시도만 한 주문 제외). 수수료·정산가·원가·순익 */
    @PostMapping("/order/list")
    public ApiResult<?> orderList(@RequestBody Map<String, Object> param) {
        List<Map<String, Object>> rows = shopMapper.adminSelectOrders(StringUtils.trimToNull(str(param.get("startDate"))),
            StringUtils.trimToNull(str(param.get("endDate"))), StringUtils.trimToNull(str(param.get("q"))),
            Boolean.TRUE.equals(param.get("refundOnly")), feeRate, StringUtils.trimToNull(str(param.get("productType"))),
            Boolean.TRUE.equals(param.get("shipReadyOnly")));
        for (Map<String, Object> r : rows) {
            long net = ((Number) r.get("payKrw")).longValue() - ((Number) r.get("refundKrw")).longValue();
            long settle = net - ((Number) r.get("feeKrw")).longValue();
            r.put("settleKrw", settle);
            Object cost = r.get("costKrw");
            long costRefund = ((Number) r.get("costRefundKrw")).longValue();
            r.put("profitKrw", cost == null ? null : settle - (((Number) cost).longValue() - costRefund));
        }
        Map<String, Object> out = new HashMap<>();
        out.put("list", rows);
        out.put("feeRate", feeRate);
        return ApiResult.succeed(out, null);
    }

    /** 환불 처리: refundKrw(원)·refundPoint(P). PG 취소 + 포인트 복구. eSIM 공급사 취소는 관리자가 직접 */
    @PostMapping("/order/refund")
    public ApiResult<?> orderRefund(@RequestBody Map<String, Object> param, @TokenUser UserDto admin) {
        String krw = StringUtils.defaultIfBlank(str(param.get("refundKrw")), "0");
        String point = StringUtils.defaultIfBlank(str(param.get("refundPoint")), "0");
        if (!krw.matches("\\d{1,9}") || !point.matches("\\d{1,9}")) throw new IllegalArgumentException("금액·포인트는 숫자로 입력해 주세요");
        shopOrderService.processRefund(str(param.get("orderNo")), Integer.parseInt(krw), Integer.parseInt(point), str(param.get("memo")), admin.getEmail());
        return ApiResult.succeed(null, null);
    }

    /** 공급사에서 돌려받은 eSIM 원가 적기 (환불한 주문, 0 ~ 원가). 나중에 고쳐도 됨 */
    @PostMapping("/order/cost-refund")
    public ApiResult<?> orderCostRefund(@RequestBody Map<String, Object> param) {
        String orderNo = str(param.get("orderNo"));
        Integer krw = optInt(param.get("costRefundKrw"), "돌려받은 원가");
        if (krw == null) throw new IllegalArgumentException("돌려받은 원가를 입력해 주세요 (없으면 0)");
        Map<String, Object> row = shopMapper.adminSelectOrders(null, null, orderNo, false, feeRate, null, false).stream()
            .filter(r -> orderNo.equals(r.get("orderNo"))).findFirst().orElseThrow(() -> new IllegalArgumentException("주문이 없습니다"));
        Object cost = row.get("costKrw");
        if (cost != null && krw > ((Number) cost).longValue()) throw new IllegalArgumentException("원가(" + cost + "원)보다 많이 적을 수 없어요");
        if (shopMapper.setCostRefund(orderNo, krw) == 0) throw new IllegalArgumentException("환불한 주문만 적을 수 있어요");
        return ApiResult.succeed(null, null);
    }

    /** 환불 거절 (사용한 eSIM 등). 사유는 주문 메모에 남음 */
    @PostMapping("/order/refund/reject")
    public ApiResult<?> orderRefundReject(@RequestBody Map<String, Object> param, @TokenUser UserDto admin) {
        shopOrderService.rejectRefund(str(param.get("orderNo")), str(param.get("memo")), admin.getEmail());
        return ApiResult.succeed(null, null);
    }

    /** 장비 발송: 택배사 + 송장번호 (처음이면 손님에게 발송 알림) */
    @PostMapping("/order/ship")
    public ApiResult<?> orderShip(@RequestBody Map<String, Object> param) {
        shopOrderService.ship(str(param.get("orderNo")), str(param.get("courier")), str(param.get("trackingNo")));
        return ApiResult.succeed(null, null);
    }

    /** 장비 반품 입고 (환불한 장비가 돌아옴 → 재고 +, 원가 0) */
    @PostMapping("/order/restock")
    public ApiResult<?> orderRestock(@RequestBody Map<String, Object> param) {
        shopOrderService.restock(str(param.get("orderNo")));
        return ApiResult.succeed(null, null);
    }

    @PostMapping("/order/deliver")
    public ApiResult<?> orderDeliver(@RequestBody Map<String, Object> param) {
        shopOrderService.deliver(str(param.get("orderNo")));
        return ApiResult.succeed(null, null);
    }

    /* ---------- 장비 판매관리 ---------- */

    /** 장비 상품 + 묶음 옵션 */
    @PostMapping("/device/list")
    public ApiResult<?> deviceList() {
        List<Map<String, Object>> list = shopMapper.adminSelectDevices();
        for (Map<String, Object> d : list) d.put("skus", shopMapper.adminSelectDeviceSkus(((Number) d.get("listingId")).longValue()));
        return ApiResult.succeed(list, null);
    }

    /** 장비 상품 수정: 이름·대표 이미지·한 줄 소개·상세 이미지·재고·원가·배송비 */
    @PostMapping("/device/update")
    public ApiResult<?> deviceUpdate(@RequestBody Map<String, Object> param) {
        Map<String, Object> p = new HashMap<>();
        String name = StringUtils.trimToNull(str(param.get("name")));
        if (name == null) throw new IllegalArgumentException("상품명을 입력해 주세요");
        p.put("listingId", id(param, "listingId"));
        p.put("name", name);
        p.put("imageUrl", StringUtils.trimToNull(str(param.get("imageUrl"))));
        p.put("summary", StringUtils.abbreviate(StringUtils.trimToNull(str(param.get("summary"))), 500));
        p.put("detailImages", StringUtils.trimToNull(str(param.get("detailImages"))));
        p.put("stock", optInt(param.get("stock"), "재고"));
        p.put("unitCost", optInt(param.get("unitCost"), "원가"));
        Integer shipKrw = optInt(param.get("shipKrw"), "배송비");
        if (shipKrw == null || shipKrw < 0 || shipKrw > 100000) throw new IllegalArgumentException("배송비를 0~100,000원으로 입력해 주세요 (무료면 0)");
        p.put("shipKrw", shipKrw);
        if (shopMapper.adminUpdateDevice(p) == 0) throw new IllegalArgumentException("장비 상품이 아닙니다");
        return ApiResult.succeed(null, null);
    }

    /** 묶음 옵션 추가·수정: listingSkuId 없으면 추가. {optionName1, unitCount, price, listPrice, earnPoint, usable} */
    @PostMapping("/device/sku/save")
    @Transactional
    public ApiResult<?> deviceSkuSave(@RequestBody Map<String, Object> param) {
        Map<String, Object> p = new HashMap<>();
        String name = StringUtils.trimToNull(str(param.get("optionName1")));
        if (name == null || name.length() > 200) throw new IllegalArgumentException("옵션 이름을 입력해 주세요 (예: CityFi T8 2대)");
        Integer units = optInt(param.get("unitCount"), "대수");
        Integer price = optInt(param.get("price"), "판매가");
        if (units == null || units < 1 || units > 20) throw new IllegalArgumentException("대수는 1~20");
        if (price == null || price <= 0) throw new IllegalArgumentException("판매가를 입력해 주세요");
        Integer earn = optInt(param.get("earnPoint"), "지급 포인트");
        p.put("optionName1", name);
        p.put("unitCount", units);
        p.put("price", price);
        p.put("listPrice", optInt(param.get("listPrice"), "정가"));
        p.put("earnPoint", earn == null ? 0 : earn);
        p.put("usable", Boolean.FALSE.equals(param.get("usable")) ? 0 : 1);
        String sid = StringUtils.trimToNull(str(param.get("listingSkuId")));
        try {
            if (sid == null) {
                p.put("listingId", id(param, "listingId"));
                shopMapper.adminInsertDeviceSku(p);
                shopMapper.adminInsertDeviceListingSku(p);
            } else {
                p.put("listingSkuId", Long.valueOf(sid));
                if (shopMapper.adminUpdateDeviceSku(p) == 0) throw new IllegalArgumentException("옵션을 찾을 수 없습니다");
            }
        } catch (DuplicateKeyException e) {
            throw new IllegalArgumentException("같은 이름의 옵션이 있어요");
        }
        return ApiResult.succeed(null, null);
    }

    /** 비우면 null, 아니면 0 이상 숫자 */
    private static Integer optInt(Object v, String label) {
        String s = StringUtils.trimToNull(str(v));
        if (s == null) return null;
        s = s.replace(",", "");
        if (!s.matches("\\d{1,9}")) throw new IllegalArgumentException(label + "은(는) 0 이상 숫자로 입력해 주세요");
        return Integer.parseInt(s);
    }

    /* ---------- 리뷰 ---------- */

    @PostMapping("/review/list")
    public ApiResult<?> reviewList(@RequestBody Map<String, Object> param) {
        return ApiResult.succeed(shopMapper.adminSelectReviews(StringUtils.trimToNull(str(param.get("q"))), StringUtils.trimToNull(str(param.get("visible"))),
            Boolean.TRUE.equals(param.get("noReply")), Boolean.TRUE.equals(param.get("photoOnly"))), null);
    }

    /** 숨김·다시 보이기 {id, visible, reclaim(숨길 때 포인트 회수), memo} */
    @PostMapping("/review/visible")
    public ApiResult<?> reviewVisible(@RequestBody Map<String, Object> param) {
        shopReviewService.setVisible(id(param, "id"), Boolean.TRUE.equals(param.get("visible")), Boolean.TRUE.equals(param.get("reclaim")), str(param.get("memo")));
        return ApiResult.succeed(null, null);
    }

    /** 답글 (비우면 삭제) */
    @PostMapping("/review/reply")
    public ApiResult<?> reviewReply(@RequestBody Map<String, Object> param) {
        shopReviewService.reply(id(param, "id"), str(param.get("reply")));
        return ApiResult.succeed(null, null);
    }

    /** 네이버 리뷰 엑셀 올리기 → 자사몰 상품 화면 "네이버 구매 후기" */
    @PostMapping("/review/naver-upload")
    public ApiResult<?> reviewNaverUpload(@RequestParam(name = "multipartFile") MultipartFile file) throws Exception {
        return ApiResult.succeed(shopReviewService.importNaverReviews(file.getInputStream()), null);
    }

    /** 리뷰 포인트 기본값 */
    @PostMapping("/review/setting/get")
    public ApiResult<?> reviewSettingGet() {
        return ApiResult.succeed(shopReviewService.settings(), null);
    }

    @PostMapping("/review/setting/save")
    public ApiResult<?> reviewSettingSave(@RequestBody Map<String, Object> param) {
        shopReviewService.saveSettings(param);
        return ApiResult.succeed(null, null);
    }

    /** 홈 띠 배너 목록 (여러 개면 손님 화면에서 돌아가며 보임) */
    @PostMapping("/banner/list")
    public ApiResult<?> bannerList() {
        return ApiResult.succeed(shopMapper.selectBanners(false), null);
    }

    /** 배너 추가·수정 {id?, title, imageUrl, mobileImageUrl?, url?, useYn, sortOrder, startDt?, endDt?} */
    @PostMapping("/banner/save")
    public ApiResult<?> bannerSave(@RequestBody Map<String, Object> param) {
        String title = StringUtils.trimToEmpty(str(param.get("title")));
        String image = StringUtils.trimToEmpty(str(param.get("imageUrl")));
        String mobile = StringUtils.trimToEmpty(str(param.get("mobileImageUrl")));
        String url = StringUtils.trimToEmpty(str(param.get("url")));
        if (title.isEmpty() || title.length() > 100) throw new IllegalArgumentException("배너 이름(이미지 설명)을 100자 이하로 입력해 주세요");
        if (image.isEmpty() || !bannerUrl(image)) throw new IllegalArgumentException("PC 이미지를 올려 주세요");
        if (!bannerUrl(mobile)) throw new IllegalArgumentException("모바일 이미지 주소가 올바르지 않아요");
        if (!bannerUrl(url)) throw new IllegalArgumentException("링크는 https:// 또는 / 로 시작해야 해요");
        String sort = StringUtils.defaultIfBlank(str(param.get("sortOrder")), "0");
        if (!sort.matches("-?\\d{1,5}")) throw new IllegalArgumentException("순서는 숫자로 입력해 주세요");
        Map<String, Object> p = new HashMap<>();
        p.put("title", title);
        p.put("imageUrl", image);
        p.put("mobileImageUrl", mobile);
        p.put("url", url);
        p.put("useYn", "Y".equals(str(param.get("useYn"))) ? "Y" : "N");
        p.put("sortOrder", Integer.parseInt(sort));
        p.put("startDt", bannerDt(param.get("startDt")));
        p.put("endDt", bannerDt(param.get("endDt")));
        if (param.get("id") == null || str(param.get("id")).isEmpty()) shopMapper.insertBanner(p);
        else {
            p.put("id", id(param, "id"));
            shopMapper.updateBanner(p);
        }
        return ApiResult.succeed(null, null);
    }

    @PostMapping("/banner/delete")
    public ApiResult<?> bannerDelete(@RequestBody Map<String, Object> param) {
        shopMapper.deleteBanner(id(param, "id"));
        return ApiResult.succeed(null, null);
    }

    /** 빈값 또는 http(s) 주소·사이트 안 경로. 손님 화면 href/src 로 들어가므로 javascript: 등 차단 */
    private static boolean bannerUrl(String u) {
        return u.isEmpty() || u.matches("(https?://|/(?!/))[^\\s\"<>]{0,250}");
    }

    /** "yyyy-MM-dd HH:mm" 또는 빈값(null = 기간 제한 없음) */
    private static String bannerDt(Object v) {
        String s = StringUtils.trimToNull(str(v));
        if (s != null && !s.matches("\\d{4}-\\d{2}-\\d{2}( \\d{2}:\\d{2}(:\\d{2})?)?")) throw new IllegalArgumentException("기간은 2026-12-18 23:59 형식으로 입력해 주세요");
        return s;
    }

    /** 상품별 리뷰 포인트 {code, textRate, photoRate, minPoint, maxPoint}. 비우면 기본값 */
    @PostMapping("/review/policy/save")
    public ApiResult<?> reviewPolicySave(@RequestBody Map<String, Object> param) {
        Map<String, Object> p = new HashMap<>();
        p.put("code", str(param.get("code")));
        p.put("textRate", optRate(param.get("textRate")));
        p.put("photoRate", optRate(param.get("photoRate")));
        p.put("minPoint", optInt(param.get("minPoint"), "최소 포인트"));
        p.put("maxPoint", optInt(param.get("maxPoint"), "최대 포인트"));
        if (shopMapper.adminSaveReviewPolicy(p) == 0) throw new IllegalArgumentException("상품이 없습니다");
        return ApiResult.succeed(null, null);
    }

    private static BigDecimal optRate(Object v) {
        String s = StringUtils.trimToNull(str(v));
        if (s == null) return null;
        if (!s.matches("\\d{1,3}(\\.\\d{1,2})?") || new BigDecimal(s).compareTo(BigDecimal.valueOf(100)) > 0) throw new IllegalArgumentException("비율은 0~100 숫자로 입력해 주세요");
        return new BigDecimal(s);
    }

    /** 카테고리 (지역 > 나라·패키지) */
    @PostMapping("/category/list")
    public ApiResult<?> categoryList() {
        return ApiResult.succeed(shopMapper.adminSelectCategories(), null);
    }

    /** 카테고리 추가·수정: id 없으면 추가. parentId 없으면 지역 */
    @PostMapping("/category/save")
    public ApiResult<?> categorySave(@RequestBody Map<String, Object> param) {
        Map<String, Object> p = new HashMap<>();
        String name = StringUtils.trimToNull(str(param.get("name")));
        if (name == null || name.length() > 100) throw new IllegalArgumentException("이름을 입력해 주세요 (100자 이내)");
        String parent = StringUtils.trimToNull(str(param.get("parentId")));
        String sort = StringUtils.defaultIfBlank(str(param.get("sort")), "0");
        if ((parent != null && !parent.matches("\\d{1,18}")) || !sort.matches("-?\\d{1,6}")) throw new IllegalArgumentException("상위 지역·순서를 확인해 주세요");
        p.put("name", name);
        p.put("parentId", parent == null ? null : Long.valueOf(parent));
        p.put("sort", Integer.parseInt(sort));
        p.put("popularYn", "Y".equals(str(param.get("popularYn"))) ? "Y" : "N");
        p.put("useYn", "N".equals(str(param.get("useYn"))) ? "N" : "Y");
        String idStr = StringUtils.trimToNull(str(param.get("id")));
        try {
            if (idStr == null) {
                shopMapper.adminInsertCategory(p);
            } else {
                p.put("id", Long.valueOf(idStr));
                if (p.get("parentId") != null && p.get("parentId").equals(p.get("id"))) throw new IllegalArgumentException("자기 자신을 상위로 둘 수 없어요");
                shopMapper.adminUpdateCategory(p);
            }
        } catch (DuplicateKeyException e) {
            throw new IllegalArgumentException("같은 지역에 같은 이름이 있어요");
        }
        return ApiResult.succeed(null, null);
    }

    private static final Set<String> ESIM_TYPES = new HashSet<>(Arrays.asList("01", "03", "05", "06", "07", "99"));

    /** 옵션: 가격 + 옵션명 + 발급 연결(공급사·상품ID·데일리 일수) */
    @PostMapping("/sku/update")
    public ApiResult<?> skuUpdate(@RequestBody Map<String, Object> param) {
        Map<String, Object> p = skuParams(param);
        p.put("listingSkuId", id(param, "listingSkuId"));
        try {
            if (shopMapper.adminUpdateSku(p) == 0) throw new IllegalArgumentException("자사몰 옵션이 아닙니다");
        } catch (DuplicateKeyException e) {
            throw new IllegalArgumentException("같은 상품에 옵션명이 똑같은 옵션이 이미 있습니다");
        }
        return ApiResult.succeed(null, null);
    }

    /** 옵션 입력 검사: 가격(비우면 자동) + 옵션명1~4 + 발급 연결(공급사·상품ID·데일리 일수) */
    private static Map<String, Object> skuParams(Map<String, Object> param) {
        Map<String, Object> p = new HashMap<>();
        String price = StringUtils.trimToNull(str(param.get("price"))); // 비우면 자동 가격
        if (price != null && !price.matches("\\d{1,8}")) throw new IllegalArgumentException("가격은 0 이상 숫자로 입력해 주세요 (비우면 자동 가격)");
        p.put("price", price == null ? null : Integer.parseInt(price));
        for (int i = 1; i <= 4; i++) p.put("optionName" + i, StringUtils.trimToNull(str(param.get("optionName" + i))));
        if (p.get("optionName1") == null) throw new IllegalArgumentException("옵션명1 을 입력해 주세요");
        String type = StringUtils.trimToNull(str(param.get("esimType")));
        String productId = StringUtils.trimToNull(str(param.get("esimProductId")));
        String days = StringUtils.trimToNull(str(param.get("esimProductDays")));
        if (type != null && !ESIM_TYPES.contains(type)) throw new IllegalArgumentException("알 수 없는 공급사 코드: " + type);
        if ((type == null) != (productId == null)) throw new IllegalArgumentException("공급사와 공급사 상품ID 는 같이 입력해 주세요");
        if (days != null && !days.matches("\\d{1,3}")) throw new IllegalArgumentException("데일리 일수는 숫자로 입력해 주세요");
        p.put("esimType", type);
        p.put("esimProductId", productId);
        p.put("esimProductDays", days);
        // 일수 선택 옵션 (ESIMACCESS 데일리): min~max 일수 중 손님이 고름, 가격은 자동만
        String minD = StringUtils.trimToNull(str(param.get("minDays")));
        String maxD = StringUtils.trimToNull(str(param.get("maxDays")));
        if ((minD == null) != (maxD == null)) throw new IllegalArgumentException("최소·최대 일수는 같이 입력해 주세요");
        if (minD != null) {
            if (!minD.matches("\\d{1,3}") || !maxD.matches("\\d{1,3}")) throw new IllegalArgumentException("일수는 숫자로 입력해 주세요");
            int a = Integer.parseInt(minD), b = Integer.parseInt(maxD);
            if (a < 1 || b > 365 || a > b) throw new IllegalArgumentException("일수 범위는 1~365, 최소 ≤ 최대");
            if (!"07".equals(type)) throw new IllegalArgumentException("일수 선택은 ESIMACCESS 데일리 상품만 됩니다");
            p.put("esimProductDays", null); // 가격(있으면)은 최소 일수에만 적용 (최저가 노출용), 나머지 일수는 자동
            p.put("minDays", a);
            p.put("maxDays", b);
        } else {
            p.put("minDays", null);
            p.put("maxDays", null);
        }
        // 화면 탭: 비우면 자동(공급사 데일리 여부)
        String planType = StringUtils.trimToNull(str(param.get("planType")));
        if (planType != null && !Arrays.asList("DAILY", "TOTAL", "UNLIMITED").contains(planType)) throw new IllegalArgumentException("요금제 구분은 DAILY / TOTAL / UNLIMITED 중 하나");
        p.put("planType", planType);
        return p;
    }

    /** 옵션 여러 개 추가 (한 번에 전부 들어가거나, 하나라도 실패하면 전부 취소). items: [{optionName1~4, esimType, esimProductId, esimProductDays, price}] */
    @PostMapping("/sku/create")
    @Transactional
    public ApiResult<?> skuCreate(@RequestBody Map<String, Object> param) {
        long listingId = id(param, "listingId");
        Object items = param.get("items");
        if (!(items instanceof List) || ((List<?>) items).isEmpty()) throw new IllegalArgumentException("추가할 옵션이 없습니다");
        if (((List<?>) items).size() > 500) throw new IllegalArgumentException("한 번에 500개까지 추가할 수 있어요");
        int n = 0;
        for (Object o : (List<?>) items) {
            @SuppressWarnings("unchecked")
            Map<String, Object> p = skuParams((Map<String, Object>) o);
            if (p.get("esimProductId") == null) throw new IllegalArgumentException(p.get("optionName1") + ": 발급 연결(공급사 상품)이 없습니다");
            p.put("listingId", listingId);
            try {
                if (shopMapper.adminInsertSku(p) == 0) throw new IllegalArgumentException("자사몰 상품이 아닙니다");
            } catch (DuplicateKeyException e) {
                throw new IllegalArgumentException("이미 있는 옵션명입니다: " + p.get("optionName1") + " / " + StringUtils.defaultString((String) p.get("optionName2")));
            }
            shopMapper.adminInsertShopSku(p);
            n++;
        }
        return ApiResult.succeed(n, null);
    }

    /** 새 상품 (상품 마스터 + 자사몰, 처음엔 숨김) */
    @PostMapping("/product/create")
    @Transactional
    public ApiResult<?> productCreate(@RequestBody Map<String, Object> param) {
        String code = StringUtils.trimToNull(str(param.get("code")));
        String name = StringUtils.trimToNull(str(param.get("name")));
        if (code == null || code.length() > 100) throw new IllegalArgumentException("판매자코드를 입력해 주세요 (예: EA 그리스)");
        if (name == null) throw new IllegalArgumentException("상품명을 입력해 주세요");
        String type = "DEVICE".equals(str(param.get("productType"))) ? "DEVICE" : "ESIM";
        try {
            shopMapper.adminInsertProduct(type, code, name);
        } catch (DuplicateKeyException e) {
            throw new IllegalArgumentException("이미 있는 판매자코드입니다: " + code);
        }
        shopMapper.adminInsertShopListing(code, name, StringUtils.trimToNull(str(param.get("imageUrl"))));
        return ApiResult.succeed(null, null);
    }

    /** 공급사 상품 검색 (옵션 추가용). type: TSIM / TUGE / WORLDMOVE / ESIMACCESS */
    @PostMapping("/api-item/search")
    public ApiResult<?> apiItemSearch(@RequestBody Map<String, Object> param) {
        String type = str(param.get("type"));
        if (!ShopPricing.SUPPLIER_BY_ESIM_TYPE.containsValue(type)) throw new IllegalArgumentException("공급사를 골라 주세요");
        return ApiResult.succeed(shopMapper.adminSearchApiItems(type, StringUtils.trimToNull(str(param.get("q")))), null);
    }

    private static final String[] SPEC_PLANS = {"DAILY", "UNLIMITED", "TOTAL"};
    private static final String[] SPEC_FIELDS = {"title", "carrier", "network", "dayCount", "dataReset", "topup", "afterQuota",
        "installWhere", "validPeriod", "localNumber", "callSms", "hotspot", "usageCheck"};

    @PostMapping("/spec/get")
    public ApiResult<?> specGet(@RequestBody Map<String, Object> param) {
        return ApiResult.succeed(shopMapper.selectSpecs(str(param.get("code"))), null);
    }

    /** 스펙 저장: specs = [{planType: DAILY|UNLIMITED|TOTAL, title, carrier, …}] (없는 planType 은 삭제) */
    @PostMapping("/spec/save")
    @Transactional
    public ApiResult<?> specSave(@RequestBody Map<String, Object> param) {
        String code = StringUtils.trimToNull(str(param.get("code")));
        if (code == null) throw new IllegalArgumentException("판매자코드가 없습니다");
        Object specs = param.get("specs");
        if (!(specs instanceof List)) throw new IllegalArgumentException("스펙이 없습니다");
        Set<String> kept = new HashSet<>();
        for (Object o : (List<?>) specs) {
            @SuppressWarnings("unchecked")
            Map<String, Object> in = (Map<String, Object>) o;
            String planType = str(in.get("planType"));
            if (!Arrays.asList(SPEC_PLANS).contains(planType)) throw new IllegalArgumentException("planType 은 DAILY / UNLIMITED / TOTAL");
            Map<String, Object> p = new HashMap<>();
            p.put("code", code);
            p.put("planType", planType);
            for (String f : SPEC_FIELDS) {
                String v = StringUtils.trimToNull(str(in.get(f)));
                if (v != null && v.length() > ("title".equals(f) ? 1000 : "carrier".equals(f) ? 5000 : 100)) throw new IllegalArgumentException(f + " 이(가) 너무 깁니다");
                p.put(f, v);
            }
            shopMapper.adminSaveSpec(p);
            kept.add(planType);
        }
        for (String t : SPEC_PLANS) if (!kept.contains(t)) shopMapper.adminDeleteSpec(code, t);
        return ApiResult.succeed(null, null);
    }

    /** 자동 가격으로: 상품마다 제일 싼 옵션 가격은 그대로, 나머지 고정 가격을 지움. listingId 없으면 자사몰 전체 */
    @PostMapping("/product/auto-price")
    public ApiResult<?> autoPrice(@RequestBody Map<String, Object> param) {
        Long listingId = param.get("listingId") == null ? null : id(param, "listingId");
        return ApiResult.succeed(shopMapper.adminClearFixedPrices(listingId), null);
    }

    /* ---------- 가격 규칙: 스마트스토어와 같은 TB_ESIM_PRICE / TB_ESIM_PRICE_PRODUCT (스마트스토어 충전 가격에도 쓰임) ---------- */

    @PostMapping("/price-rule/list")
    public ApiResult<?> ruleList() {
        Map<String, Object> r = new HashMap<>();
        r.put("types", shopMapper.selectPriceRules());
        r.put("products", shopMapper.selectPriceProductRules());
        return ApiResult.succeed(r, null);
    }

    /** 공급사 규칙 수정 (행 추가·삭제는 안 함) */
    @PostMapping("/price-rule/save")
    public ApiResult<?> ruleSave(@RequestBody Map<String, Object> param) {
        Map<String, Object> p = weights(param);
        String type = StringUtils.trimToNull(str(param.get("type")));
        if (type == null) throw new IllegalArgumentException("공급사(type)가 없습니다");
        p.put("type", type);
        p.put("exchangeRate", positive(param.get("exchangeRate"), "환율", false));
        p.put("exchangeWeight", positive(param.get("exchangeWeight"), "환율 가중치", false));
        Object d = param.get("shopDiscount");
        double discount = d == null || StringUtils.isBlank(d.toString()) ? 0 : number(d, "자사몰 할인율");
        if (discount < 0 || discount > 50) throw new IllegalArgumentException("자사몰 할인율은 0~50% 사이로 넣어 주세요");
        p.put("shopDiscount", discount);
        if (shopMapper.adminSavePriceRule(p) == 0) throw new IllegalArgumentException("TB_ESIM_PRICE 에 " + type + " 행이 없습니다");
        return ApiResult.succeed(null, null);
    }

    /** 상품별 규칙 추가·수정. originProductNo 또는 자사몰 상품 code */
    @PostMapping("/price-rule/product/save")
    public ApiResult<?> productRuleSave(@RequestBody Map<String, Object> param) {
        Map<String, Object> p = weights(param);
        Long no = param.get("originProductNo") == null ? null : id(param, "originProductNo");
        if (no == null) no = shopMapper.selectOriginProductNo(str(param.get("code")));
        if (no == null) throw new IllegalArgumentException("스마트스토어 상품번호를 찾을 수 없습니다 (상품별 규칙은 스마트스토어 상품 기준)");
        p.put("originProductNo", no);
        p.put("exchangeRate", positive(param.get("exchangeRate"), "환율", true));
        shopMapper.adminSavePriceProductRule(p);
        return ApiResult.succeed(null, null);
    }

    @PostMapping("/price-rule/product/delete")
    public ApiResult<?> productRuleDelete(@RequestBody Map<String, Object> param) {
        return ApiResult.succeed(shopMapper.adminDeletePriceProductRule(id(param, "originProductNo")), null);
    }

    /** weight1~5: 모두 0 초과 숫자 (예 1.4 = 원가의 1.4배) */
    private static Map<String, Object> weights(Map<String, Object> param) {
        Map<String, Object> p = new HashMap<>();
        for (int i = 1; i <= 5; i++) {
            double w = (Double) positive(param.get("weight" + i), "weight" + i, false);
            if (w > 10) throw new IllegalArgumentException("weight" + i + " 는 배수입니다 (예: 1.4). 10 이하로 입력해 주세요");
            p.put("weight" + i, w);
        }
        return p;
    }

    private static Object positive(Object o, String label, boolean nullable) {
        if (o == null || StringUtils.isBlank(o.toString())) {
            if (nullable) return null;
            throw new IllegalArgumentException(label + " 을(를) 입력해 주세요");
        }
        double v = number(o, label);
        if (v <= 0) throw new IllegalArgumentException(label + " 은(는) 0 보다 커야 합니다");
        return v;
    }

    private static double number(Object o, String label) {
        try {
            return Double.parseDouble(String.valueOf(o));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(label + " 을(를) 숫자로 입력해 주세요");
        }
    }

    private static String str(Object o) {
        return o == null ? null : o.toString();
    }

    private static long id(Map<String, Object> param, String key) {
        Object v = param.get(key);
        if (v == null || !StringUtils.isNumeric(v.toString())) throw new IllegalArgumentException(key + " 가 없습니다");
        return Long.parseLong(v.toString());
    }
}
