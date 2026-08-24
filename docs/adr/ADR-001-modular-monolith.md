# ADR-001: Start With a Modular Monolith

## Status
Accepted

## Date
2026-08-24

## Context
- FlagGrid는 다중 대회, 제출 트랜잭션, 점수 원장, 실시간 반영을 동시에 다뤄야 합니다.
- 현재 저장소는 신규 구현 상태이며 운영 데이터와 조직 경계가 아직 형성되지 않았습니다.
- 가장 큰 기술 리스크는 서비스 분해보다 도메인 경계, 데이터 정합성, 동시성 제어입니다.

## Decision
- 백엔드는 하나의 Spring Boot 애플리케이션으로 시작합니다.
- 내부는 `competition`, `identity`, `team`, `challenge`, `submission`, `scoring`, `leaderboard`, `announcement`, `integration`, `audit`, `shared` 모듈 경계로 나눕니다.
- 모듈 간 통신은 공개 application facade 또는 도메인 이벤트로 제한합니다.
- 다른 모듈의 infrastructure 구현체를 직접 참조하지 않습니다.

## Consequences
### Positive
- 제출과 점수 지급을 단일 데이터베이스 트랜잭션으로 구현할 수 있습니다.
- 분산 트랜잭션, 서비스 디스커버리, 원격 호출 복잡도를 초기 단계에서 피할 수 있습니다.
- 실제 부하와 병목을 관찰한 뒤 필요한 경계만 분리할 수 있습니다.

### Negative
- 코드베이스가 커질수록 모듈 경계가 느슨해질 위험이 있습니다.
- 배포 단위가 하나라서 무관한 기능 변경도 함께 배포됩니다.

## Follow-up
- 아키텍처 테스트로 모듈 경계 위반을 탐지합니다.
- Outbox 이벤트를 서비스 분리의 잠재 경계로 유지합니다.
