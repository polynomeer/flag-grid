import { FormEvent, useEffect, useState } from "react";

type AuthUser = {
  username: string;
  role: string;
};

type Problem = {
  title: string;
  status: number;
  detail: string;
  code: string;
};

type Competition = {
  id: number;
  slug: string;
  title: string;
  mode: string;
  status: string;
  startsAt: string | null;
  freezesAt: string | null;
  endsAt: string | null;
};

type Team = {
  id: number;
  competitionId: number;
  name: string;
  status: string;
  scoreVisibility: string;
  totalScore: number;
};

type Hint = {
  id: number;
  title: string;
  cost: number;
  unlocked: boolean;
  bodyMarkdown?: string | null;
};

type Attachment = {
  id: number;
  fileName: string;
  storageKey: string;
  contentType: string;
  sizeBytes: number;
  createdAt: string;
};

type Challenge = {
  id: number;
  competitionId: number;
  slug: string;
  title: string;
  category: string;
  bodyMarkdown: string;
  status: string;
  score: number;
  hints: Hint[];
  attachments: Attachment[];
};

type LeaderboardEntry = {
  rank: number;
  teamId: number;
  teamName: string;
  totalScore: number;
};

type SubmissionResult = {
  submissionId: number;
  result: string;
  awardedScore: number;
};

const teamStorageKey = (competitionId: number) => `flaggrid.team.${competitionId}`;

async function api<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(`/api/v1${path}`, {
    credentials: "include",
    headers: {
      "Content-Type": "application/json",
      ...(init?.headers ?? {}),
    },
    ...init,
  });

  if (!response.ok) {
    const problem = (await response.json().catch(() => null)) as Problem | null;
    throw new Error(problem?.detail ?? `${response.status} ${response.statusText}`);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  return response.json() as Promise<T>;
}

export function App() {
  const [user, setUser] = useState<AuthUser | null>(null);
  const [loginUsername, setLoginUsername] = useState("player");
  const [loginPassword, setLoginPassword] = useState("player123!");
  const [authError, setAuthError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  const [competitions, setCompetitions] = useState<Competition[]>([]);
  const [selectedCompetitionId, setSelectedCompetitionId] = useState<number | null>(null);
  const [selectedChallengeId, setSelectedChallengeId] = useState<number | null>(null);

  const [competition, setCompetition] = useState<Competition | null>(null);
  const [teams, setTeams] = useState<Team[]>([]);
  const [challenges, setChallenges] = useState<Challenge[]>([]);
  const [leaderboard, setLeaderboard] = useState<LeaderboardEntry[]>([]);

  const [teamName, setTeamName] = useState("");
  const [selectedTeamId, setSelectedTeamId] = useState<number | null>(null);

  const [flagInput, setFlagInput] = useState("");
  const [submissionState, setSubmissionState] = useState<string | null>(null);
  const [lastSubmission, setLastSubmission] = useState<SubmissionResult | null>(null);
  const [pageError, setPageError] = useState<string | null>(null);
  const [busyAction, setBusyAction] = useState<string | null>(null);

  const selectedChallenge =
    challenges.find((challenge) => challenge.id === selectedChallengeId) ?? challenges[0] ?? null;

  useEffect(() => {
    void bootstrap();
  }, []);

  useEffect(() => {
    if (selectedCompetitionId == null) {
      return;
    }
    const savedTeamId = window.localStorage.getItem(teamStorageKey(selectedCompetitionId));
    setSelectedTeamId(savedTeamId ? Number(savedTeamId) : null);
    void loadCompetitionWorkspace(selectedCompetitionId);
  }, [selectedCompetitionId]);

  useEffect(() => {
    if (selectedChallengeId != null) {
      return;
    }
    if (challenges.length > 0) {
      setSelectedChallengeId(challenges[0].id);
    }
  }, [challenges, selectedChallengeId]);

  useEffect(() => {
    if (selectedCompetitionId == null || selectedTeamId == null) {
      return;
    }
    window.localStorage.setItem(teamStorageKey(selectedCompetitionId), String(selectedTeamId));
  }, [selectedCompetitionId, selectedTeamId]);

  async function bootstrap() {
    setLoading(true);
    try {
      const currentUser = await api<AuthUser>("/auth/me");
      setUser(currentUser);
      await loadCompetitions();
    } catch {
      setUser(null);
      await loadCompetitions();
    } finally {
      setLoading(false);
    }
  }

  async function loadCompetitions() {
    try {
      const data = await api<{ items: Competition[] }>("/competitions");
      setCompetitions(data.items);
      setSelectedCompetitionId((current) => current ?? data.items[0]?.id ?? null);
    } catch (error) {
      setPageError(error instanceof Error ? error.message : "대회 목록을 불러오지 못했습니다.");
    }
  }

  async function loadCompetitionWorkspace(competitionId: number) {
    setPageError(null);
    try {
      const [competitionData, teamData, challengeData, leaderboardData] = await Promise.all([
        api<Competition>(`/competitions/${competitionId}`),
        api<{ items: Team[] }>(`/competitions/${competitionId}/teams`),
        api<{ items: Challenge[] }>(`/competitions/${competitionId}/challenges`),
        api<{ items: LeaderboardEntry[] }>(`/competitions/${competitionId}/leaderboard`),
      ]);
      setCompetition(competitionData);
      setTeams(teamData.items);
      setChallenges(challengeData.items);
      setLeaderboard(leaderboardData.items);
      setSelectedChallengeId((current) =>
        challengeData.items.some((challenge) => challenge.id === current) ? current : challengeData.items[0]?.id ?? null,
      );
    } catch (error) {
      setPageError(error instanceof Error ? error.message : "대회 작업공간을 불러오지 못했습니다.");
    }
  }

  async function refreshSelectedChallenge() {
    if (selectedCompetitionId == null || selectedChallengeId == null) {
      return;
    }
    const challenge = await api<Challenge>(`/competitions/${selectedCompetitionId}/challenges/${selectedChallengeId}`);
    setChallenges((current) => current.map((item) => (item.id === challenge.id ? challenge : item)));
  }

  async function refreshCompetitionData() {
    if (selectedCompetitionId == null) {
      return;
    }
    await loadCompetitionWorkspace(selectedCompetitionId);
  }

  async function handleLogin(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setAuthError(null);
    setBusyAction("login");
    try {
      const loggedIn = await api<AuthUser>("/auth/login", {
        method: "POST",
        body: JSON.stringify({ username: loginUsername, password: loginPassword }),
      });
      setUser(loggedIn);
      await refreshCompetitionData();
    } catch (error) {
      setAuthError(error instanceof Error ? error.message : "로그인에 실패했습니다.");
    } finally {
      setBusyAction(null);
    }
  }

  async function handleCreateTeam(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (selectedCompetitionId == null) {
      return;
    }
    setBusyAction("create-team");
    setPageError(null);
    try {
      const team = await api<Team>(`/competitions/${selectedCompetitionId}/teams`, {
        method: "POST",
        body: JSON.stringify({ name: teamName }),
      });
      setTeamName("");
      setSelectedTeamId(team.id);
      await refreshCompetitionData();
    } catch (error) {
      setPageError(error instanceof Error ? error.message : "팀 생성에 실패했습니다.");
    } finally {
      setBusyAction(null);
    }
  }

  async function handleSubmitFlag(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (selectedCompetitionId == null || selectedChallenge == null || selectedTeamId == null) {
      return;
    }
    setBusyAction("submit-flag");
    setSubmissionState(null);
    try {
      const result = await api<SubmissionResult>(
        `/competitions/${selectedCompetitionId}/challenges/${selectedChallenge.id}/submissions`,
        {
          method: "POST",
          headers: {
            "Idempotency-Key": crypto.randomUUID(),
          },
          body: JSON.stringify({ teamId: selectedTeamId, flag: flagInput }),
        },
      );
      setLastSubmission(result);
      setSubmissionState(
        result.result === "CORRECT"
          ? `정답 처리 완료, ${result.awardedScore}점 획득`
          : `결과: ${result.result}`,
      );
      setFlagInput("");
      await refreshCompetitionData();
    } catch (error) {
      setSubmissionState(error instanceof Error ? error.message : "제출에 실패했습니다.");
    } finally {
      setBusyAction(null);
    }
  }

  async function handleUnlockHint(hintId: number) {
    if (selectedCompetitionId == null || selectedChallenge == null || selectedTeamId == null) {
      return;
    }
    setBusyAction(`hint-${hintId}`);
    setPageError(null);
    try {
      await api(
        `/competitions/${selectedCompetitionId}/challenges/${selectedChallenge.id}/hints/${hintId}/unlock`,
        {
          method: "POST",
          body: JSON.stringify({ teamId: selectedTeamId }),
        },
      );
      await refreshCompetitionData();
      await refreshSelectedChallenge();
    } catch (error) {
      setPageError(error instanceof Error ? error.message : "힌트 열람에 실패했습니다.");
    } finally {
      setBusyAction(null);
    }
  }

  function statusTone(status: string) {
    switch (status) {
      case "RUNNING":
      case "OPEN":
        return "is-live";
      case "FROZEN":
        return "is-warning";
      case "CLOSED":
      case "FINISHED":
        return "is-muted";
      default:
        return "";
    }
  }

  return (
    <main className="app-shell">
      <section className="masthead">
        <div>
          <p className="eyebrow">FLAGGRID PLAYER SURFACE</p>
          <h1>대회 참가 흐름을 바로 검증할 수 있는 프런트엔드 MVP</h1>
          <p className="lede">
            로그인, 대회 선택, 팀 생성, 문제 확인, 힌트 열람, Flag 제출, 리더보드 확인까지
            현재 백엔드 API에 직접 연결됩니다.
          </p>
        </div>
        <div className="session-card">
          <p className="session-label">세션 상태</p>
          {user ? (
            <>
              <strong>{user.username}</strong>
              <span>{user.role}</span>
              <small>참가자 기본 계정: `player / player123!`</small>
            </>
          ) : (
            <>
              <strong>비로그인</strong>
              <span>쓰기 작업은 로그인 후 사용 가능</span>
            </>
          )}
        </div>
      </section>

      <section className="workspace">
        <aside className="rail">
          <section className="panel">
            <div className="panel-head">
              <h2>로그인</h2>
            </div>
            <form className="stack-form" onSubmit={handleLogin}>
              <label>
                <span>아이디</span>
                <input value={loginUsername} onChange={(event) => setLoginUsername(event.target.value)} />
              </label>
              <label>
                <span>비밀번호</span>
                <input
                  type="password"
                  value={loginPassword}
                  onChange={(event) => setLoginPassword(event.target.value)}
                />
              </label>
              <button type="submit" disabled={busyAction === "login"}>
                {busyAction === "login" ? "로그인 중..." : "세션 시작"}
              </button>
              {authError ? <p className="notice error">{authError}</p> : null}
            </form>
          </section>

          <section className="panel">
            <div className="panel-head">
              <h2>대회</h2>
              <span>{competitions.length}개</span>
            </div>
            <div className="competition-list">
              {competitions.map((item) => (
                <button
                  key={item.id}
                  className={`competition-chip ${item.id === selectedCompetitionId ? "active" : ""}`}
                  onClick={() => setSelectedCompetitionId(item.id)}
                  type="button"
                >
                  <strong>{item.title}</strong>
                  <span>{item.mode}</span>
                  <em className={statusTone(item.status)}>{item.status}</em>
                </button>
              ))}
            </div>
          </section>

          <section className="panel">
            <div className="panel-head">
              <h2>팀</h2>
              <span>{selectedTeamId ? `선택 #${selectedTeamId}` : "미선택"}</span>
            </div>
            <form className="stack-form compact" onSubmit={handleCreateTeam}>
              <label>
                <span>새 팀 이름</span>
                <input
                  placeholder="red-team"
                  value={teamName}
                  onChange={(event) => setTeamName(event.target.value)}
                />
              </label>
              <button type="submit" disabled={!user || !selectedCompetitionId || busyAction === "create-team"}>
                {busyAction === "create-team" ? "생성 중..." : "내 팀 만들기"}
              </button>
            </form>
            <div className="team-list">
              {teams.map((team) => (
                <button
                  key={team.id}
                  className={`team-row ${team.id === selectedTeamId ? "active" : ""}`}
                  type="button"
                  onClick={() => setSelectedTeamId(team.id)}
                >
                  <strong>{team.name}</strong>
                  <span>{team.totalScore} pts</span>
                </button>
              ))}
            </div>
          </section>
        </aside>

        <section className="main-stage">
          <section className="panel hero-panel">
            <div className="panel-head">
              <h2>{competition?.title ?? "대회를 선택하세요"}</h2>
              {competition ? <span className={statusTone(competition.status)}>{competition.status}</span> : null}
            </div>
            <div className="hero-metrics">
              <article>
                <span>모드</span>
                <strong>{competition?.mode ?? "-"}</strong>
              </article>
              <article>
                <span>문제</span>
                <strong>{challenges.length}</strong>
              </article>
              <article>
                <span>팀</span>
                <strong>{teams.length}</strong>
              </article>
              <article>
                <span>선택 팀 점수</span>
                <strong>{teams.find((team) => team.id === selectedTeamId)?.totalScore ?? "-"}</strong>
              </article>
            </div>
            {pageError ? <p className="notice error">{pageError}</p> : null}
            {submissionState ? <p className="notice success">{submissionState}</p> : null}
          </section>

          <section className="content-grid">
            <div className="panel">
              <div className="panel-head">
                <h2>문제 목록</h2>
                <span>{selectedChallenge ? `선택 #${selectedChallenge.id}` : "선택 없음"}</span>
              </div>
              <div className="challenge-list">
                {challenges.map((challenge) => (
                  <button
                    key={challenge.id}
                    className={`challenge-card ${challenge.id === selectedChallenge?.id ? "active" : ""}`}
                    type="button"
                    onClick={() => setSelectedChallengeId(challenge.id)}
                  >
                    <div>
                      <strong>{challenge.title}</strong>
                      <p>{challenge.category}</p>
                    </div>
                    <div className="challenge-meta">
                      <span>{challenge.score} pts</span>
                      <em className={statusTone(challenge.status)}>{challenge.status}</em>
                    </div>
                  </button>
                ))}
              </div>
            </div>

            <div className="panel detail-panel">
              <div className="panel-head">
                <h2>{selectedChallenge?.title ?? "문제를 선택하세요"}</h2>
                {selectedChallenge ? <span>{selectedChallenge.score} pts</span> : null}
              </div>
              {selectedChallenge ? (
                <>
                  <p className="markdown-block">{selectedChallenge.bodyMarkdown}</p>

                  <form className="stack-form" onSubmit={handleSubmitFlag}>
                    <label>
                      <span>Flag 제출</span>
                      <input
                        placeholder="FLAG{...}"
                        value={flagInput}
                        onChange={(event) => setFlagInput(event.target.value)}
                      />
                    </label>
                    <button
                      type="submit"
                      disabled={!user || !selectedTeamId || busyAction === "submit-flag" || !flagInput}
                    >
                      {busyAction === "submit-flag" ? "제출 중..." : "정답 제출"}
                    </button>
                  </form>

                  <div className="subgrid">
                    <section>
                      <h3>힌트</h3>
                      <div className="hint-list">
                        {selectedChallenge.hints.length === 0 ? <p className="empty">등록된 힌트 없음</p> : null}
                        {selectedChallenge.hints.map((hint) => (
                          <article key={hint.id} className="hint-card">
                            <div className="hint-head">
                              <strong>{hint.title}</strong>
                              <span>{hint.cost} pts</span>
                            </div>
                            {hint.unlocked ? (
                              <p>{hint.bodyMarkdown}</p>
                            ) : (
                              <button
                                type="button"
                                disabled={!selectedTeamId || busyAction === `hint-${hint.id}`}
                                onClick={() => void handleUnlockHint(hint.id)}
                              >
                                {busyAction === `hint-${hint.id}` ? "열람 중..." : "힌트 열기"}
                              </button>
                            )}
                          </article>
                        ))}
                      </div>
                    </section>

                    <section>
                      <h3>첨부 메타데이터</h3>
                      <div className="attachment-list">
                        {selectedChallenge.attachments.length === 0 ? <p className="empty">등록된 첨부 없음</p> : null}
                        {selectedChallenge.attachments.map((attachment) => (
                          <article key={attachment.id} className="attachment-card">
                            <strong>{attachment.fileName}</strong>
                            <span>{attachment.contentType}</span>
                            <small>{attachment.sizeBytes.toLocaleString()} bytes</small>
                          </article>
                        ))}
                      </div>
                    </section>
                  </div>
                </>
              ) : (
                <p className="empty">이 대회에 공개된 문제가 아직 없습니다.</p>
              )}
            </div>

            <div className="panel">
              <div className="panel-head">
                <h2>리더보드</h2>
                <span>{leaderboard.length}팀</span>
              </div>
              <div className="leaderboard">
                {leaderboard.map((entry) => (
                  <article key={entry.teamId} className="leaderboard-row">
                    <strong>#{entry.rank}</strong>
                    <span>{entry.teamName}</span>
                    <em>{entry.totalScore} pts</em>
                  </article>
                ))}
              </div>
              {lastSubmission ? (
                <div className="last-result">
                  <span>최근 제출 #{lastSubmission.submissionId}</span>
                  <strong>{lastSubmission.result}</strong>
                </div>
              ) : null}
            </div>
          </section>
        </section>
      </section>

      {loading ? <div className="loading-curtain">세션과 대회 정보를 불러오는 중...</div> : null}
    </main>
  );
}
