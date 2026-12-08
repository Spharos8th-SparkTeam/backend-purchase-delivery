-- P1 step 1: 기존 trade DB 업그레이드 (앱 배포 전 실행)
-- buyer_email / seller_email 이 NOT NULL(기본값 없음)이면
-- 새 엔티티 INSERT가 두 컬럼을 생략해 MySQL strict 모드에서 실패한다.
-- ddl-auto: update 는 기존 컬럼을 제거하지 않으므로 수동 ALTER 가 필요하다.
--
-- 대상: 이미 email 컬럼이 있는 MySQL trade 스키마
-- 신규 설치는 docs/schema.sql 만 사용한다.
-- schema.sql 에는 email 컬럼이 없고, fee_rate_percent 와 trade_message_outbox 가 포함되어 있다.
-- 신규 설치 후 Hibernate ddl-auto: update 에 의존하지 않아도 앱 기동에 필요한 DDL 이 맞춰진다.

USE trade;

ALTER TABLE trade
  MODIFY COLUMN seller_email VARCHAR(254) NULL COMMENT '판매자 이메일 스냅샷 (deprecated, nullable)',
  MODIFY COLUMN buyer_email VARCHAR(254) NULL COMMENT '구매자 이메일 스냅샷 (deprecated, nullable)';
