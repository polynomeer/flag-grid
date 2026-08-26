# ADR-019: 게임 화면의 제어 요소는 원본 FBCTF 모듈 계층을 우선 이식한다

## 상태
- 승인됨
- 결정일: 2026-08-26

## 맥락
- FBCTF `game` 화면은 `Game Clock`, `Filter`, `Leaderboard View Mode`, `Activity View Mode`처럼 문제 탐색과 정보 전환을 담당하는 제어 모듈이 핵심 체감 요소다.
- 기존 FlagGrid 전장 화면은 정보량은 충분했지만, 필터와 시계가 카드/셀렉트 중심으로 남아 있어 원본 FBCTF 흐름과 다르게 읽혔다.
- 사용자는 디자인 유사성이 아니라 원본 코드 기반의 동일한 이식을 요구하고 있으므로, 제어 요소도 원본 위젯 단위로 재편해야 한다.

## 결정
- 전장 좌측에는 `Game Clock`과 `Filter` 모듈을 원본 FBCTF의 `module-header`, `module-content`, `fb-progress-bar`, `radio-tabs`, `radio-list` 구조를 기준으로 배치한다.
- 우측 `Leaderboard`와 `Activity` 영역에는 `View Mode` 토글을 별도 제어 요소로 추가해 원본의 확장 보기 감각을 복원한다.
- 기존 FlagGrid 데이터 모델은 유지하되, 화면 제어는 원본 모듈 계층에 맞게 재조합한다.

## 결과
- 전장 좌우 레일의 조작 방식이 원본 FBCTF에 더 가깝게 읽힌다.
- 이후 `view`, `admin`, modal 이식에서도 “기능을 유지한 채 제어 계층을 원본 구조에 맞춘다”는 일관된 기준을 사용할 수 있다.
- 일부 라벨은 현재 도메인 상태에 맞춰 치환되어 있어, 후속 이식에서 더 세밀한 텍스트 정합화가 필요하다.

## 후속
- 원본 `view` 페이지와 `admin` 페이지의 상단 제어 바와 탭 구조도 같은 원칙으로 분리 이식한다.
- 필요 시 현재 `hero` 영역의 잔여 FlagGrid 카드도 더 줄이고, 원본 FBCTF 보드 계층에 맞는 구성으로 재정렬한다.
