const workstreams = [
  {
    title: "Competition Lifecycle",
    body: "대회 생성, 상태 전이, 공개 일정, 동결, 종료를 관리합니다.",
  },
  {
    title: "Challenge Operations",
    body: "문제, Flag 정책, 힌트, 첨부파일 메타데이터를 운영합니다.",
  },
  {
    title: "Submission Ledger",
    body: "제출, 최초 풀이, 점수 원장, 리더보드 반영을 추적합니다.",
  },
];

export function App() {
  return (
    <main className="shell">
      <section className="hero">
        <p className="eyebrow">FLAGGRID CONTROL SURFACE</p>
        <h1>CTF 운영을 위한 현대적 게임 플랫폼 스캐폴드</h1>
        <p className="lede">
          문서 중심 상태에서 바로 구현으로 넘어갈 수 있도록 아키텍처, API 초안, 백엔드
          수직 슬라이스, 프런트엔드 작업면을 함께 준비한 초기 작업공간입니다.
        </p>
      </section>

      <section className="panel">
        <div className="panelHeader">
          <h2>Active Workstreams</h2>
          <span>Phase 2 Bootstrap</span>
        </div>
        <div className="grid">
          {workstreams.map((item) => (
            <article className="card" key={item.title}>
              <h3>{item.title}</h3>
              <p>{item.body}</p>
            </article>
          ))}
        </div>
      </section>

      <section className="panel muted">
        <div className="panelHeader">
          <h2>Immediate Next Steps</h2>
        </div>
        <ol className="steps">
          <li>실제 영속 계층과 Flyway 마이그레이션 연결</li>
          <li>세션 인증과 권한 모델 추가</li>
          <li>리더보드, 힌트, 감사 로그, Outbox 구현 확장</li>
        </ol>
      </section>
    </main>
  );
}
