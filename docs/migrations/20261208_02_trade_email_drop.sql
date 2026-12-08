-- P1 step 2: email 컬럼 제거 (구버전 앱이 email 을 쓰지 않게 된 뒤 실행)
-- step 1(nullable) 적용 및 신규 앱 배포·안정화 이후에만 실행한다.

USE trade;

ALTER TABLE trade
  DROP COLUMN seller_email,
  DROP COLUMN buyer_email;
