# ADR-018: 게임보드 이식은 모듈별 DOM 구조부터 원본에 맞춘다

## 상태
- 승인됨
- 결정일: 2026-08-26

## 맥락
- FBCTF `game` 화면은 단순한 시각 테마보다 `leaderboard`, `teams`, `announcements`, `activity` 모듈의 DOM 구조와 위젯 패턴이 체감에 더 큰 영향을 준다.
- 현재 FlagGrid 게임보드는 기능적으로는 풍부했지만, 모듈 내부 구조가 원본과 달라 “같은 화면”으로 느껴지지 않는 지점이 남아 있었다.
- 사용자 요청은 원본 코드 기준 이식이므로, 게임보드도 색상 조정보다 모듈 구조를 우선 맞춰야 한다.

## 결정
- 게임보드 이식은 `leaderboard`, `teams`, `announcements`, `activity` 같은 핵심 모듈부터 원본 FBCTF DOM 구조와 클래스 패턴을 우선 반영한다.
- 각 모듈은 `module-header`, `module-content`, `fb-section-border`, `module-top`, `module-scrollable` 계층을 기준으로 정렬한다.
- 기능 차이로 인해 완전 동일한 데이터가 없는 경우에는 FlagGrid 상태를 원본 패턴에 맞는 프레젠테이션으로 먼저 재배열한다.

## 결과
- 화면이 단순히 “FBCTF 스타일”이 아니라 원본 위젯 구조에 더 가깝게 읽히기 시작한다.
- 이후 `view`, `admin`, modal 이식도 같은 방식으로 단계화할 수 있다.
- 일부 세부 상호작용은 후속 단계에서 더 맞춰야 하지만, 구조 기준은 명확해진다.

## 후속
- `game-clock`, `filter`, `viewmode` 전용 모듈도 같은 수준으로 원본 구조를 추가 이식한다.
- 원본 모달과 관리자 탭도 DOM 구조 우선 원칙으로 이어서 분리한다.
