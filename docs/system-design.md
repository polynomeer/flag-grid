# FlagGrid System Design

## 아키텍처 요약
- 백엔드는 Kotlin + Spring Boot 기반 모듈러 모놀리스입니다.
- 프런트엔드는 React + TypeScript + Vite 기반 SPA입니다.
- 주요 저장소는 PostgreSQL이며 Redis는 세션, 캐시, 이벤트 전파 보조 용도입니다.
- 첨부파일은 S3 호환 Object Storage에 격리 저장합니다.

## 권장 기술 스택
- Web: React, TypeScript, React Router
- Server state: TanStack Query
- UI state: Zustand
- Form: React Hook Form, Zod
- API: Kotlin, Spring Boot, Spring MVC
- Security: Spring Security, Spring Session, Redis
- Persistence: PostgreSQL, JPA + QueryDSL 또는 jOOQ, Flyway
- Realtime/Cache: Redis, SSE
- Test: JUnit 또는 Kotest, Testcontainers, Playwright

## 백엔드 모듈 경계
- `competition`: 대회 생명주기와 설정
- `identity`: 사용자, 인증, 권한
- `team`: 팀, 구성원, 초대
- `challenge`: 문제, Flag, 힌트, 첨부
- `submission`: 제출과 검증 결과
- `scoring`: 점수 정책, 원장, 집계
- `leaderboard`: 순위 조회 모델
- `gameboard`: 게임판, KOTH 확장
- `announcement`: 공지와 활동 피드
- `integration`: Import/Export, LiveSync
- `audit`: 관리자 감사 로그
- `shared`: 공통 오류, 시간, 이벤트, 보안

## 계층 규칙
- `api`는 `application`만 호출합니다.
- `application`은 유스케이스와 트랜잭션 경계를 담당합니다.
- `domain`은 프레임워크에 의존하지 않습니다.
- `infrastructure`는 포트 구현과 외부 시스템 연동만 담당합니다.
- 다른 모듈의 `infrastructure`를 직접 참조하지 않습니다.

## 핵심 도메인 불변조건
- Competition: 허용된 상태 전이만 수행하고 시간 구간 역전을 금지합니다.
- Team: 대회당 사용자 하나의 활성 팀만 허용합니다.
- Challenge: 공개 문제는 유효한 Flag 정책과 점수 정책을 가져야 합니다.
- Submission: 제출 결과는 생성 이후 변경하지 않습니다.
- ScoreLedger: 모든 점수 변화는 원인, 대상, 발생자를 가집니다.
- BaseOwnership: 한 거점은 한 시점에 최대 한 팀만 소유합니다.

## 데이터 설계 핵심
### 주요 테이블
- `competitions`, `competition_settings`
- `users`, `user_identities`, `user_sessions`
- `teams`, `team_members`, `team_invitations`
- `categories`, `challenges`, `challenge_flags`
- `attachments`, `challenge_links`, `hints`
- `submissions`, `challenge_solves`
- `score_events`, `team_scores`
- `bases`, `base_ownerships`, `base_events`
- `announcements`, `audit_logs`, `outbox_events`

### 중요한 제약
- `challenge_solves`: `(competition_id, team_id, challenge_id)` 유니크
- `submissions`: `(competition_id, request_id)` 유니크
- `teams`: `(competition_id, name)` 유니크
- `team_members`: 대회당 활성 사용자 유니크
- `team_scores`: `(competition_id, team_id)` 유니크
- `outbox_events.event_id` 유니크

## API 원칙
- Base path는 `/api/v1`
- 쓰기 요청은 인증 주체, 대회, 권한, 상태를 서버에서 재검증
- 오류는 RFC 9457 Problem Details 사용
- Flag 제출과 점수 조정은 `Idempotency-Key` 필수
- 목록 API는 cursor 기반 페이지네이션 우선
- OpenAPI에서 TypeScript 클라이언트를 생성

## 핵심 참가자 API
- `POST /auth/login`
- `GET /auth/me`
- `GET /competitions/{id}`
- `POST /competitions/{id}/teams`
- `GET /competitions/{id}/challenges`
- `GET /competitions/{id}/challenges/{challengeId}`
- `POST /competitions/{id}/challenges/{challengeId}/submissions`
- `POST /competitions/{id}/challenges/{challengeId}/hints/{hintId}/unlock`
- `GET /competitions/{id}/leaderboard`
- `GET /competitions/{id}/events`

## 핵심 관리자 API
- `POST /competitions`
- `POST /competitions/{id}/transitions`
- `POST /competitions/{id}/challenges`
- `PATCH /competitions/{id}/challenges/{challengeId}`
- `POST /competitions/{id}/challenges/{challengeId}/transitions`
- `POST /competitions/{id}/announcements`
- `POST /admin/score-adjustments`
- `GET /admin/competitions/{id}/overview`
- `GET /admin/competitions/{id}/export`
- `POST /admin/import-jobs`
- `GET /admin/import-jobs/{id}`
- `POST /admin/import-jobs/{id}/apply`
- `GET /admin/audit-logs`

## 운영 역할 모델
- `USER`: 참가 흐름만 수행합니다.
- `AUTHOR`: 문제 생성, 수정, 상태 전이, 첨부 등록과 업로드 세션 발급, 초안 문제 조회를 수행합니다.
- `OPERATOR`: 대회 상태 전이, 공지 작성, 점수 조정, 운영 개요와 감사 로그 조회를 수행합니다.
- `ADMIN`: `OPERATOR` 권한에 더해 대회 생성, Import/Export, 전역 인증 및 설정 정책을 수행합니다.
- 읽기 전용 공개 API는 기본적으로 익명 접근을 허용하되, 초안 문제나 운영 데이터는 역할 검사를 적용합니다.

## 제출 및 점수 트랜잭션
1. 사용자, 팀, 대회 소속과 권한을 검증합니다.
2. 대회가 `RUNNING`, 문제가 `OPEN`인지 확인합니다.
3. 팀과 문제 단위 Rate Limit을 적용합니다.
4. `Idempotency-Key`의 기존 결과가 있으면 같은 응답을 반환합니다.
5. Flag를 검증하고 `submissions`를 기록합니다.
6. 정답이면 `challenge_solves`를 삽입합니다.
7. 점수 정책을 계산해 `score_events`에 기록합니다.
8. `team_scores`를 원자적으로 갱신합니다.
9. 같은 트랜잭션에서 `outbox_events`를 기록합니다.
10. 커밋 후 리더보드 캐시와 SSE 구독자에게 전파합니다.

## 동시성 방어선
- 동일 문제 중복 득점: `challenge_solves` 유니크 제약
- `team_scores` 경합: 원자적 UPDATE 또는 row lock
- 힌트 중복 열람: 유니크 제약 + 멱등 응답
- Outbox 중복 발행: 소비자 `event_id` 멱등 처리

## 점수 및 리더보드 정책
- 기본 정책은 `STATIC`, `LINEAR_DECAY`, `DYNAMIC`, `FIRST_BLOOD`, `MANUAL`
- 동점 시 총점, 마지막 정답 시각, 대회 등록 시각 순으로 비교
- `freeze_at` 이후 제출은 저장하되 참가자 리더보드는 동결 상태를 유지
- 운영자 리더보드는 실제 점수를 계속 표시

## 실시간 처리
- 이벤트 전파는 Transactional Outbox + SSE 기준
- Worker는 `SKIP LOCKED`와 지수 백오프를 사용
- `/competitions/{id}/events`는 snapshot SSE, `/competitions/{id}/events/live`는 장기 연결 SSE를 담당합니다.
- 클라이언트는 `Last-Event-ID`를 사용해 재연결
- 이벤트 공백 복구 실패 시 `resync-required`를 전송
- `resync-required` 수신 클라이언트는 전체 작업공간 재조회로 상태를 복구합니다.
- 단일 인스턴스 live SSE는 항상 in-memory broker로 먼저 전달하고, Redis fan-out 실패는 경고 로그로만 남기며 로컬 구독 전달은 유지합니다.
- Redis fan-out 입력이 깨졌을 때는 해당 메시지만 버리고 이후 이벤트 처리는 계속합니다.

## 프런트엔드 규칙
- Flag 입력값은 제출 후 즉시 비웁니다.
- 제출 버튼 비활성화는 UX용이며 서버 멱등성을 대체하지 않습니다.
- 정답/오답 피드백은 색상 외에 텍스트와 아이콘도 함께 제공합니다.
- Markdown 렌더링은 서버와 클라이언트 모두에서 허용 태그를 제한합니다.
- 모바일은 List View 기본, 지도와 그리드는 선택 모드로 둡니다.

## 인증과 보안
- 기본 인증은 Spring Session + Redis 기반 서버 세션
- 세션 쿠키는 `HttpOnly`, `Secure`, `SameSite=Lax|Strict`
- 상태 변경 요청은 CSRF 토큰 요구
- 관리자 오남용 방지를 위해 MFA, 세분 권한, 감사 로그 적용
- 문제 네트워크와 플랫폼 네트워크를 분리하고 플랫폼 egress를 제한

## 파일 처리
- 업로드는 Presigned URL 또는 업로드 세션 기반
- 파일은 격리 버킷에 저장
- `flaggrid.attachments.provider=local`은 `flaggrid.attachments.local-root` 아래 로컬 스토리지를 사용하며 애플리케이션 경유 업로드/다운로드를 처리합니다.
- `flaggrid.attachments.provider=s3`는 AWS SDK v2 기반 Presigned URL 업로드/다운로드를 사용합니다.
- S3 구성은 `bucket`, `region`, `endpoint`, `accessKey`, `secretKey`, `pathStyleAccess`, `keyPrefix`를 지원합니다.
- 서버는 크기, MIME, 해시, 업로드 주체를 검증
- 필요 시 악성코드 검사를 비동기로 수행
- 다운로드는 짧은 만료의 서명 URL 사용
- 기본 만료 시간은 업로드 세션 900초, 다운로드 티켓 600초이며 설정으로 조정합니다.

## 운영과 관측성
### 핵심 메트릭
- `submission_total`, `submission_correct_total`, `submission_duration_seconds`
- `leaderboard_query_duration_seconds`, `leaderboard_cache_hit_ratio`
- `sse_connection_count`, `sse_publish_failure_total`, `sse_reconnect_total`
- `outbox_pending_count`, `outbox_oldest_age_seconds`, `outbox_dead_total`
- `rate_limit_rejection_total`, `authentication_failure_total`
- `db_pool_active`, `db_pool_pending`, `redis_command_duration_seconds`

### 장애 대응 원칙
- Redis 장애 시 제출은 DB에 지속하고 조회/실시간 일부만 저하
- Outbox 적체 시 제출은 유지하고 실시간 반영만 지연
- Object Storage 장애 시 첨부만 제한하고 핵심 게임 기능은 유지
- SSE 대량 끊김 시 polling fallback 준비
- Redis pub/sub 장애 시 현재 인스턴스 live SSE와 snapshot SSE 재조회 경로는 유지하고, 다중 인스턴스 간 fan-out만 저하됩니다.

## 테스트 전략
- 단위: 상태 전이, 점수 정책, Flag 정책
- 통합: DB, Redis, S3 어댑터, UNIQUE, lock, rollback
- 계약: OpenAPI와 생성 클라이언트 호환성
- E2E: 대회 생성부터 제출, 동결, 종료까지
- 부하: 동시 제출, 다수 SSE 연결, hot challenge
- 보안: 인증, 입력, 파일, 네트워크, 권한 상승
