# ADR-004: Use Server-Sent Events With a Transactional Outbox

## Status
Accepted

## Date
2026-08-24

## Context
- 제출 결과와 공지, 대회 상태 변경은 빠르게 반영되어야 하지만 핵심 데이터 저장보다 우선될 수는 없습니다.
- 트랜잭션 안에서 직접 외부 전송을 수행하면 실패 처리와 재시도가 복잡해집니다.

## Decision
- 실시간 전달은 SSE를 기본으로 사용합니다.
- 이벤트 발행은 Transactional Outbox 패턴으로 구현합니다.
- 커밋 시 `outbox_events`에 기록하고, 별도 worker가 `PENDING -> PROCESSING -> PUBLISHED`를 처리합니다.
- 소비자는 `event_id` 기준 멱등 소비를 전제로 합니다.
- 서버가 `Last-Event-ID` 이후 이력을 복구할 수 없으면 `resync-required` SSE 이벤트를 보내고 클라이언트가 전체 재동기화를 수행합니다.
- 애플리케이션 내부에서는 대회별 in-memory broker를 두고, 커밋 완료 후 발행된 이벤트만 브로드캐스트합니다.
- 다중 인스턴스 배포에서는 같은 broker 인터페이스 뒤에 선택형 Redis pub/sub fan-out 구현을 추가합니다.

## Consequences
### Positive
- 핵심 트랜잭션과 실시간 전파를 느슨하게 결합할 수 있습니다.
- 실패 재시도와 운영자 재처리 경로를 명확히 둘 수 있습니다.

### Negative
- 시스템 복잡도가 상승하고 worker 운영이 필요합니다.
- 실시간 반영은 eventually consistent가 됩니다.

## Follow-up
- Redis 장애 시 DB 중심 fallback 동작을 정의합니다.
- Redis fan-out 경로를 추가해 다중 인스턴스 전파 비용을 낮춥니다.
- 단일 인스턴스 live SSE는 in-memory broker를 사용하고, 다중 인스턴스 확장 시 같은 broker 인터페이스 뒤에 Redis 구현을 추가합니다.
