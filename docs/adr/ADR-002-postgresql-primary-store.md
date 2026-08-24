# ADR-002: Use PostgreSQL as the Primary System of Record

## Status
Accepted

## Date
2026-08-24

## Context
- 제출, 점수, 팀, 대회 상태 전이는 강한 정합성과 제약 조건이 필요합니다.
- Redis는 빠른 캐시와 이벤트 전파에는 적합하지만 진실원 역할에는 부적합합니다.
- 초기 MVP는 운영 단순성과 데이터 무결성이 최우선입니다.

## Decision
- PostgreSQL을 주요 OLTP 저장소이자 시스템의 진실원으로 사용합니다.
- Redis는 세션, 캐시, Rate Limit, SSE 보조 전달에만 사용합니다.
- 점수와 감사 관련 데이터는 append-only 또는 소프트 삭제 중심으로 운영합니다.
- 핵심 불변조건은 애플리케이션 체크뿐 아니라 데이터베이스 제약으로 강제합니다.

## Consequences
### Positive
- 유니크 제약, 트랜잭션, 잠금 전략으로 중복 득점과 경합을 방지할 수 있습니다.
- Testcontainers 기반 통합 테스트가 실제 운영 구조와 가까워집니다.

### Negative
- 읽기 부하가 커지면 리더보드와 활동 피드에 별도 조회 최적화가 필요합니다.
- 실시간 반영은 DB만으로 해결하지 않고 Redis나 비동기 전파 계층이 필요합니다.

## Follow-up
- Flyway 마이그레이션을 초기부터 표준으로 채택합니다.
- 리더보드 조회 모델은 별도 집계 테이블과 캐시를 병행합니다.
