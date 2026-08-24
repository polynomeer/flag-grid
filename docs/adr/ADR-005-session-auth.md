# ADR-005: Prefer Server Session Authentication for the Web App

## Status
Accepted

## Date
2026-08-24

## Context
- 초기 제품은 브라우저 중심 SPA이며 참가자와 운영자 모두 웹 UI가 핵심 진입점입니다.
- 세션 기반 인증은 CSRF와 쿠키 보안 설정을 명확히 가져갈 수 있고, 토큰 수명 관리 복잡도를 줄입니다.

## Decision
- 기본 웹 인증은 Spring Security + Spring Session + Redis 기반 서버 세션으로 구현합니다.
- 세션 쿠키는 `HttpOnly`, `Secure`, `SameSite=Lax`를 기본값으로 합니다.
- 상태 변경 요청은 CSRF 토큰 검증을 요구합니다.
- 외부 API 노출이 필요한 시점에만 별도 OAuth 2.1 토큰 계층을 도입합니다.

## Consequences
### Positive
- 웹 중심 제품에서 구현과 운영이 단순합니다.
- 세션 무효화, 관리자 재인증, 역할 변경 반영이 비교적 쉽습니다.

### Negative
- 순수 외부 API 소비자에게는 적합하지 않습니다.
- Redis 세션 저장소 가용성 관리가 필요합니다.

## Follow-up
- 관리자 API는 재인증 또는 더 강한 세션 보호를 후속 고려합니다.
- API 전용 통합이 필요해지면 별도 토큰 ADR을 추가합니다.
