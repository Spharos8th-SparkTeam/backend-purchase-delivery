-- 로컬/연동 테스트용 목데이터 (구매 내역 + 판매 내역)
-- 사전조건: docs/schema.sql 실행 완료
-- 재실행 시 중복이면 아래 DELETE 후 다시 INSERT

USE trade;

-- 재시드용 (이 파일에서 쓰는 UUID만 삭제)
DELETE FROM shipment_checkpoint
WHERE shipment_uuid IN (
  'cccccccc-cccc-cccc-cccc-cccccccccccc',
  'ffffffff-ffff-ffff-ffff-ffffffffffff'
);
DELETE FROM shipment
WHERE shipment_uuid IN (
  'cccccccc-cccc-cccc-cccc-cccccccccccc',
  'ffffffff-ffff-ffff-ffff-ffffffffffff'
);
DELETE FROM trade_status_log
WHERE trade_uuid IN (
  'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',
  'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb',
  'dddddddd-dddd-dddd-dddd-dddddddddddd',
  'eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee'
);
DELETE FROM trade
WHERE trade_uuid IN (
  'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',
  'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb',
  'dddddddd-dddd-dddd-dddd-dddddddddddd',
  'eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee'
);

-- 테스트 회원
-- 구매자(나): 11111111-1111-1111-1111-111111111111
-- 판매자(상대): 22222222-2222-2222-2222-222222222222
-- 구매자(상대): 33333333-3333-3333-3333-333333333333

-- =====================================================
-- 1) 구매 내역용: 내가 산 건 (buyer = 1111...)
--    GET /api/v1/orders + X-Member-UUID: 1111...
-- =====================================================

-- 1-1) 배송중 (목록 + 상세 + 배송 조회)
INSERT INTO trade (
  trade_uuid, product_uuid, seller_uuid, buyer_uuid,
  phase, payment_status,
  seller_nickname, buyer_nickname, seller_email, buyer_email,
  product_title, product_thumbnail_key, product_price_amount, delivery_fee_amount,
  membership_applied,
  buyer_recipient_name, buyer_address_line, buyer_address_detail, buyer_postcode,
  paid_at, accepted_at
) VALUES (
  'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',
  'p1111111-1111-1111-1111-111111111111',
  '22222222-2222-2222-2222-222222222222',
  '11111111-1111-1111-1111-111111111111',
  'SHIPPING', 'PAID',
  'sellerKim', 'buyerLee', 'seller@example.com', 'buyer@example.com',
  'Nike Dunk Low', 'products/thumb/dunk-low.jpg', 120.00, 5.00,
  0,
  '이은', 'Seoul Gangnam', '101호', '06236',
  '2026-11-28 10:00:00', '2026-11-27 18:00:00'
);

INSERT INTO trade_status_log (from_phase, to_phase, actor_uuid, reason_text, trade_uuid, occurred_at) VALUES
  (NULL, 'REQUESTED', '11111111-1111-1111-1111-111111111111', '구매 요청', 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa', '2026-11-27 17:00:00'),
  ('REQUESTED', 'AWAITING_PAYMENT', '22222222-2222-2222-2222-222222222222', '판매 수락', 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa', '2026-11-27 18:00:00'),
  ('AWAITING_PAYMENT', 'PAID', '11111111-1111-1111-1111-111111111111', '결제 완료', 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa', '2026-11-28 10:00:00'),
  ('PAID', 'SHIPPING', '22222222-2222-2222-2222-222222222222', '출고', 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa', '2026-11-29 09:00:00');

INSERT INTO shipment (
  shipment_uuid, trade_uuid, courier_name, tracking_number, status, shipped_at
) VALUES (
  'cccccccc-cccc-cccc-cccc-cccccccccccc',
  'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',
  'CJ대한통운', '123456789012', 'SHIPPED', '2026-11-29 09:00:00'
);

INSERT INTO shipment_checkpoint (shipment_uuid, status_code, description, occurred_at) VALUES
  ('cccccccc-cccc-cccc-cccc-cccccccccccc', 'PICKED_UP', '집화완료', '2026-11-29 09:30:00'),
  ('cccccccc-cccc-cccc-cccc-cccccccccccc', 'IN_TRANSIT', '이동중', '2026-11-29 15:00:00');

-- 1-2) 결제완료 (목록만, 아직 배송 없음)
INSERT INTO trade (
  trade_uuid, product_uuid, seller_uuid, buyer_uuid,
  phase, payment_status,
  seller_nickname, buyer_nickname, seller_email, buyer_email,
  product_title, product_thumbnail_key, product_price_amount, delivery_fee_amount,
  membership_applied,
  buyer_recipient_name, buyer_address_line, buyer_address_detail, buyer_postcode,
  paid_at, accepted_at
) VALUES (
  'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb',
  'p2222222-2222-2222-2222-222222222222',
  '22222222-2222-2222-2222-222222222222',
  '11111111-1111-1111-1111-111111111111',
  'PAID', 'PAID',
  'sellerKim', 'buyerLee', 'seller@example.com', 'buyer@example.com',
  'LEGO Star Wars', 'products/thumb/lego-sw.jpg', 89.99, 3.00,
  0,
  '이은', 'Seoul Gangnam', '101호', '06236',
  '2026-11-30 12:00:00', '2026-11-30 11:00:00'
);

INSERT INTO trade_status_log (from_phase, to_phase, actor_uuid, reason_text, trade_uuid, occurred_at) VALUES
  (NULL, 'REQUESTED', '11111111-1111-1111-1111-111111111111', '구매 요청', 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb', '2026-11-30 10:00:00'),
  ('REQUESTED', 'AWAITING_PAYMENT', '22222222-2222-2222-2222-222222222222', '판매 수락', 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb', '2026-11-30 11:00:00'),
  ('AWAITING_PAYMENT', 'PAID', '11111111-1111-1111-1111-111111111111', '결제 완료', 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb', '2026-11-30 12:00:00');

-- 1-3) 목록에 안 나와야 하는 건 (REQUESTED, paid_at NULL)
INSERT INTO trade (
  trade_uuid, product_uuid, seller_uuid, buyer_uuid,
  phase, payment_status,
  seller_nickname, buyer_nickname, seller_email, buyer_email,
  product_title, product_thumbnail_key, product_price_amount, delivery_fee_amount,
  membership_applied
) VALUES (
  'dddddddd-dddd-dddd-dddd-dddddddddddd',
  'p3333333-3333-3333-3333-333333333333',
  '22222222-2222-2222-2222-222222222222',
  '11111111-1111-1111-1111-111111111111',
  'REQUESTED', 'PENDING',
  'sellerKim', 'buyerLee', 'seller@example.com', 'buyer@example.com',
  'Hidden Purchase', 'products/thumb/hidden.jpg', 50.00, 0.00,
  0
);

-- =====================================================
-- 2) 판매 내역용: 내가 판 건 (seller = 1111...)
--    GET /api/v1/orders/sell + X-Member-UUID: 1111...
-- =====================================================

-- 2-1) 배송완료 (판매 목록 + 상세 + 배송)
INSERT INTO trade (
  trade_uuid, product_uuid, seller_uuid, buyer_uuid,
  phase, payment_status,
  seller_nickname, buyer_nickname, seller_email, buyer_email,
  product_title, product_thumbnail_key, product_price_amount, delivery_fee_amount,
  membership_applied,
  buyer_recipient_name, buyer_address_line, buyer_address_detail, buyer_postcode,
  paid_at, accepted_at, delivered_at, confirm_due_at
) VALUES (
  'eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee',
  'p4444444-4444-4444-4444-444444444444',
  '11111111-1111-1111-1111-111111111111',
  '33333333-3333-3333-3333-333333333333',
  'DELIVERED', 'PAID',
  'buyerLee', 'buyerPark', 'buyer@example.com', 'park@example.com',
  'Hot Wheels Set', 'products/thumb/hotwheels.jpg', 45.00, 4.00,
  0,
  '박민', 'Busan Haeundae', '502호', '48094',
  '2026-11-25 10:00:00', '2026-11-24 18:00:00', '2026-11-28 16:00:00', '2026-12-05 16:00:00'
);

INSERT INTO trade_status_log (from_phase, to_phase, actor_uuid, reason_text, trade_uuid, occurred_at) VALUES
  (NULL, 'REQUESTED', '33333333-3333-3333-3333-333333333333', '구매 요청', 'eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee', '2026-11-24 17:00:00'),
  ('REQUESTED', 'AWAITING_PAYMENT', '11111111-1111-1111-1111-111111111111', '판매 수락', 'eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee', '2026-11-24 18:00:00'),
  ('AWAITING_PAYMENT', 'PAID', '33333333-3333-3333-3333-333333333333', '결제 완료', 'eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee', '2026-11-25 10:00:00'),
  ('PAID', 'SHIPPING', '11111111-1111-1111-1111-111111111111', '출고', 'eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee', '2026-11-26 09:00:00'),
  ('SHIPPING', 'DELIVERED', NULL, '배송 완료', 'eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee', '2026-11-28 16:00:00');

INSERT INTO shipment (
  shipment_uuid, trade_uuid, courier_name, tracking_number, status, shipped_at, delivered_at
) VALUES (
  'ffffffff-ffff-ffff-ffff-ffffffffffff',
  'eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee',
  '한진택배', '987654321098', 'DELIVERED', '2026-11-26 09:00:00', '2026-11-28 16:00:00'
);

INSERT INTO shipment_checkpoint (shipment_uuid, status_code, description, occurred_at) VALUES
  ('ffffffff-ffff-ffff-ffff-ffffffffffff', 'PICKED_UP', '집화완료', '2026-11-26 09:30:00'),
  ('ffffffff-ffff-ffff-ffff-ffffffffffff', 'IN_TRANSIT', '이동중', '2026-11-27 11:00:00'),
  ('ffffffff-ffff-ffff-ffff-ffffffffffff', 'DELIVERED', '배송완료', '2026-11-28 16:00:00');

-- =====================================================
-- 확인 방법
-- =====================================================
-- Header 공통: X-Member-UUID: 11111111-1111-1111-1111-111111111111
--
-- GET /api/v1/orders
--   → Nike Dunk Low(SHIPPING), LEGO Star Wars(PAID)  2건
--   → Hidden Purchase 는 나오면 안 됨
--
-- GET /api/v1/orders/sell
--   → Hot Wheels Set(DELIVERED)  1건
--
-- GET /api/v1/orders/aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa
--   → 구매 상세 + statusLogs
--
-- GET /api/v1/orders/eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee
--   → 판매 상세 + statusLogs
--
-- GET /api/v1/orders/aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa/shipments
-- GET /api/v1/orders/eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee/shipments
