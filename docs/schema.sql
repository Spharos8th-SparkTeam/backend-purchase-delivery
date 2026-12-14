-- backend-purchase-delivery 스키마
-- 소유 테이블: cancel_reason, trade, processed_event, trade_status_log, trade_message_outbox, shipment, shipment_checkpoint
-- ERD에서는 created_at/updated_at 을 BaseEntity 공통으로 생략한다.
-- 물리 DDL에는 JPA BaseEntity 매핑이 있는 테이블에 created_at/updated_at 을 둔다.
-- 신규 설치는 이 파일만으로 앱 기동에 필요한 테이블/컬럼을 맞춘다.
--
-- [식별자 정책]
-- 팀 합의에 따라 서비스 내부 연관도 UUID 컬럼으로 둔다.
-- (trade_status_log.trade_uuid, shipment.trade_uuid, shipment_checkpoint.shipment_uuid)
-- id BIGINT 는 테이블 PK 전용이며, 동일 서비스 연관을 Long FK 로 바꾸지 않는다.
--
-- [통화 정책]
-- 금액 단위는 USD 단일 통화다. trade 에 currency_code 컬럼을 두지 않는다.
--
-- [기존 DB 업그레이드]
-- trade.buyer_email / trade.seller_email 은 더 이상 쓰지 않는다 (이 파일에도 없다).
-- 이미 해당 NOT NULL 컬럼이 있는 DB는 앱 배포 전에
-- docs/migrations/20261208_01_trade_email_nullable.sql 을 적용한다.
-- 구버전 트래픽이 끝난 뒤 20261208_02_trade_email_drop.sql 로 컬럼을 제거한다.
-- ddl-auto: update 만으로는 컬럼이 제거되지 않는다.

CREATE DATABASE IF NOT EXISTS trade
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_0900_ai_ci;

USE trade;

-- -----------------------------------------------------
-- cancel_reason: 취소 사유 기준정보 (드롭박스)
-- -----------------------------------------------------
CREATE TABLE cancel_reason (
  id BIGINT NOT NULL AUTO_INCREMENT,
  reason_code VARCHAR(40) NOT NULL COMMENT '코드 (CHANGED_MIND 등) → DB/API에 저장',
  label VARCHAR(100) NOT NULL COMMENT '화면 문구 (단순 변심)',
  sort_order INT NOT NULL COMMENT '목록 정렬',
  PRIMARY KEY (id),
  UNIQUE KEY uk_cancel_reason (reason_code)
) COMMENT='거래 취소 사유 기준정보';

-- -----------------------------------------------------
-- trade: 거래 원장
-- -----------------------------------------------------
CREATE TABLE trade (
  id BIGINT NOT NULL AUTO_INCREMENT,
  trade_uuid CHAR(36) NOT NULL COMMENT '외부/API용 거래 식별자',
  product_uuid CHAR(36) NOT NULL COMMENT '거래 대상 상품 UUID (상품 서비스 참조)',
  seller_uuid CHAR(36) NOT NULL COMMENT '판매자 회원 UUID',
  buyer_uuid CHAR(36) NOT NULL COMMENT '구매자 회원 UUID',
  phase VARCHAR(32) NOT NULL COMMENT '거래 단계 (수락대기→결제→배송→확정/취소 등)',
  payment_status VARCHAR(32) NOT NULL COMMENT '결제/환불 상태 (거래 단계와 별도)',
  seller_nickname VARCHAR(30) NOT NULL COMMENT '판매자 닉네임 스냅샷 (구매 시점)',
  buyer_nickname VARCHAR(30) NOT NULL COMMENT '구매자 닉네임 스냅샷',
  product_title VARCHAR(100) NOT NULL COMMENT '상품명 스냅샷',
  product_thumbnail_key VARCHAR(255) NOT NULL COMMENT '상품 대표 이미지 키 스냅샷',
  product_price_amount DECIMAL(12,2) NOT NULL COMMENT '상품 가격 스냅샷 (USD)',
  delivery_fee_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '배송비 스냅샷 (USD)',
  membership_applied TINYINT(1) NOT NULL DEFAULT 0 COMMENT '결제 시 멤버십 적용 여부',
  fee_rate_percent DECIMAL(5,2) NOT NULL DEFAULT 10.00 COMMENT '수수료율 (%)',
  buyer_recipient_name VARCHAR(100) NULL COMMENT '구매자 수령인 이름',
  buyer_phone_number VARCHAR(30) NULL COMMENT '구매자 연락처 스냅샷',
  buyer_address_line VARCHAR(255) NULL COMMENT '구매자 배송 주소',
  buyer_address_detail VARCHAR(150) NULL COMMENT '구매자 상세 주소',
  buyer_city VARCHAR(100) NULL COMMENT '구매자 도시 스냅샷',
  buyer_admin_area VARCHAR(100) NULL COMMENT '구매자 주/지역 스냅샷',
  buyer_country VARCHAR(40) NULL COMMENT '구매자 국가 스냅샷',
  buyer_postcode VARCHAR(20) NULL COMMENT '구매자 우편번호',
  customs_clearance_code VARCHAR(30) NULL COMMENT '통관고유부호 (해외 통관용)',
  seller_recipient_name VARCHAR(100) NULL COMMENT '판매자(반송) 수령인 이름',
  seller_phone_number VARCHAR(30) NULL COMMENT '판매자 연락처 스냅샷',
  seller_address_line VARCHAR(255) NULL COMMENT '판매자 주소',
  seller_address_detail VARCHAR(150) NULL COMMENT '판매자 상세 주소',
  seller_city VARCHAR(100) NULL COMMENT '판매자 도시 스냅샷',
  seller_admin_area VARCHAR(100) NULL COMMENT '판매자 주/지역 스냅샷',
  seller_country VARCHAR(40) NULL COMMENT '판매자 국가 스냅샷',
  seller_postcode VARCHAR(20) NULL COMMENT '판매자 우편번호',
  payout_holder_name VARCHAR(100) NULL COMMENT '정산 계좌 예금주 스냅샷',
  payout_bank_name VARCHAR(100) NULL COMMENT '정산 은행명 스냅샷',
  payout_bank_code VARCHAR(20) NULL COMMENT '정산 은행 코드 스냅샷',
  payout_account_cipher VARCHAR(512) NULL COMMENT '정산 계좌번호 암호문',
  payout_encryption_key_id VARCHAR(64) NULL COMMENT '정산 계좌 암호 키 ID',
  cancel_reason_code VARCHAR(40) NULL COMMENT '취소 사유 코드',
  cancel_detail VARCHAR(500) NULL COMMENT '취소 상세 설명',
  canceled_by_uuid CHAR(36) NULL COMMENT '취소를 요청/실행한 회원 UUID',
  accept_due_at DATETIME(6) NULL COMMENT '판매자 수락 기한',
  accepted_at DATETIME(6) NULL COMMENT '판매자 수락 시각',
  payment_uuid CHAR(36) NULL COMMENT '결제 서비스 payment UUID (payment-bound 이후 저장)',
  paid_at DATETIME(6) NULL COMMENT '결제 완료 시각',
  delivered_at DATETIME(6) NULL COMMENT '배송 완료 시각',
  confirm_due_at DATETIME(6) NULL COMMENT '구매 확정 기한 (보통 배송완료+N일)',
  confirmed_at DATETIME(6) NULL COMMENT '구매 확정 시각',
  cancel_requested_at DATETIME(6) NULL COMMENT '취소 요청 시각',
  canceled_at DATETIME(6) NULL COMMENT '취소 확정 시각',
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_trade_uuid (trade_uuid),
  KEY ix_trade_buyer (buyer_uuid, phase, created_at),
  KEY ix_trade_seller (seller_uuid, phase, created_at),
  KEY ix_trade_product (product_uuid),
  KEY ix_trade_accept_due (phase, accept_due_at),
  KEY ix_trade_confirm_due (phase, confirm_due_at),
  KEY ix_trade_payment_uuid (payment_uuid)
) COMMENT='거래 원장. 정산 계좌 스냅샷(payout_*)은 판매자 수락 이후 거래에 복사';

-- -----------------------------------------------------
-- processed_event: Kafka 결제 이벤트 멱등 키
-- -----------------------------------------------------
CREATE TABLE processed_event (
  event_id CHAR(36) NOT NULL COMMENT 'Kafka 이벤트 ID',
  event_type VARCHAR(80) NOT NULL COMMENT 'PAYMENT_SUCCEEDED / PAYMENT_REFUNDED 등',
  processed_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '처리 시각',
  PRIMARY KEY (event_id)
) COMMENT='결제 Kafka 이벤트 소비 멱등';

-- -----------------------------------------------------
-- payment_anomaly: 보정이 필요한 결제 이벤트
-- -----------------------------------------------------
CREATE TABLE payment_anomaly (
  id BIGINT NOT NULL AUTO_INCREMENT,
  event_id CHAR(36) NOT NULL COMMENT 'Kafka 이벤트 ID',
  event_type VARCHAR(80) NOT NULL COMMENT '이벤트 타입',
  trade_uuid CHAR(36) NULL COMMENT '거래 UUID',
  payment_uuid CHAR(36) NULL COMMENT '이벤트 결제 UUID',
  reason VARCHAR(80) NOT NULL COMMENT 'CANCELED_TRADE_PAID / PAYMENT_UUID_MISMATCH 등',
  detail VARCHAR(500) NULL COMMENT '운영 보정용 상세',
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  resolved_at DATETIME(6) NULL COMMENT '수동 보정 완료 시각',
  PRIMARY KEY (id),
  KEY ix_payment_anomaly_trade (trade_uuid, created_at),
  KEY ix_payment_anomaly_reason (reason, resolved_at)
) COMMENT='결제-거래 불일치 보정 대상';

-- -----------------------------------------------------
-- failed_payment_event: Kafka 재시도 소진 실패 기록
-- -----------------------------------------------------
CREATE TABLE failed_payment_event (
  id BIGINT NOT NULL AUTO_INCREMENT,
  topic VARCHAR(120) NOT NULL COMMENT '원본 토픽',
  partition_no INT NOT NULL COMMENT '파티션',
  record_offset BIGINT NOT NULL COMMENT '오프셋',
  payload LONGTEXT NOT NULL COMMENT '원본 페이로드',
  error_message VARCHAR(500) NULL COMMENT '마지막 오류 메시지',
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  KEY ix_failed_payment_event_topic (topic, created_at)
) COMMENT='결제 이벤트 재시도 소진 후 수동 재처리 대상';

-- -----------------------------------------------------
-- trade_status_log: 거래 단계 이력
-- -----------------------------------------------------
CREATE TABLE trade_status_log (
  id BIGINT NOT NULL AUTO_INCREMENT,
  from_phase VARCHAR(32) NULL COMMENT '이전 단계 (최초면 NULL)',
  to_phase VARCHAR(32) NOT NULL COMMENT '바뀐 단계',
  actor_uuid CHAR(36) NULL COMMENT '누가 바꿨는지 (시스템 자동이면 NULL)',
  reason_text VARCHAR(200) NULL COMMENT '짧은 메모',
  trade_uuid CHAR(36) NOT NULL COMMENT '어느 거래 이력인지',
  occurred_at DATETIME(6) NOT NULL COMMENT '단계 전환 시각',
  PRIMARY KEY (id),
  KEY ix_trade_status_log (trade_uuid, occurred_at)
) COMMENT='거래 단계 이력';

-- -----------------------------------------------------
-- trade_message_outbox: 채팅 시스템 메시지 발송 대기
-- -----------------------------------------------------
CREATE TABLE trade_message_outbox (
  id BIGINT NOT NULL AUTO_INCREMENT,
  trade_uuid CHAR(36) NOT NULL COMMENT '어느 거래 메시지인지',
  system_code VARCHAR(40) NOT NULL COMMENT '시스템 메시지 코드',
  chat_room_uuid CHAR(36) NOT NULL COMMENT '채팅방 UUID',
  actor_member_uuid CHAR(36) NOT NULL COMMENT '발송 주체 회원 UUID',
  content VARCHAR(500) NOT NULL COMMENT '시스템 메시지 본문',
  status VARCHAR(20) NOT NULL COMMENT 'PENDING / SENT',
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_trade_message_outbox_trade_code (trade_uuid, system_code),
  KEY ix_trade_message_outbox_status (status)
) COMMENT='거래 채팅 시스템 메시지 outbox';

-- -----------------------------------------------------
-- shipment: 배송(운송장)
-- -----------------------------------------------------
CREATE TABLE shipment (
  id BIGINT NOT NULL AUTO_INCREMENT,
  shipment_uuid CHAR(36) NOT NULL COMMENT '배송 공개 식별자',
  trade_uuid CHAR(36) NOT NULL COMMENT '어느 거래의 배송인지 (거래당 1개)',
  courier_name VARCHAR(50) NOT NULL COMMENT '택배사',
  tracking_number VARCHAR(64) NOT NULL COMMENT '운송장 번호',
  status VARCHAR(20) NOT NULL DEFAULT 'READY' COMMENT '현재 상태 (READY / SHIPPED / DELIVERED 등)',
  shipped_at DATETIME(6) NULL COMMENT '출고(발송) 시각',
  delivered_at DATETIME(6) NULL COMMENT '배송 완료 시각 (완료 전엔 NULL)',
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_shipment_uuid (shipment_uuid),
  UNIQUE KEY uk_shipment_trade (trade_uuid),
  KEY ix_shipment_tracking (courier_name, tracking_number)
) COMMENT='거래당 배송 하나';

-- -----------------------------------------------------
-- shipment_checkpoint: 택배 스캔 이력
-- -----------------------------------------------------
CREATE TABLE shipment_checkpoint (
  id BIGINT NOT NULL AUTO_INCREMENT,
  shipment_uuid CHAR(36) NOT NULL COMMENT '어느 운송장 이력인지',
  status_code VARCHAR(40) NOT NULL COMMENT '스캔 상태 코드',
  description VARCHAR(255) NOT NULL COMMENT '집화완료, 배송출발 같은 설명',
  occurred_at DATETIME(6) NOT NULL COMMENT '그 스캔이 일어난 시각',
  PRIMARY KEY (id),
  KEY ix_checkpoint_shipment (shipment_uuid, occurred_at)
) COMMENT='택배사 조회 스캔 이력';

-- -----------------------------------------------------
-- seed: 취소 사유
-- -----------------------------------------------------
INSERT INTO cancel_reason (reason_code, label, sort_order) VALUES
  ('CHANGED_MIND', '단순 변심', 10),
  ('NOT_AS_DESCRIBED', '상품 설명과 다름', 20),
  ('DAMAGED', '파손 또는 하자', 30),
  ('SELLER_UNRESPONSIVE', '판매자 미응답', 40),
  ('OTHER', '기타', 50);
