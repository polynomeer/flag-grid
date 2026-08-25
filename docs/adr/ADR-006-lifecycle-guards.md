# ADR-006: Guard Competition and Challenge Lifecycles With Explicit State Policies

## Status
Accepted

## Date
2026-08-25

## Context
- 대회와 문제는 운영 시점마다 허용되는 쓰기 범위가 다릅니다.
- 상태 전이 규칙이 느슨하면 공개 전 초안 노출, 공개 후 불변 필드 변경, 잘못된 운영 전이 같은 문제가 생깁니다.
- 실제 구현에서 대회 `DRAFT -> READY -> RUNNING -> FROZEN -> FINISHED`와 문제 `DRAFT -> OPEN -> CLOSED` 흐름이 핵심 제어축이 되었습니다.

## Decision
- 대회와 문제 상태 전이는 서버가 명시적으로 검증합니다.
- 허용되지 않은 상태 전이는 `409 Conflict`로 거부합니다.
- 문제는 `DRAFT`에서만 `slug`, `score`, `flag`, `hints`, `attachments`를 변경할 수 있습니다.
- 공개된 문제는 `title`, `category`, `bodyMarkdown`만 수정할 수 있습니다.
- 문제 `DRAFT -> OPEN` 전이 시 서버는 공개 준비 상태를 검증하고, 업로드되지 않은 첨부 메타데이터가 남아 있으면 공개를 막습니다.

## Consequences
### Positive
- 운영자 실수로 인한 공개 전 데이터 노출과 공개 후 규칙 변경을 줄일 수 있습니다.
- 프런트엔드와 API 계약이 같은 상태 정책을 공유할 수 있습니다.
- 상태 기반 테스트로 회귀를 막기 쉽습니다.

### Negative
- 상태별 예외 규칙이 늘수록 서비스 로직이 복잡해집니다.
- 긴급 운영 상황에서 일부 필드 수정을 위해 별도 관리 절차가 필요할 수 있습니다.

## Follow-up
- 세분 권한 모델 도입 시 상태 정책과 역할 정책의 결합 방식을 추가로 정리합니다.
- 관리자 UI는 상태별 편집 가능 범위를 계속 명시적으로 드러냅니다.
