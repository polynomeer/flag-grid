# ADR Index

## 원칙
- 아키텍처, 인증, 저장소, 실시간, 운영 정책처럼 구현 경계에 영향을 주는 결정은 ADR로 기록합니다.
- 앞으로도 이런 결정이 생기면 같은 작업 단위 안에서 ADR을 새로 추가하거나 기존 ADR을 갱신합니다.

## 목록
- `ADR-001`: 모듈러 모놀리스로 시작
- `ADR-002`: PostgreSQL을 주 저장소로 사용
- `ADR-003`: Append-only 점수 원장 유지
- `ADR-004`: Transactional Outbox + SSE 사용
- `ADR-005`: 웹앱 기본 인증으로 서버 세션 채택
- `ADR-006`: 대회/문제 생명주기 상태 정책 강제
- `ADR-007`: 점수 동결 시 참가자/관리자 리더보드 분리
- `ADR-008`: 관리자 쓰기 작업 전수 감사
- `ADR-009`: Import는 staged import job으로 적용
- `ADR-010`: 첨부 저장소를 provider 포트 뒤로 분리
- `ADR-011`: 운영 첨부 전송은 S3 presigned URL 사용
- `ADR-012`: 운영 권한을 AUTHOR, OPERATOR, ADMIN으로 분리
- `ADR-013`: 프런트엔드는 FBCTF 포팅 방향을 1차 레퍼런스로 사용
- `ADR-014`: MVP 릴리스 전 검증 게이트를 계층형으로 유지
- `ADR-015`: 전장 피드는 문제 선택으로 바로 이어져야 함
- `ADR-016`: FBCTF 자산 포팅은 비상업 참조 범위로 제한
- `ADR-017`: FBCTF 공개 페이지 집합은 SPA 내부에서 원본 페이지 상태로 분리
