package com.naver.naverspabackend.mybatis.mapper;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import com.naver.naverspabackend.dto.ShopOrderDto;

/** 자사몰(SHOP 채널) 조회. 상품 마스터 TB_CATALOG_* + 판매처 TB_CHANNEL_* + 스펙 TB_ESIM_SPEC. 가격은 ShopPricing */
@Mapper
public interface ShopMapper {

    /* ---------- 자사몰 (공개) ---------- */

    /** 자사몰에 보이는 상품 (q: 상품명·코드·스펙 나라 목록 검색, null 이면 전체) */
    List<Map<String, Object>> selectProducts(@Param("q") String q);

    /** 가격 계산용 옵션 줄 (listingId, code + ShopPricing 입력). visibleOnly=false 면 자사몰 상품 전체 */
    List<Map<String, Object>> selectPriceRows(@Param("visibleOnly") boolean visibleOnly);

    /** 자사몰에 보이는 상품 1개 (없거나 숨김이면 null) */
    Map<String, Object> selectProduct(@Param("code") String code);

    /** 그 상품의 판매 가능한 옵션 (원가 행이 있는 것만) */
    List<Map<String, Object>> selectSkus(@Param("code") String code);

    List<Map<String, Object>> selectSpecs(@Param("code") String code);

    /* ---------- 관리자 ---------- */

    /** 자사몰 상품 전체 (숨김·판매중지 포함) + 옵션 집계 */
    List<Map<String, Object>> adminSelectProducts(@Param("q") String q);

    /** 자사몰 상품 하나의 옵션 전체 (사용 안 함·원가 없음 포함) */
    List<Map<String, Object>> adminSelectSkus(@Param("listingId") long listingId);

    int adminUpdateVisible(@Param("listingId") long listingId, @Param("visibleYn") String visibleYn);

    int adminUpdateSkuUsable(@Param("listingSkuId") long listingSkuId, @Param("usable") int usable);

    int adminUpdateListing(@Param("listingId") long listingId, @Param("name") String name, @Param("imageUrl") String imageUrl,
                           @Param("categoryId") Long categoryId);

    /* ---------- 카테고리 ---------- */

    List<Map<String, Object>> selectCategories();

    List<Map<String, Object>> adminSelectCategories();

    int adminInsertCategory(Map<String, Object> p);

    int adminUpdateCategory(Map<String, Object> p);

    /** p: listingSkuId, price(null = 자동 가격), optionName1~4, esimType, esimProductId, esimProductDays */
    int adminUpdateSku(Map<String, Object> p);

    /** 상품마다 제일 싼 고정 가격 옵션은 두고 나머지 고정 가격을 지움 (listingId null = 자사몰 전체) */
    int adminClearFixedPrices(@Param("listingId") Long listingId);

    /* ---------- 가격 규칙 (스마트스토어와 같은 TB_ESIM_PRICE / TB_ESIM_PRICE_PRODUCT) ---------- */

    List<Map<String, Object>> selectPriceRules();

    /** 상품별 규칙 + 자사몰 상품 코드·이름 */
    List<Map<String, Object>> selectPriceProductRules();

    /** p: type, exchangeRate, exchangeWeight, weight1~5 */
    int adminSavePriceRule(Map<String, Object> p);

    /** p: originProductNo, exchangeRate, weight1~5 (있으면 수정) */
    int adminSavePriceProductRule(Map<String, Object> p);

    int adminDeletePriceProductRule(@Param("originProductNo") long originProductNo);

    Long selectOriginProductNo(@Param("code") String code);

    /* ---------- 등록 ---------- */

    int adminInsertProduct(@Param("productType") String productType, @Param("code") String code, @Param("name") String name);

    int adminInsertShopListing(@Param("code") String code, @Param("name") String name, @Param("imageUrl") String imageUrl);

    /** p: listingId, optionName1~4, esimType, esimProductId, esimProductDays */
    int adminInsertSku(Map<String, Object> p);

    /** p: listingId, optionName1~4, price(null = 자동) */
    int adminInsertShopSku(Map<String, Object> p);

    List<Map<String, Object>> adminSearchApiItems(@Param("type") String type, @Param("q") String q);

    /** p: code, planType + 스펙 13칸 */
    int adminSaveSpec(Map<String, Object> p);

    int adminDeleteSpec(@Param("code") String code, @Param("planType") String planType);

    /* ---------- 주문 ---------- */

    int insertOrder(ShopOrderDto order);

    ShopOrderDto findOrderByNo(@Param("orderNo") String orderNo);
    List<ShopOrderDto> reviewAskTargets();
    int markReviewAsk(@Param("id") long id);

    List<ShopOrderDto> selectMemberOrders(@Param("memberId") long memberId);

    int changePaymentStatus(@Param("id") long id, @Param("from") String from, @Param("to") String to, @Param("transactionId") String transactionId);

    int updateIssue(@Param("id") long id, @Param("status") String status, @Param("error") String error);

    /* ---------- 발급 ---------- */

    Long selectShopStoreId();

    Map<String, Object> selectIssueTemplate(@Param("skuId") long skuId, @Param("esimType") String esimType);

    int updateTbOrderEsim(@Param("id") long id, @Param("esimProductId") String esimProductId, @Param("esimProductDays") String esimProductDays);

    int setTbOrderId(@Param("id") long id, @Param("orderId") long orderId);

    List<Map<String, Object>> selectIssuingOrders();

    /* ---------- 환불 ---------- */

    int requestRefund(@Param("id") long id, @Param("memberId") long memberId, @Param("reason") String reason);

    int completeRefund(@Param("id") long id, @Param("from") String from, @Param("to") String to,
                       @Param("prevKrw") int prevKrw, @Param("prevPoint") int prevPoint,
                       @Param("totalKrw") int totalKrw, @Param("totalPoint") int totalPoint, @Param("memo") String memo);

    int rejectRefund(@Param("orderNo") String orderNo, @Param("memo") String memo);

    List<Map<String, Object>> adminSelectOrders(@Param("startDate") String startDate, @Param("endDate") String endDate,
                                                @Param("q") String q, @Param("refundOnly") boolean refundOnly, @Param("feeRate") double feeRate,
                                                @Param("productType") String productType, @Param("shipReadyOnly") boolean shipReadyOnly);

    /* ---------- 장비 ---------- */

    List<Map<String, Object>> selectDevices();

    Map<String, Object> selectDevice(@Param("code") String code);

    List<Map<String, Object>> selectDeviceSkus(@Param("code") String code);

    int takeStock(@Param("code") String code, @Param("n") int n);

    int returnStock(@Param("code") String code, @Param("n") int n);

    int setShipStatus(@Param("id") long id, @Param("from") String from, @Param("to") String to);

    int setCostRefund(@Param("orderNo") String orderNo, @Param("krw") int krw);

    int markRestocked(@Param("orderNo") String orderNo);

    int shipOrder(@Param("orderNo") String orderNo, @Param("courier") String courier, @Param("trackingNo") String trackingNo);

    List<Map<String, Object>> adminSelectDevices();

    List<Map<String, Object>> adminSelectDeviceSkus(@Param("listingId") long listingId);

    int adminUpdateDevice(Map<String, Object> p);

    int adminInsertDeviceSku(Map<String, Object> p);

    int adminInsertDeviceListingSku(Map<String, Object> p);

    int adminUpdateDeviceSku(Map<String, Object> p);

    /* ---------- 리뷰 ---------- */

    Map<String, Object> selectReviewSummary(@Param("code") String code);

    List<Map<String, Object>> selectReviews(@Param("code") String code, @Param("limit") int limit);

    Map<String, Object> selectExtReviewSummary(@Param("code") String code);

    /** 네이버 상품주문번호 → 자사 상품코드 (TB_ORDER 원상품번호 → 판매처 상품) */
    String findCodeByNaverProductOrder(@Param("productOrderId") String productOrderId);

    /** 외부 판매처 상품명 → 자사 상품코드 */
    String findCodeByListingName(@Param("name") String name);

    int hideExtReview(@Param("sourceKey") String sourceKey);

    /** 1 = 새로 넣음, 2 = 바뀜, 0 = 그대로 */
    int upsertExtReview(Map<String, Object> p);

    Map<String, Object> findReviewByOrderId(@Param("shopOrderId") long shopOrderId);

    Map<String, Object> findReviewById(@Param("id") long id);

    int insertReview(Map<String, Object> p);

    int updateReview(Map<String, Object> p);

    int setReviewPoint(@Param("id") long id, @Param("point") int point);

    int deleteReview(@Param("id") long id);

    int setReviewVisible(@Param("id") long id, @Param("yn") String yn, @Param("memo") String memo);

    int setReviewReply(@Param("id") long id, @Param("reply") String reply);

    List<Map<String, Object>> adminSelectReviews(@Param("q") String q, @Param("visible") String visible,
                                                 @Param("noReply") boolean noReply, @Param("photoOnly") boolean photoOnly);

    Map<String, Object> selectReviewPolicy(@Param("code") String code);

    int adminSaveReviewPolicy(Map<String, Object> p);

    List<Map<String, Object>> selectShopCodes();

    int saveShopCode(@Param("cd") String cd, @Param("value") String value);

    /** 홈 띠 배너. activeOnly = 손님 화면용 (켜짐 + 기간 안) */
    List<Map<String, Object>> selectBanners(@Param("activeOnly") boolean activeOnly);

    int insertBanner(Map<String, Object> p);

    int updateBanner(Map<String, Object> p);

    int deleteBanner(@Param("id") long id);
}
