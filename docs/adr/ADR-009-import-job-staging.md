# ADR-009: Apply Competition Imports Through Staged Import Jobs

## Status
Accepted

## Date
2026-08-25

## Context
- 대회 가져오기는 문제, 힌트, 첨부, 공지처럼 여러 리소스를 동시에 생성합니다.
- 업로드 즉시 반영 방식은 검증 실패나 운영자 실수 시 롤백과 검토가 어렵습니다.
- 설계서도 파싱, 검증, 승인, 적용 단계를 분리하도록 요구합니다.

## Decision
- 가져오기는 즉시 반영하지 않고 `import job`을 먼저 생성합니다.
- `import job`은 번들 파싱 결과와 메타데이터를 스테이징한 뒤, 별도 apply 호출로 새 초안 대회에 반영합니다.
- 기본 내보내기/가져오기는 JSON 번들을 사용합니다.
- 가져오기 적용 대상은 새 `DRAFT` 대회로 제한합니다.

## Consequences
### Positive
- 가져오기 전 검토, 재시도, 실패 분리가 쉬워집니다.
- 운영자가 소스 번들과 적용 대상을 명확히 구분할 수 있습니다.

### Negative
- 단순 즉시 가져오기보다 API와 상태 관리가 복잡합니다.
- 대용량 번들에서는 스테이징 저장 전략을 추가로 고민해야 합니다.

## Follow-up
- 스키마 검증, 도메인 검증, diff 미리보기 단계를 강화합니다.
- 비밀값 포함 export/import 정책은 별도 보안 ADR로 분리할 수 있습니다.
