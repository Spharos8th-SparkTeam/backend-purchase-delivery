-- 거래 배송지/발송지 스냅샷에 전화·도시·주·국가를 추가한다.
-- 기존 행은 NULL로 두고, 이후 주소 저장/수락 시점에 채운다.

ALTER TABLE trade
  ADD COLUMN buyer_phone_number VARCHAR(30) NULL COMMENT '구매자 연락처 스냅샷' AFTER buyer_recipient_name,
  ADD COLUMN buyer_city VARCHAR(100) NULL COMMENT '구매자 도시 스냅샷' AFTER buyer_address_detail,
  ADD COLUMN buyer_admin_area VARCHAR(100) NULL COMMENT '구매자 주/지역 스냅샷' AFTER buyer_city,
  ADD COLUMN buyer_country VARCHAR(40) NULL COMMENT '구매자 국가 스냅샷' AFTER buyer_admin_area,
  ADD COLUMN seller_phone_number VARCHAR(30) NULL COMMENT '판매자 연락처 스냅샷' AFTER seller_recipient_name,
  ADD COLUMN seller_city VARCHAR(100) NULL COMMENT '판매자 도시 스냅샷' AFTER seller_address_detail,
  ADD COLUMN seller_admin_area VARCHAR(100) NULL COMMENT '판매자 주/지역 스냅샷' AFTER seller_city,
  ADD COLUMN seller_country VARCHAR(40) NULL COMMENT '판매자 국가 스냅샷' AFTER seller_admin_area;
