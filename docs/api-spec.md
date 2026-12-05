# backend-purchase-delivery API 정의서 (구매/배송 서비스)

> 회원 식별은 Gateway 연동 전 `X-Member-UUID` 헤더로 받는다.
> 금액 단위는 USD 단일 통화다. (currencyCode 필드를 두지 않는다)
> 조회 API는 trade/shipment 스냅샷만 사용하며 상품·회원 서비스 호출이 없다.

| 요구사항 이름 | HTTP 메소드 | Version | URI | 비고 |
|---|---|---|---|---|
| 구매 신청 | POST | /api/v1 | /orders | Header: X-Member-UUID. body: productId, chatRoomId. 상품 상세와 회원 프로필을 조회한 뒤 REQUESTED 거래를 만들고 채팅 시스템 메시지를 보낸다 |
| 구매 내역 목록 조회 | GET | /api/v1 | /orders | Header: X-Member-UUID. 결제 완료 이후 phase만 |
| 판매 내역 목록 조회 | GET | /api/v1 | /orders/sell | Header: X-Member-UUID. 결제 완료 이후 phase만 |
| 거래 상세 조회 | GET | /api/v1 | /orders/{tradeId} | tradeId = trade UUID. statusLogs 포함 |
| 구매 확정 | POST | /api/v1 | /orders/{tradeId}/confirm | 구매자만. DELIVERED일 때 CONFIRMED |
| 취소 사유 목록 조회 | GET | /api/v1 | /cancel-reasons | Header: X-Member-UUID. sort_order 오름차순. 없으면 [] |
| 거래 취소 | POST | /api/v1 | /orders/{tradeId}/cancel | 당사자만. body: cancelReasonCode, cancelDetail |
| 배송 조회 | GET | /api/v1 | /orders/{tradeId}/shipments | 거래 당사자만. checkpoints 포함 |

## 조회 동작

- 목록: 해당 회원의 거래 중 `REQUESTED` / `AWAITING_PAYMENT` 제외, `paidAt IS NOT NULL`만. 결제 전 취소(`CANCELED` + `paidAt` null)는 제외. 없으면 `[]`
- 상세: 당사자만. 없으면 `TRADE_NOT_FOUND(404, 4400)`, 권한 없으면 `NOT_AUTHORIZED_OTHER(403, 4300)`
- `tradeId` 또는 `X-Member-UUID` 형식이 UUID가 아니면 `INVALID_REQUEST(400, 4002)`. 응답은 `ErrorResponseDto`
- 배송: 당사자만. 배송 없으면 `SHIPMENT_NOT_FOUND(404, 4401)`
- 구매 확정: 구매자만. 단계가 `DELIVERED`가 아니면 `TRADE_NOT_CONFIRMABLE(409, 4900)`. 성공 시 `CONFIRMED`와 `confirmed_at`, 상태 이력 `구매 확정`
- 취소 사유: `reasonCode`, `label`, `sortOrder`. 내부 id는 반환하지 않는다
- 거래 취소: 당사자만. `REQUESTED` / `AWAITING_PAYMENT`는 `CANCELED`. `DELIVERED`는 `CANCEL_REQUESTED`. `PAID` / `SHIPPING` / `CONFIRMED`는 `TRADE_NOT_CANCELABLE(409, 4901)`. 사유는 기준정보의 `reasonCode`로 저장. 없으면 `CANCEL_REASON_NOT_FOUND(400, 4003)`
- 구매 확정과 배송 완료 후 취소는 같은 거래를 잠근 뒤 단계를 검사한다. 동시에 들어오면 하나만 성공하고 나머지는 `409`
