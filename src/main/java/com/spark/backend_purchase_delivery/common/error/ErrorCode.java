package com.spark.backend_purchase_delivery.common.error;

import lombok.Getter;

@Getter
public enum ErrorCode {

    MISSING_PATH_VARIABLE(400, 4000, "필수 경로 변수가 누락되었습니다"),
    MISSING_MEMBER_UUID(400, 4001, "회원 식별자가 누락되었습니다"),
    INVALID_REQUEST(400, 4002, "잘못된 요청입니다"),
    CANCEL_REASON_NOT_FOUND(400, 4003, "취소 사유를 찾을 수 없습니다"),
    NOT_AUTHORIZED_OTHER(403, 4300, "권한이 없습니다"),
    TRADE_NOT_CONFIRMABLE(409, 4900, "현재 단계에서는 구매를 확정할 수 없습니다"),
    TRADE_NOT_CANCELABLE(409, 4901, "현재 단계에서는 거래를 취소할 수 없습니다"),
    TRADE_NOT_SHIPPABLE(409, 4903, "결제 완료된 거래만 운송장을 등록할 수 있습니다"),
    TRADE_NOT_ACCEPTABLE(409, 4904, "현재 단계에서는 구매를 수락할 수 없습니다"),
    TRADE_NOT_REJECTABLE(409, 4906, "현재 단계에서는 구매를 거절할 수 없습니다"),
    TRADE_NOT_PAYABLE(409, 4907, "현재 단계에서는 결제 정보를 연결할 수 없습니다"),
    TRADE_PAYMENT_ALREADY_COMPLETED(409, 4908, "이미 결제가 완료되어 거래를 취소할 수 없습니다"),
    TRADE_PAYMENT_REFUNDED(409, 4909, "환불된 거래에서는 해당 작업을 할 수 없습니다"),
    TRADE_BUYER_ADDRESS_NOT_UPDATABLE(409, 4910, "현재 단계에서는 구매자 배송지를 저장할 수 없습니다"),
    TRADE_BUYER_ADDRESS_REQUIRED(409, 4911, "결제 연결 전 구매자 배송지를 저장해야 합니다"),
    PRODUCT_NOT_ON_SALE(409, 4902, "판매중인 상품만 구매 신청할 수 있습니다"),
    CHAT_ROOM_MISMATCH(409, 4905, "이 채팅방에서는 구매 신청할 수 없습니다"),
    PROFILE_NOT_AVAILABLE(403, 4301, "회원 프로필을 조회할 수 없습니다"),
    UPSTREAM_FAILED(502, 5200, "상품 또는 회원 정보를 조회하지 못했습니다"),
    TRADE_NOT_FOUND(404, 4400, "거래를 찾을 수 없습니다"),
    SHIPMENT_NOT_FOUND(404, 4401, "배송 정보를 찾을 수 없습니다"),
    FEATURE_NOT_READY(501, 5100, "DB 연동 전 단계입니다. 곧 제공됩니다"),
    INTERNAL_SERVER_ERROR(500, 5000, "서버 내부 오류입니다");

    private final int httpStatus;
    private final int code;
    private final String message;

    ErrorCode(int httpStatus, int code, String message) {
        this.httpStatus = httpStatus;
        this.code = code;
        this.message = message;
    }
}