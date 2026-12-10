package com.naver.naverspabackend.service.wifi;

import com.naver.naverspabackend.dto.WifiCategoryDto;
import com.naver.naverspabackend.dto.WifiDeviceDto;
import com.naver.naverspabackend.dto.WifiMemberDto;
import com.naver.naverspabackend.dto.WifiOrderDto;
import com.naver.naverspabackend.dto.WifiPointLogDto;
import com.naver.naverspabackend.dto.WifiProductDto;
import com.naver.naverspabackend.dto.WifiSubscriptionDto;
import java.util.List;
import java.util.Map;

public interface WifiService {

    /** PayUp orderNumber 접두어. /external/payup/success 에서 이 접두어면 포켓와이파이 흐름으로 분기 */
    String ORDER_PREFIX = "WF";

    List<WifiDeviceDto> myDevices(WifiMemberDto member);

    /** 바로 내 장비로 등록 (먼저 등록한 계정이 주인). 다른 계정에 있으면 "이미 등록된 장비" */
    WifiDeviceDto registerDevice(WifiMemberDto member, String sn, String nickname);

    /** 장비 별명 변경 (빈 값이면 지워서 SN 으로 표시) */
    void renameDevice(WifiMemberDto member, String sn, String nickname);

    void releaseDevice(WifiMemberDto member, String sn);

    /** 와이파이 이름·비밀번호, 화면 언어, 데이터 절약 모드 (3.16, 실시간) */
    Map<String, Object> deviceSettings(WifiMemberDto member, String sn);

    /** 장비 설정 변경 (3.15). null 인 값은 그대로 유지. code = 재인증 번호 */
    void updateDeviceSettings(WifiMemberDto member, String sn, String wifiPwd, String deviceLang, String blackList, String code);

    /** 장비 상태(3.10, 캐시) + 요금제 목록(3.7, 캐시) */
    Map<String, Object> deviceDetail(WifiMemberDto member, String sn);

    List<WifiCategoryDto> categories(WifiMemberDto member, String sn);

    List<WifiProductDto> products(WifiMemberDto member, String sn, Long categoryId);

    WifiProductDto productDetail(WifiMemberDto member, String sn, String productCode);

    /** 판매 중인 요금제로 갈 수 있는 나라 전체 [{iso, name}] (나라 검색·여러 나라 선택용) */
    java.util.List<java.util.Map<String, String>> coverage(WifiMemberDto member, String sn);

    /**
     * 고른 나라(ISO)를 모두 쓸 수 있는 요금제(full)와, 다 되는 게 없을 때 가장 많이 되는 요금제(partial, 최대 5개).
     * shortcut: 여러 요금제 조합 추천은 TUGE 다중 요금제 동작 확인 후 추가
     */
    java.util.Map<String, Object> productsByCountries(WifiMemberDto member, String sn, java.util.List<String> isos);

    /**
     * 주문 생성. period = 일(월)수 (기간선택 상품만, 나머지는 1). 금액 = 판매가 x period. 포인트로 전액이면 바로 충전.
     * autoCharge = 자동충전 켜기: 일반 결제창 대신 카드등록(빌링) 페이지로 보냄
     */
    Map<String, Object> createOrder(WifiMemberDto member, String sn, String productCode, int period, int usePoint, String startDate, boolean autoCharge);

    /** 자동충전 다음 회차 주문 (PAY_READY, 포인트 안 씀). 상품이 판매 중이 아니면 null */
    WifiOrderDto newAutoOrder(WifiSubscriptionDto sub, String reason);

    /** 빌링키 결제 승인 후: PAY_READY → PAID (transactionId null 이면 포인트 전액 → POINT_ONLY), 포인트 차감, 충전 */
    void billingPaid(WifiOrderDto order, String transactionId);

    /** PG 전액 취소 (자동충전 주문은 빌링 취소 API). 성공이면 "SUCCESS" */
    String cancelPg(WifiOrderDto order, String reason);

    /** PayUp 결제 완료 콜백 처리 */
    String capturePayment(String transactionId, String orderNo, String amount);

    /** Thymeleaf 결제 페이지 모델 (PAY_READY 아니면 null) */
    Map<String, Object> payPageModel(String orderNo);

    Map<String, Object> orderResult(WifiMemberDto member, String orderNo);

    List<WifiOrderDto> myOrders(WifiMemberDto member);

    /** 사용자 환불 신청 (충전 완료 주문, 1회). 처리는 관리자가 */
    void requestRefund(WifiMemberDto member, String orderNo, String reason);

    List<WifiPointLogDto> myPointLogs(WifiMemberDto member);

    /** 쿠폰 등록 → 포인트 적립. 반환: 적립 포인트 */
    int redeemCoupon(WifiMemberDto member, String code);

    /** 쿠폰번호에 쓰는 글자 (헷갈리는 0 O 1 I L 제외) */
    String COUPON_CHARS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";

    /** 입력한 쿠폰번호 정리: 대시·공백 빼고 대문자. 형식이 아니면 null */
    static String normalizeCoupon(String raw) {
        String c = raw == null ? "" : raw.replaceAll("[^A-Za-z0-9]", "").toUpperCase();
        return c.length() == 12 && c.chars().allMatch(ch -> COUPON_CHARS.indexOf(ch) >= 0) ? c : null;
    }

    /** TUGE 개통/주문. 재시도 배치에서도 호출 */
    void fulfill(WifiOrderDto order);

    /** 충전 실패 확정: PG 취소 + 포인트 복구 */
    void failAndRefund(WifiOrderDto order, String reason);
}
