# ADR-008: Audit Every Administrative Write Operation

## Status
Accepted

## Date
2026-08-25

## Context
- 대회 상태 변경, 문제 수정, 점수 조정, 공지 작성, 가져오기 적용 같은 관리자 작업은 사후 추적이 가능해야 합니다.
- 운영 사고나 분쟁 상황에서 "누가 무엇을 언제 바꿨는가"를 복원하지 못하면 플랫폼 신뢰성이 크게 떨어집니다.

## Decision
- 관리자 쓰기 API는 기본적으로 감사 로그를 남깁니다.
- 감사 로그는 `actorUsername`, `action`, `targetType`, `targetId`, `detail`, `occurredAt`을 최소 필드로 가집니다.
- 감사 조회는 관리자 전용 읽기 API로만 노출합니다.
- 새 관리자 쓰기 기능을 추가할 때는 같은 작업 단위 안에서 감사 여부를 함께 검토합니다.

## Consequences
### Positive
- 운영자 행위를 재현하고 설명할 수 있습니다.
- 점수 조정과 상태 전이 같은 민감 작업의 책임 경계를 명확히 할 수 있습니다.

### Negative
- 서비스 코드에 감사 기록 호출이 반복적으로 들어갑니다.
- `detail` 필드 설계가 느슨하면 장기적으로 검색성과 일관성이 떨어질 수 있습니다.

## Follow-up
- 주요 관리자 액션에 대해 구조화된 `detail` 포맷을 점진적으로 정리합니다.
- 장기적으로 감사 로그 필터링과 검색 UI를 강화합니다.
