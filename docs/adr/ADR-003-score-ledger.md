# ADR-003: Keep an Append-Only Score Ledger

## Status
Accepted

## Date
2026-08-24

## Context
- CTF 운영에서는 점수 조정, 힌트 감점, 최초 풀이, 동점 규칙 검증이 모두 사후 감사 가능해야 합니다.
- 현재 점수만 저장하면 운영자 조정 이력과 원인 복원이 어렵습니다.

## Decision
- `score_events`를 점수의 사실 원장으로 유지합니다.
- `team_scores`는 조회 최적화용 집계 모델로 취급합니다.
- 모든 점수 변화는 `type`, `points`, `reference_type`, `reference_id`, `actor`, `occurred_at`을 가져야 합니다.
- 점수 조정은 원장에 새 이벤트를 추가하는 방식으로만 처리합니다.

## Consequences
### Positive
- 점수 변동의 원인과 순서를 언제든 재구성할 수 있습니다.
- 리더보드 재계산, 감사, 장애 복구에 유리합니다.

### Negative
- 집계 테이블 동기화 실패 가능성을 고려해야 합니다.
- 단순 합산 이상의 보정이 늘어나면 재처리 도구가 필요합니다.

## Follow-up
- 제출 트랜잭션에서 원장과 집계를 함께 갱신합니다.
- 원장 재생 기반 검증 또는 복구 스크립트를 후속 작업으로 준비합니다.
