# backend-purchase-delivery

ReSpark(글로벌 완구 중고거래 플랫폼)의 **구매/배송 서비스**입니다.

## 프로젝트 소개 및 목적

- 구매·판매 내역 조회/상세, 구매 확정, 거래 취소, 배송 조회를 제공한다.
- 다른 서비스와는 각 서비스가 제공하는 API로만 통신한다.

## 주요 기능

- 구매/판매 내역 조회 및 상세 (`paymentUuid` 포함)
- 결제 Kafka 이벤트 소비 (`PAYMENT_SUCCEEDED` → PAID, `PAYMENT_REFUNDED` → paymentStatus)
- 구매 확정
- 거래 취소 (결제 전 `paymentUuid`가 있으면 결제 Session expire)
- 배송 조회

## 기술 스택

| 영역 | 기술 |
| :--- | :--- |
| 언어 / 프레임워크 | Java 17, Spring Boot 4.0.10 |
| 빌드 | Gradle |
| 데이터베이스 | MySQL, Spring Data JPA |
| 메시징 | Kafka (`payment.events` 소비) |
| 보안 | Gateway JWT 검증 · 서비스는 비즈니스 권한 검증 |
| API 문서 | springdoc-openapi (Swagger UI) |
| 서비스 등록 | Eureka Client |
| 기타 | Lombok |
| CI/CD | GitHub Actions, Docker |

## 인증/인가 역할 분담

| 역할 | 담당 |
| :--- | :--- |
| 회원 인증 및 JWT 발급 | Member Service |
| JWT 검증 및 공통 접근 제어 | Gateway |
| 비즈니스 예외 처리와 세부 권한 검증 | 각 서비스 |

## 디렉터리 구조

```
backend-purchase-delivery
├── .github/workflows/
├── docs/
│   ├── project-overview.md
│   ├── feature-spec.md
│   ├── api-spec.md
│   └── schema.sql            # trade / shipment 등 구매·배송 DDL
└── src/main/java/com/spark/backend_purchase_delivery/
    └── BackendPurchaseDeliveryApplication.java
```

## 실행 방법

### 사전 준비

- JDK 17
- MySQL (로컬 `localhost:3306`, 데이터베이스 `trade`)
- `.env.example`을 참고해 프로젝트 루트에 `.env`를 둔다. 앱이 이 파일을 읽는다.

### 환경변수

| 변수 | 설명 |
| :--- | :--- |
| `DB_URL` | JDBC URL |
| `DB_USERNAME` | DB 사용자 |
| `DB_PASSWORD` | DB 비밀번호 |
| `EUREKA_CLIENT_SERVICEURL_DEFAULTZONE` | Eureka 주소. 없으면 `http://localhost:8761/eureka/` |
| `SERVER_PORT` | 서버 포트. 기본 `0`(동적 할당). 로컬에서 고정하려면 예: `8080` |
| `KAFKA_BOOTSTRAP_SERVERS` | Kafka Broker 주소. 없으면 기동 실패. Prod는 Secret `PROD_KAFKA_BOOTSTRAP_SERVERS`, Dev는 `DEV_KAFKA_BOOTSTRAP_SERVERS` |
| `PAYMENT_BASE_URL` | 결제 서비스 Base URL (Eureka 서비스명 또는 URL) |
| `PRODUCT_BASE_URL` | 상품 서비스 Base URL |
| `USER_BASE_URL` | 회원 서비스 Base URL |
| `CHAT_BASE_URL` | 채팅 서비스 Base URL |
| `SERVICE_API_TOKEN` | 서비스 간 호출용 토큰 (필요 시) |

## Kafka 이벤트 소비

| 항목 | 값 |
| :--- | :--- |
| Topic | `payment.events` |
| Consumer group | `backend-purchase-delivery` |
| Key | `tradeUuid` |
| 멱등 | `processed_event.event_id` |

- `PAYMENT_SUCCEEDED`: `AWAITING_PAYMENT` → `PAID`, `paymentUuid`·`paidAt` 저장. 금액 불일치·`CANCELED`면 반영하지 않음.
- `PAYMENT_REFUNDED`: `paymentStatus=REFUNDED`만 반영. phase는 유지.

### 실행

```bash
# Windows
gradlew.bat bootRun

# macOS / Linux
./gradlew bootRun
```

- 로컬 서버 포트: 기본 `0`(동적 할당). Eureka 없이 Swagger를 직접 볼 때는 기동 로그의 할당 포트를 확인하거나, `.env`에 `SERVER_PORT=8080`처럼 고정한다.
- Swagger UI: `http://localhost:{port}/swagger-ui/index.html`

## 협업 및 Git 브랜치 전략

- `main` / `develop` / `feature`
- 작업 브랜치: `feature/{이슈번호}-{작업내용}`
- 커밋: `타입: 요약`
