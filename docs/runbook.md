# FlagGrid Operations Runbook

## 문서 목적
- 로컬 개발 스택과 단일 운영 인스턴스 기준의 기본 점검, 기동, 장애 대응 절차를 정리합니다.
- 기준일은 2026-08-25입니다.

## 대상 구성
- 프런트엔드: React + Vite 정적 번들
- 백엔드: Spring Boot API
- 데이터베이스: PostgreSQL 또는 개발용 H2
- 실시간 경로: SSE + Outbox + 선택형 Redis fan-out
- 첨부 저장소: local provider 또는 S3 provider

## 기본 진입점
- 전체 스택 기동: `./scripts/run_stack.sh up`
- 전체 스택 중지: `./scripts/run_stack.sh down`
- 전체 스택 로그: `./scripts/run_stack.sh logs`
- 프런트엔드 기본 포트: `5173`
- 백엔드 기본 포트: `8080`
- 포트 충돌 시 `run_stack.sh`가 다음 빈 포트로 자동 이동합니다.

## 사전 점검
1. Docker Desktop 또는 Docker daemon이 실행 중인지 확인합니다.
2. 프로젝트 루트에서 `git status --short`로 의도치 않은 로컬 변경이 없는지 확인합니다.
3. 포트 충돌 여부가 의심되면 `lsof -i :8080` 또는 `lsof -i :5173`로 확인합니다.
4. 백엔드 단독 검증이 필요하면 `mvn -pl backend -Dmaven.repo.local=/Users/hammac/Projects/flag-grid/.m2/repository test`를 사용합니다.
5. 프런트엔드 단독 검증이 필요하면 `cd frontend && npm run build`를 사용합니다.
6. API 핵심 시나리오 smoke 검증이 필요하면 `./scripts/smoke_run.sh`를 사용합니다.
7. 릴리스 게이트를 한 번에 확인하려면 `./scripts/tools_health.sh`를 사용합니다.
8. 역할 경계와 입력 검증 보안 회귀가 필요하면 `./scripts/security_regression.sh`를 사용합니다.
9. 브라우저 참가 흐름 E2E 검증이 필요하면 `./scripts/play_e2e.sh`를 사용합니다.
10. 핫 문제 제출 부하 검증이 필요하면 `./scripts/load_submission_hot.sh`를 사용합니다.
11. 다중 인스턴스 Redis fan-out 검증이 필요하면 `./scripts/redis_live_smoke.sh`를 사용합니다.
12. `redis_live_smoke.sh`는 기본적으로 최신 backend 이미지를 다시 빌드하며, 재빌드 생략이 필요하면 `BUILD_BACKEND_IMAGE=false`를 사용합니다.

## 정상 기동 절차
1. `./scripts/run_stack.sh up`을 실행합니다.
2. 스크립트 출력에서 최종 프런트엔드/백엔드 포트를 확인합니다.
3. 브라우저에서 프런트엔드 URL을 열고 로그인 화면이 노출되는지 확인합니다.
4. 백엔드 헬스 확인이 필요하면 `/api/v1/health` 또는 현재 노출된 API 엔드포인트를 점검합니다.
5. 기동 직후 핵심 기능 점검은 `./scripts/smoke_run.sh`로 수행합니다.
6. 테스트, 빌드, Docker 기동, smoke, 보안 회귀를 한 번에 검증하려면 `./scripts/tools_health.sh`를 사용합니다.
7. 역할 경계와 `Idempotency-Key` 입력 검증을 빠르게 확인하려면 `./scripts/security_regression.sh`를 사용합니다.
8. 참가자 브라우저 경로까지 확인하려면 `./scripts/play_e2e.sh`를 사용합니다.
9. 제출 경쟁 상태와 핫 문제 응답 시간을 보려면 `./scripts/load_submission_hot.sh`를 사용합니다.
10. 두 백엔드 인스턴스 간 live SSE 전달을 확인하려면 `./scripts/redis_live_smoke.sh`를 사용합니다.

## 권장 검증 계정
- 참가자: `player / player123!`
- 출제자: `author / author123!`
- 운영자: `operator / operator123!`
- 관리자: `admin / admin123!`

## 기본 운영 시나리오
### 대회 준비
1. `admin`으로 로그인합니다.
2. 대회를 생성하고 `READY`까지 전이합니다.
3. `author`로 문제와 힌트, 첨부를 등록합니다.
4. 공개할 문제를 `OPEN`으로 전이합니다.

### 경기 진행
1. `operator` 또는 `admin`으로 로그인합니다.
2. 대회를 `RUNNING`으로 전이합니다.
3. 전장 피드와 리더보드가 갱신되는지 확인합니다.
4. 필요 시 공지 작성과 점수 조정을 수행합니다.

### 경기 종료
1. 필요 시 `FROZEN` 상태로 전이해 참가자 리더보드를 동결합니다.
2. 종료 시 `FINISHED`로 전이합니다.
3. Import/Export가 필요한 경우 `admin` 권한으로 번들을 저장합니다.

## 장애 대응
### Docker daemon 미기동
- 증상:
  - `Cannot connect to the Docker daemon`
  - `ECONNREFUSED backend.sock`
- 대응:
  1. Docker Desktop을 다시 실행합니다.
  2. 완전히 올라온 뒤 `docker ps`가 동작하는지 확인합니다.
  3. macOS에서는 `unix:///Users/.../.docker/run/docker.sock` 또는 `backend.sock` 오류가 남아 있어도 Docker Desktop이 아직 초기화 중일 수 있으니 10~20초 후 다시 확인합니다.
  4. 다시 `./scripts/run_stack.sh up`을 실행합니다.

### 포트 충돌
- 증상:
  - `8080`, `5173` 또는 다른 기본 포트가 이미 사용 중입니다.
- 대응:
  1. 기본적으로 `run_stack.sh`가 다음 빈 포트로 자동 이동하므로 우선 스크립트 결과를 확인합니다.
  2. 고정 포트가 필요하면 `BACKEND_PORT=18080 FRONTEND_PORT=15173 ./scripts/run_stack.sh up` 형식으로 실행합니다.
  3. `lsof -i :8080` 결과가 `com.docker`라면 Docker Desktop 자체일 수 있으므로 바로 종료하지 말고 스크립트가 출력한 대체 포트를 사용합니다.
  4. Docker 내부 프로세스를 수동 종료하기 전에는 해당 PID가 Docker Desktop 자체인지 확인합니다.

### 실시간 반영 지연
- 증상:
  - 제출은 성공하지만 live SSE 반영이 늦습니다.
- 점검:
  1. 백엔드 로그에서 outbox 관련 에러가 있는지 확인합니다.
  2. `FlagGridApplicationTests` 기준 기능 회귀가 의심되면 백엔드 테스트를 다시 실행합니다.
  3. snapshot SSE `/events` 경로가 응답하는지 확인합니다.
- 판단:
  - snapshot 조회가 정상이고 live SSE만 늦으면 실시간 계층 저하로 분류합니다.
  - 제출 저장과 점수 집계가 정상이라면 경기 진행은 유지할 수 있습니다.

### 핫 문제 제출 부하 점검
- 목적:
  - 잘못된 대량 제출이 200으로 처리되는지
  - 같은 팀의 동시 정답 경쟁이 200 1건과 409 나머지로 수렴하는지
- 실행:
  1. `./scripts/load_submission_hot.sh`
  2. 필요 시 `INCORRECT_REQUESTS=100 INCORRECT_CONCURRENCY=20 DUPLICATE_CORRECT_REQUESTS=12 ./scripts/load_submission_hot.sh`
- 기대 결과:
  - `incorrect burst`는 모두 HTTP 200
  - `duplicate correct burst`는 정확히 1건만 HTTP 200
  - 나머지 동일 팀 정답 제출은 HTTP 409
  - 리더보드에서 정답 팀 점수는 1회만 반영
- 주의:
  - 기본 계정이 `player`, `player2` 두 개뿐이라 다팀 초대형 부하 대신 제출 경로 경쟁과 핫 문제 반복 제출을 우선 측정합니다.

### Redis fan-out 장애
- 증상:
  - 다중 인스턴스 간 live 이벤트 전파가 누락됩니다.
  - 로그에 `Failed to publish competition event ... to Redis fan-out` 경고가 나타납니다.
- 기대 동작:
  - 현재 인스턴스의 로컬 live SSE 구독은 유지됩니다.
  - snapshot SSE 재조회와 DB 기반 상태는 유지됩니다.
  - 제출과 점수 집계는 계속 정상 처리됩니다.
- 대응:
  1. Redis 연결 상태와 네트워크를 점검합니다.
  2. 즉시 복구가 어려우면 단일 인스턴스 기준 운영을 유지합니다.
  3. 운영자에게 live 반영 지연 가능성을 공유하고 필요 시 수동 새로고침을 안내합니다.
- 검증:
  1. `./scripts/redis_live_smoke.sh`
  2. backend A에서 발생한 `submission.correct`가 backend B의 `/events/live`에 도달하는지 확인합니다.
  3. backend B의 snapshot leaderboard가 같은 점수를 반영하는지 확인합니다.

### 첨부 업로드 장애
- 증상:
  - 업로드 세션 발급 또는 다운로드 티켓 생성이 실패합니다.
- 대응:
  1. 현재 provider가 `local`인지 `s3`인지 설정을 확인합니다.
  2. `local`이면 `flaggrid.attachments.local-root` 경로 권한을 확인합니다.
  3. `s3`면 `bucket`, `region`, `endpoint`, 자격 증명과 CORS 정책을 확인합니다.
  4. 경기 진행 중이면 첨부 의존 문제를 임시로 `CLOSED` 처리하거나 공지로 우회 경로를 제공합니다.

## 로그에서 우선 볼 항목
- 백엔드:
  - 대회 상태 전이 실패
  - 점수 조정 실패
  - 첨부 업로드 세션 실패
  - `Failed to publish competition event`
  - `resync-required`
- 프런트엔드:
  - 빌드 실패
  - SSE 재연결 반복

## 최소 복구 기준
- 제출 API가 정상 응답합니다.
- 리더보드 snapshot 조회가 정상 응답합니다.
- 운영자가 대회 상태 전이와 공지를 계속 수행할 수 있습니다.

## 운영 리허설
- 운영 직전 점검 순서는 `docs/operations-rehearsal-checklist.md`를 기준으로 진행합니다.
- 최소 기준은 `tools_health.sh` 성공, 참가자 제출 흐름 성공, 운영자 제어 성공, 감사 로그 확인입니다.
