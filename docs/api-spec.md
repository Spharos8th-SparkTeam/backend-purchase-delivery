# backend-purchase-delivery API 정의서 (구매/배송 서비스)

> 회원 식별은 Gateway 연동 전 `X-Member-UUID` 헤더로 받는다.
> 금액 단위는 USD 단일 통화다. (currencyCode 필드를 두지 않는다)
> 조회 API는 trade/shipment 스냅샷만 사용하며 상품·회원 서비스 호출이 없다.

| 요구사항 이름 | HTTP 메소드 | Version | URI | 비고 |
|---|---|---|---|---|
| 구매 신청 | POST | /api/v1 | /orders | Header: X-Member-UUID. body: productId, chatRoomId, buyerNickname, sellerNickname. 상품 상세와 채팅방을 조회해 상품·구매자·판매자를 대조한다. 닉네임은 요청 body 스냅샷으로 저장하며 회원 서비스를 조회하지 않는다. 거래와 발송 대상을 같이 저장한 뒤 거래 UUID로 채팅 메시지를 보낸다 |
| 구매 내역 목록 조회 | GET | /api/v1 | /orders | Header: X-Member-UUID. 결제 완료 이후 phase만 |
| 판매 내역 목록 조회 | GET | /api/v1 | /orders/sell | Header: X-Member-UUID. 결제 완료 이후 phase만 |
| 마이페이지 구매 판매 건수 | GET | /api/v1 | /orders/counts | Header: X-Member-UUID. 목록과 동일 조건. purchaseCount, saleCount |
| 거래 상세 조회 | GET | /api/v1 | /orders/{tradeId} | tradeId = trade UUID. statusLogs, paymentUuid 포함 |
| 결제 요청 바인딩 | POST | /api/v1 | /internal/orders/{tradeId}/payment-bound | 결제 서비스. body: paymentUuid, previousPaymentUuid(재결제 시). AWAITING_PAYMENT이고 구매자 배송지 스냅샷이 있을 때 연결 |
| 구매자 배송지 저장 | POST | /api/v1 | /orders/{tradeId}/buyer-address | 구매자만. body: addressId. AWAITING_PAYMENT이고 paymentUuid 미연결일 때 회원 주소록을 조회해 buyer_* 스냅샷 저장. Checkout 전 호출 |
| 구매 수락 | POST | /api/v1 | /orders/{tradeId}/accept | 판매자만. body: addressId. REQUESTED일 때 AWAITING_PAYMENT. 판매자 발송지를 거래에 복사한다. 응답에 상품 금액, 수수료율, 수수료, 실수령액. 결제 상태는 PENDING. 커밋 후 PAYMENT_REQUEST |
| 구매 거절 | POST | /api/v1 | /orders/{tradeId}/reject | 판매자만. REQUESTED일 때 CANCELED. 상품 상태는 바꾸지 않는다. 커밋 후 PURCHASE_REJECTED |
| 구매 확정 | POST | /api/v1 | /orders/{tradeId}/confirm | 구매자만. PAID, SHIPPING, DELIVERED일 때 CONFIRMED. 배송 완료 전이면 수령 확인으로 배송 완료 처리 |
| 취소 사유 목록 조회 | GET | /api/v1 | /cancel-reasons | Header: X-Member-UUID. sort_order 오름차순. 없으면 [] |
| 거래 취소 | POST | /api/v1 | /orders/{tradeId}/cancel | 당사자만. body: cancelReasonCode, cancelDetail |
| 운송장 등록 | POST | /api/v1 | /orders/{tradeId}/shipments | 판매자만. PAID일 때. body: courierName, trackingNumber. 단계는 SHIPPING |
| 배송 조회 | GET | /api/v1 | /orders/{tradeId}/shipments | 거래 당사자만. checkpoints 포함 |

## 조회 동작

- 목록: 해당 회원의 거래 중 `REQUESTED` / `AWAITING_PAYMENT` 제외, `paidAt IS NOT NULL`만. 결제 전 취소(`CANCELED` + `paidAt` null)는 제외. 없으면 `[]`
- 상세: 당사자만. 없으면 `TRADE_NOT_FOUND(404, 4400)`, 권한 없으면 `NOT_AUTHORIZED_OTHER(403, 4300)`. 응답에 `paymentUuid`. `payment-bound` 이후 결제 대기(`AWAITING_PAYMENT`)에서도 UUID가 있을 수 있다. 결제 완료 여부는 `paymentStatus`/`phase`로 판단한다
- 결제 연동: Checkout URL 반환 전 `POST /api/v1/internal/orders/{tradeId}/payment-bound`로 `paymentUuid` 사전 연결(결제 전 취소 Session expire용). 재결제 시 `previousPaymentUuid`에 현재 연결 UUID를 넣고, 기존 결제가 `FAILED`/`CANCELED`/`EXPIRED`일 때만 교체한다. 성공 반영은 Kafka Topic `payment.events`의 `PAYMENT_SUCCEEDED`만 사용 (`AWAITING_PAYMENT` → `PAID`, 연결된 `paymentUuid`와 일치할 때만). `PAYMENT_REFUNDED`는 동일 UUID일 때 `paymentStatus=REFUNDED`만 반영(phase 유지). `PAYMENT_FAILED`/`PAYMENT_EXPIRED`/`PAYMENT_CANCELED`는 대기 중 결제를 `FAILED`로 둔다. HTTP `payment-succeeded`는 사용하지 않는다
- `tradeId` 또는 `X-Member-UUID` 형식이 UUID가 아니면 `INVALID_REQUEST(400, 4002)`. 응답은 `ErrorResponseDto`
- 배송: 당사자만. 배송 없으면 `SHIPMENT_NOT_FOUND(404, 4401)`. `paymentStatus=REFUNDED`면 `TRADE_PAYMENT_REFUNDED(409, 4909)`
- 구매자 배송지 저장: 구매자만. body `addressId`. 회원 주소록에 없으면 `INVALID_REQUEST(400, 4002)`. `AWAITING_PAYMENT`가 아니거나 이미 `paymentUuid`가 있으면 `TRADE_BUYER_ADDRESS_NOT_UPDATABLE(409, 4910)`. 권한 없으면 `NOT_AUTHORIZED_OTHER(403, 4300)`. 성공 시 `buyer_recipient_name` / `buyer_phone_number` / `buyer_address_line` / `buyer_address_detail` / `buyer_city` / `buyer_admin_area` / `buyer_country` / `buyer_postcode` 스냅샷. `paymentUuid` 연결 전에는 재호출로 덮어쓴다
- 결제 요청 바인딩: 구매자만. 구매자 배송지 스냅샷이 없으면 `TRADE_BUYER_ADDRESS_REQUIRED(409, 4911)`
- 구매 수락: 판매자만. body `addressId`. 판매자 주소 목록에 없으면 `INVALID_REQUEST(400, 4002)`. `REQUESTED`가 아니면 `TRADE_NOT_ACCEPTABLE(409, 4904)`. 성공 시 발송지 스냅샷(`seller_recipient_name` / `seller_phone_number` / `seller_address_line` / `seller_address_detail` / `seller_city` / `seller_admin_area` / `seller_country` / `seller_postcode`), `accepted_at`, 결제 상태는 `PENDING`, 응답의 수수료는 상품 금액 × `fee_rate_percent`, 상태 이력 `구매 수락`
- 거래 상세: 구매자·판매자 주소 스냅샷 필드를 포함한다
- 구매 거절: 판매자만. `REQUESTED`가 아니면 `TRADE_NOT_REJECTABLE(409, 4906)`. 성공 시 `CANCELED`, 결제 상태 `CANCELED`, 상태 이력 `구매 거절`. 상품 상태는 바꾸지 않는다
- 구매 확정: 구매자만. `PAID` / `SHIPPING` / `DELIVERED`가 아니면 `TRADE_NOT_CONFIRMABLE(409, 4900)`. `paymentStatus=REFUNDED`면 `TRADE_PAYMENT_REFUNDED(409, 4909)`. 배송 완료 전 확정은 `delivered_at`을 확정 시각으로 채운 뒤 `CONFIRMED`. 성공 시 `confirmed_at`, 상태 이력 `구매 확정`
- 취소 사유: `reasonCode`, `label`, `sortOrder`. 내부 id는 반환하지 않는다
- 거래 취소: 당사자만. 결제 전(`REQUESTED` / `AWAITING_PAYMENT`)은 `CANCELED`. `AWAITING_PAYMENT`이고 `paymentUuid`가 있으면 결제 `POST /api/v1/payments/{paymentUuid}/cancel` 후 취소. 결제가 이미 완료면 `TRADE_PAYMENT_ALREADY_COMPLETED(409, 4908)`. 결제 후(`PAID` / `SHIPPING` / `DELIVERED`)는 관리자 처리 전 `CANCEL_REQUESTED`. `CONFIRMED`는 `TRADE_NOT_CANCELABLE(409, 4901)`. 사유는 기준정보의 `reasonCode`로 저장. 없으면 `CANCEL_REASON_NOT_FOUND(400, 4003)`
- 운송장 등록: 판매자만. `PAID`가 아니면 `TRADE_NOT_SHIPPABLE(409, 4903)`. `paymentStatus=REFUNDED`면 `TRADE_PAYMENT_REFUNDED(409, 4909)`. 택배사 이름과 운송장 번호는 판매자가 입력한 텍스트다. 등록 후 단계는 `SHIPPING`
- 구매 확정과 배송 완료 후 취소는 같은 거래를 잠근 뒤 단계를 검사한다. 동시에 들어오면 하나만 성공하고 나머지는 `409`
