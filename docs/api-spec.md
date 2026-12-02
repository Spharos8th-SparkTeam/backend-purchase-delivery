# backend-purchase-delivery API 정의서 (구매/배송 서비스)

> 회원 식별은 Gateway 연동 전 `X-Member-UUID` 헤더로 받는다.
> 금액 단위는 USD 단일 통화다. (currencyCode 필드를 두지 않는다)
> 조회 API는 trade/shipment 스냅샷만 사용하며 상품·회원 서비스 호출이 없다.

| 요구사항 이름 | HTTP 메소드 | Version | URI | 비고 |
|---|---|---|---|---|
| 구매 내역 목록 조회 | GET | /api/v1 | /orders | Header: X-Member-UUID. 결제 완료 이후 phase만 |
| 판매 내역 목록 조회 | GET | /api/v1 | /orders/sell | Header: X-Member-UUID. 결제 완료 이후 phase만 |
| 거래 상세 조회 | GET | /api/v1 | /orders/{tradeId} | tradeId = trade UUID. statusLogs 포함 |
| 구매 확정 | POST | /api/v1 | /orders/{tradeId}/confirm | stub: FEATURE_NOT_READY |
| 거래 취소 요청 | POST | /api/v1 | /orders/{tradeId}/cancel | stub: FEATURE_NOT_READY. body: cancelReasonCode, cancelDetail |
| 배송 조회 | GET | /api/v1 | /orders/{tradeId}/shipments | 거래 당사자만. checkpoints 포함 |

## 조회 동작

- 목록: 해당 회원의 거래 중 `REQUESTED` / `AWAITING_PAYMENT` 제외, `paidAt IS NOT NULL`만. 결제 전 취소(`CANCELED` + `paidAt` null)는 제외. 없으면 `[]`
- 상세: 당사자만. 없으면 `TRADE_NOT_FOUND(404, 4400)`, 권한 없으면 `NOT_AUTHORIZED_OTHER(403, 4300)`
- `tradeId` 또는 `X-Member-UUID` 형식이 UUID가 아니면 `INVALID_REQUEST(400, 4002)`. 응답은 `ErrorResponseDto`
- 배송: 당사자만. 배송 없으면 `SHIPMENT_NOT_FOUND(404, 4401)`

## stub 동작

- 확정/취소: `FEATURE_NOT_READY(501, 5100)`
