# FlagGrid Docs

이 디렉터리는 `FlagGrid_상세설계서.docx`를 구현용으로 재구성한 Codex 작업 문서 모음입니다.

## 문서 구성
- `project-brief.md`: 제품 목표, 범위, 사용자, MVP 기준
- `system-design.md`: 아키텍처, 도메인, 데이터, API, 보안, 운영 설계
- `codex-work-plan.md`: Codex 기준 구현 순서, 산출물, 완료 조건
- `runbook.md`: 로컬/운영 기준 기동, 점검, 장애 대응 절차
- `operations-rehearsal-checklist.md`: 운영 직전 리허설 절차와 합격 기준
- `security-checklist.md`: MVP 릴리스 전 보안 점검과 차단 기준
- `adr/`: 핵심 아키텍처 및 운영 결정 기록

## 원본 문서
- 원본 설계서는 워크스페이스 루트의 `FlagGrid_상세설계서.docx`입니다.
- 별도 보관본은 `docs/archive/FlagGrid_상세설계서.original.docx`에 저장했습니다.
- 보관용 DOCX와 분석 산출물은 Git 추적 대상에서 제외합니다.

## ADR 운영 규칙
- 구조, 인증, 저장소, 실시간, 운영 정책처럼 구현 경계에 영향을 주는 결정은 ADR로 남깁니다.
- 앞으로도 이런 결정이 생기면 같은 작업 단위 안에서 ADR을 새로 추가하거나 기존 ADR을 갱신합니다.

## 로컬 실행
- 전체 스택은 루트에서 `./scripts/run_stack.sh up`으로 실행합니다.
- 기본 포트는 프런트엔드 `5173`, 백엔드 `8080`이며 이미 점유 중이면 다음 빈 포트로 자동 변경됩니다.
- 중지는 `./scripts/run_stack.sh down`, 로그 확인은 `./scripts/run_stack.sh logs`를 사용합니다.
- 고정 포트를 강제하고 싶으면 `BACKEND_PORT=18080 FRONTEND_PORT=15173 ./scripts/run_stack.sh up`처럼 실행합니다.
- 백엔드 핵심 흐름 smoke 검증은 `./scripts/smoke_run.sh`로 수행합니다.
- 릴리스 게이트 일괄 검증은 `./scripts/tools_health.sh`로 수행합니다.
- 보안 회귀 검증은 `./scripts/security_regression.sh`로 수행합니다.
- 브라우저 E2E 검증은 `./scripts/play_e2e.sh`로 수행합니다.
- 동시 제출/핫 문제 부하 검증은 `./scripts/load_submission_hot.sh`로 수행합니다.
- 다중 인스턴스 Redis live fan-out 검증은 `./scripts/redis_live_smoke.sh`로 수행합니다.
- `redis_live_smoke.sh`는 기본적으로 최신 `flaggrid/backend:dev` 이미지를 재빌드하고, 생략이 필요하면 `BUILD_BACKEND_IMAGE=false`로 실행합니다.
