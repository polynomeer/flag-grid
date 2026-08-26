# ADR-024: `admin` 페이지는 FBCTF 원본의 2차 운영 탭 감각까지 부분 매핑한다

## 상태
- 승인됨
- 결정일: 2026-08-26

## 맥락
- FBCTF 원본 관리자 화면은 상단 1차 내비게이션 아래에 `Levels: Quiz`, `Levels: Flags`, `Levels: Categories`, `Teams`, `Utilities`처럼 더 잘게 이동하는 맥락이 있다.
- 현재 FlagGrid 포트는 관리자 상단 1차 축은 맞췄지만, 내부 분화는 아직 넓은 카드 묶음 단위에 머물러 있었다.
- 사용자는 전체 페이지를 FBCTF와 더 가깝게 이식하길 원하므로, 현재 기능 범위 안에서도 2차 섹션 감각을 살리는 편이 맞다.

## 결정
- `admin` 페이지에 2차 서브내비게이션을 추가해 `Levels: Quiz`, `Levels: Flags`, `Levels: Categories`, `Teams`, `Utilities`로 바로 이동할 수 있게 한다.
- 문제 생성 패널은 `Levels: Quiz`, 문제 편집/Flag 중심 패널은 `Levels: Flags`, 카테고리 접근은 `Levels: Categories`로 재해석한다.
- 현재 백엔드 기능 범위를 넘지 않는 선에서, 원본의 세부 탭 의미를 현재 운영 패널에 대응시킨다.

## 결과
- 관리자 페이지가 더 세밀한 FBCTF 탭 구조를 가진 화면처럼 읽히기 시작한다.
- 아직 원본의 `Sessions`, `Logos`, `Countries` 전용 화면처럼 완전히 분리된 세부 페이지는 아니지만, 운영 흐름은 더 유사해진다.

## 후속
- `Countries`, `Sessions`, `Logos`처럼 아직 직접 대응되지 않은 원본 admin 세부 페이지를 현재 기능 또는 후속 기능 계획과 연결한다.
- 필요 시 문제 운영 안의 첨부/힌트 액션도 별도 세부 탭처럼 더 분해한다.
