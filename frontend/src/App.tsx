import { FormEvent, useEffect, useRef, useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";

type AuthUser = { username: string; role: string };
type Problem = { title: string; status: number; detail: string; code: string };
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
type Hint = { id: number; title: string; cost: number; unlocked: boolean; bodyMarkdown?: string | null };
type Attachment = {
  id: number;
  fileName: string;
  storageKey: string;
  contentType: string;
  sizeBytes: number;
  createdAt: string;
};
type HintDraft = { title: string; bodyMarkdown: string; cost: string };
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
type LeaderboardEntry = { rank: number; teamId: number; teamName: string; totalScore: number };
type SubmissionResult = { submissionId: number; result: string; awardedScore: number };
type Announcement = {
  id: number;
  competitionId: number;
  title: string;
  bodyMarkdown: string;
  authorUsername: string;
  createdAt: string;
};
type AuditLog = {
  id: number;
  actorUsername: string;
  action: string;
  targetType: string;
  targetId: string;
  detail: string;
  occurredAt: string;
};
type CompetitionOverview = {
  competition: {
    id: number;
    slug: string;
    title: string;
    mode: string;
    status: string;
    startsAt: string | null;
    freezesAt: string | null;
    endsAt: string | null;
  };
  teams: {
    total: number;
    active: number;
    disabled: number;
    topTeam: { id: number; name: string; totalScore: number } | null;
  };
  challenges: {
    total: number;
    draft: number;
    open: number;
    closed: number;
  };
  attachments: {
    total: number;
    uploaded: number;
    pending: number;
  };
  activity: {
    announcements: number;
    submissions: number;
    correctSubmissions: number;
    incorrectSubmissions: number;
    scoreEvents: number;
    lastSubmissionAt: string | null;
    lastAnnouncementAt: string | null;
    lastScoreEventAt: string | null;
  };
};
type CompetitionExportBundle = {
  exportVersion: string;
  exportedAt: string;
  competition: {
    slug: string;
    title: string;
    mode: string;
    startsAt: string | null;
    freezesAt: string | null;
    endsAt: string | null;
  };
  challenges: Array<{
    slug: string;
    title: string;
    category: string;
    bodyMarkdown: string;
    score: number;
    flag: string;
    hints: Array<{ title: string; bodyMarkdown: string; cost: number }>;
    attachments: Array<{ fileName: string; storageKey: string; contentType: string; sizeBytes: number }>;
  }>;
  announcements: Array<{
    title: string;
    bodyMarkdown: string;
    authorUsername: string;
    createdAt: string;
  }>;
};
type ImportJobResponse = {
  jobId: number;
  status: string;
  sourceSlug: string;
  sourceTitle: string;
  challengeCount: number;
  announcementCount: number;
  attachmentCount: number;
  validationErrors: Array<{ code: string; message: string }>;
  validationWarnings: Array<{ code: string; message: string }>;
  canApply: boolean;
};
type ApplyImportJobResponse = {
  jobId: number;
  importedCompetition: Competition;
  challengeCount: number;
  announcementCount: number;
  attachmentCount: number;
};
type AttachmentUploadSessionResponse = {
  sessionId: string;
  storageKey: string;
  uploadUrl: string;
  completionUrl: string;
  method: string;
  expiresAt: string;
  requiredHeaders: Record<string, string>;
};
type AttachmentDownloadTicketResponse = {
  attachmentId: number;
  fileName: string;
  contentType: string;
  sizeBytes: number;
  downloadUrl: string;
  expiresAt: string;
};
type EventStreamState = "idle" | "connecting" | "live" | "retrying";
type CompetitionEventType =
  | "announcement.created"
  | "competition.created"
  | "competition.transitioned"
  | "resync-required"
  | "score.adjusted"
  | "submission.correct";
type EventPulseTone = "idle" | "announcement" | "score" | "system";
type OpsNoticeTone = "success" | "error";
type LiveEventEntry = { label: string; tone: EventPulseTone; receivedAt: number };
type OverlayView = "scoreboard" | "account" | "rules" | "login" | null;
type ArenaModuleKey = "registry" | "detail" | "intel" | "leaderboard" | "feed";
type PublicPage = "main" | "countdown" | "rules" | "login" | "registration";
type FilterTab = "category" | "status";
type ModuleViewMode = "compact" | "full";
type LoggedInPage = "game" | "viewmode" | "admin";
const REGISTRATION_EMBLEMS = ["KR", "CT", "FB", "42", "OS", "PK", "AI", "DB", "RF", "IO", "VM", "NX"] as const;
const PUBLIC_RULES = [
  ["Rule 1", "Cooperation", "No cooperation between teams with independent accounts. Sharing keys or revealing hints to other teams is prohibited."],
  ["Rule 2", "Attacking Scoreboard", "Do not attack the competition infrastructure. If you find a bug, report it to organizers immediately."],
  ["Rule 3", "Sabotage", "Do not hinder or sabotage other teams' progress in any way."],
  ["Rule 4", "Bruteforcing", "No brute forcing of challenge flags or keys against the scoring site."],
  ["Rule 5", "Denial Of Service", "DoSing the platform or challenge systems is forbidden."],
  ["Legal", "Disclaimer", "Participation is at your own risk, and technical issues may occur without organizer liability."],
] as const;

const teamStorageKey = (competitionId: number) => `flaggrid.team.${competitionId}`;
const arenaModuleStorageKey = "flaggrid.arena.modules";
const competitionEventTypes: CompetitionEventType[] = [
  "announcement.created",
  "competition.created",
  "competition.transitioned",
  "score.adjusted",
  "submission.correct",
];

async function api<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(`/api/v1${path}`, {
    credentials: "include",
    ...init,
    headers: { "Content-Type": "application/json", ...(init?.headers ?? {}) },
  });
  if (!response.ok) {
    const problem = (await response.json().catch(() => null)) as Problem | null;
    throw new Error(problem?.detail ?? `${response.status} ${response.statusText}`);
  }
  if (response.status === 204) return undefined as T;
  return response.json() as Promise<T>;
}

function normalizeSearchText(value: string) {
  return value.toLowerCase().replace(/[^a-z0-9가-힣]+/g, " ").trim();
}

function buildPublicCountdown(startsAt: string | null) {
  if (startsAt == null) {
    return { headline: "SOON", parts: ["--", "--", "--", "--"] };
  }

  const target = new Date(startsAt).getTime();
  const now = Date.now();
  if (Number.isNaN(target) || target <= now) {
    return { headline: "IN PROGRESS", parts: ["--", "--", "--", "--"] };
  }

  const diff = target - now;
  const dayMs = 24 * 60 * 60 * 1000;
  const hourMs = 60 * 60 * 1000;
  const minuteMs = 60 * 1000;
  const days = Math.floor(diff / dayMs);
  const hours = Math.floor((diff % dayMs) / hourMs);
  const minutes = Math.floor((diff % hourMs) / minuteMs);
  const seconds = Math.floor((diff % minuteMs) / 1000);
  return {
    headline: new Date(startsAt).toLocaleString(),
    parts: [days, hours, minutes, seconds].map((value) => String(value).padStart(2, "0")),
  };
}

const emptyChallengeForm = {
  slug: "",
  title: "",
  category: "misc",
  bodyMarkdown: "",
  score: "100",
  flag: "",
  hints: [] as HintDraft[],
};

export function App() {
  const location = useLocation();
  const navigate = useNavigate();
  const [user, setUser] = useState<AuthUser | null>(null);
  const [loading, setLoading] = useState(true);
  const [authError, setAuthError] = useState<string | null>(null);
  const [pageError, setPageError] = useState<string | null>(null);
  const [busyAction, setBusyAction] = useState<string | null>(null);
  const [submissionState, setSubmissionState] = useState<string | null>(null);
  const [opsNotice, setOpsNotice] = useState<{ tone: OpsNoticeTone; message: string } | null>(null);

  const [loginUsername, setLoginUsername] = useState("player");
  const [loginPassword, setLoginPassword] = useState("player123!");

  const [competitions, setCompetitions] = useState<Competition[]>([]);
  const [competition, setCompetition] = useState<Competition | null>(null);
  const [selectedCompetitionId, setSelectedCompetitionId] = useState<number | null>(null);

  const [teams, setTeams] = useState<Team[]>([]);
  const [selectedTeamId, setSelectedTeamId] = useState<number | null>(null);
  const [teamName, setTeamName] = useState("");

  const [challenges, setChallenges] = useState<Challenge[]>([]);
  const [selectedChallengeId, setSelectedChallengeId] = useState<number | null>(null);
  const [challengeStatusFilter, setChallengeStatusFilter] = useState<"ALL" | "OPEN" | "DRAFT" | "CLOSED">("ALL");
  const [challengeCategoryFilter, setChallengeCategoryFilter] = useState("ALL");
  const [filterTab, setFilterTab] = useState<FilterTab>("category");
  const [leaderboard, setLeaderboard] = useState<LeaderboardEntry[]>([]);
  const [announcements, setAnnouncements] = useState<Announcement[]>([]);
  const [auditLogs, setAuditLogs] = useState<AuditLog[]>([]);
  const [competitionOverview, setCompetitionOverview] = useState<CompetitionOverview | null>(null);
  const [eventStreamState, setEventStreamState] = useState<EventStreamState>("idle");
  const [lastEventLabel, setLastEventLabel] = useState<string | null>(null);
  const [eventPulseTone, setEventPulseTone] = useState<EventPulseTone>("idle");
  const [liveEvents, setLiveEvents] = useState<LiveEventEntry[]>([]);
  const [currentTime, setCurrentTime] = useState(() => Date.now());

  const [flagInput, setFlagInput] = useState("");
  const [lastSubmission, setLastSubmission] = useState<SubmissionResult | null>(null);

  const [competitionTargetStatus, setCompetitionTargetStatus] = useState("READY");
  const [challengeTransitionStatus, setChallengeTransitionStatus] = useState("OPEN");
  const [challengeForm, setChallengeForm] = useState(emptyChallengeForm);
  const [announcementTitle, setAnnouncementTitle] = useState("");
  const [announcementBody, setAnnouncementBody] = useState("");
  const [adjustPoints, setAdjustPoints] = useState("10");
  const [adjustReason, setAdjustReason] = useState("");
  const [exportBundleText, setExportBundleText] = useState("");
  const [stagedImportJob, setStagedImportJob] = useState<ImportJobResponse | null>(null);
  const [importTargetSlug, setImportTargetSlug] = useState("");
  const [importTargetTitle, setImportTargetTitle] = useState("");
  const [attachmentForm, setAttachmentForm] = useState({
    fileName: "",
    storageKey: "",
    contentType: "application/octet-stream",
    sizeBytes: "1024",
  });
  const [attachmentFile, setAttachmentFile] = useState<File | null>(null);
  const [overlayView, setOverlayView] = useState<OverlayView>(null);
  const [leaderboardViewMode, setLeaderboardViewMode] = useState<ModuleViewMode>("compact");
  const [activityViewMode, setActivityViewMode] = useState<ModuleViewMode>("compact");
  const [registrationDraft, setRegistrationDraft] = useState({
    teamName: "",
    password: "",
    token: "",
    members: [
      { name: "", email: "" },
      { name: "", email: "" },
      { name: "", email: "" },
      { name: "", email: "" },
    ],
  });
  const [selectedRegistrationEmblem, setSelectedRegistrationEmblem] = useState<(typeof REGISTRATION_EMBLEMS)[number]>(REGISTRATION_EMBLEMS[0]);
  const [arenaModules, setArenaModules] = useState<Record<ArenaModuleKey, boolean>>(() => ({
    registry: true,
    detail: true,
    intel: true,
    leaderboard: true,
    feed: true,
  }));

  const role = user?.role ?? null;
  const canManageChallenges = role === "AUTHOR" || role === "OPERATOR" || role === "ADMIN";
  const canOperateCompetition = role === "OPERATOR" || role === "ADMIN";
  const canAdjustScores = role === "OPERATOR" || role === "ADMIN";
  const canReadAuditLogs = role === "OPERATOR" || role === "ADMIN";
  const canUseImportExport = role === "ADMIN";
  const canViewOperationsOverview = role === "OPERATOR" || role === "ADMIN";
  const hasStaffWorkspace = canManageChallenges || canOperateCompetition || canAdjustScores || canReadAuditLogs || canUseImportExport || canViewOperationsOverview;
  const selectedChallenge = challenges.find((item) => item.id === selectedChallengeId) ?? challenges[0] ?? null;
  const isDraftChallenge = selectedChallenge?.status === "DRAFT";
  const selectedTeam = teams.find((team) => team.id === selectedTeamId) ?? null;
  const selectedLeaderboardEntry = leaderboard.find((entry) => entry.teamId === selectedTeamId) ?? null;
  const leaderEntry = leaderboard[0] ?? null;
  const leadingGap = selectedLeaderboardEntry && leaderEntry ? leaderEntry.totalScore - selectedLeaderboardEntry.totalScore : null;
  const teamLeaderboardIndex = selectedLeaderboardEntry ? leaderboard.findIndex((entry) => entry.teamId === selectedLeaderboardEntry.teamId) : -1;
  const teamAheadEntry = teamLeaderboardIndex > 0 ? leaderboard[teamLeaderboardIndex - 1] : null;
  const teamBehindEntry = teamLeaderboardIndex >= 0 && teamLeaderboardIndex < leaderboard.length - 1 ? leaderboard[teamLeaderboardIndex + 1] : null;
  const leaderboardWindow = selectedLeaderboardEntry == null
    ? leaderboard.slice(0, 4)
    : leaderboard.filter((entry) => (
      entry.teamId === selectedLeaderboardEntry.teamId
      || entry.teamId === leaderEntry?.teamId
      || entry.teamId === teamAheadEntry?.teamId
      || entry.teamId === teamBehindEntry?.teamId
    ));
  const leaderboardMaxScore = leaderboard[0]?.totalScore ?? 0;
  const openChallengeCount = challenges.filter((challenge) => challenge.status === "OPEN").length;
  const draftChallengeCount = challenges.filter((challenge) => challenge.status === "DRAFT").length;
  const closedChallengeCount = challenges.filter((challenge) => challenge.status === "CLOSED").length;
  const challengeCategories = Array.from(new Set(challenges.map((challenge) => challenge.category))).sort();
  const filteredChallenges = challenges.filter((challenge) => {
    const statusMatched = challengeStatusFilter === "ALL" || challenge.status === challengeStatusFilter;
    const categoryMatched = challengeCategoryFilter === "ALL" || challenge.category === challengeCategoryFilter;
    return statusMatched && categoryMatched;
  });
  const rankedChallenges = filteredChallenges
    .map((challenge) => {
      const hintCount = challenge.hints.length;
      const attachmentCount = challenge.attachments.length;
      const basePriority = challenge.score;
      const resourceWeight = attachmentCount > 0 ? 40 : hintCount > 0 ? 20 : 10;
      const comebackWeight = leadingGap != null && leadingGap > 0 && challenge.score >= leadingGap ? 120 : 0;
      const statusWeight = challenge.status === "OPEN" ? 1000 : challenge.status === "DRAFT" ? 100 : 0;
      const priorityScore = statusWeight + basePriority + resourceWeight + comebackWeight;
      const focusLabel = comebackWeight > 0
        ? "comeback"
        : attachmentCount > 0
          ? "analysis"
          : challenge.score >= 300
            ? "high-value"
            : "quick-hit";
      return { challenge, priorityScore, focusLabel };
    })
    .sort((left, right) => right.priorityScore - left.priorityScore || right.challenge.score - left.challenge.score || left.challenge.id - right.challenge.id);
  const priorityChallenge = rankedChallenges[0] ?? null;
  const selectedChallengeRankIndex = selectedChallenge == null
    ? -1
    : rankedChallenges.findIndex(({ challenge }) => challenge.id === selectedChallenge.id);
  const selectedChallengeRank = selectedChallengeRankIndex >= 0 ? selectedChallengeRankIndex + 1 : null;
  const nextChallengeCandidate = selectedChallengeRankIndex >= 0 ? rankedChallenges[selectedChallengeRankIndex + 1]?.challenge ?? null : null;
  const projectedTeamScore = selectedTeam && selectedChallenge ? selectedTeam.totalScore + selectedChallenge.score : null;
  const projectedRank = projectedTeamScore == null
    ? null
    : leaderboard.reduce((rank, entry) => (entry.teamId !== selectedTeamId && entry.totalScore > projectedTeamScore ? rank + 1 : rank), 1);
  const projectedSwingLabel = selectedLeaderboardEntry && projectedRank
    ? projectedRank < selectedLeaderboardEntry.rank
      ? `up ${selectedLeaderboardEntry.rank - projectedRank} places`
      : projectedRank === selectedLeaderboardEntry.rank
        ? "hold rank"
        : `down ${projectedRank - selectedLeaderboardEntry.rank} places`
    : "projection pending";
  const leaderboardImpactCards = selectedChallenge == null ? [] : [
    {
      label: "Current Target",
      headline: `${selectedChallenge.score} pts`,
      detail: `${selectedChallenge.title} · ${selectedChallenge.category}`,
      tone: "leader-impact-neutral",
    },
    {
      label: "Immediate Overtake",
      headline: teamAheadEntry && selectedTeam && selectedChallenge.score >= teamAheadEntry.totalScore - selectedTeam.totalScore
        ? teamAheadEntry.teamName
        : "not direct",
      detail: teamAheadEntry && selectedTeam
        ? `${teamAheadEntry.totalScore - selectedTeam.totalScore} pts gap`
        : "lead team pending",
      tone: teamAheadEntry && selectedTeam && selectedChallenge.score >= teamAheadEntry.totalScore - selectedTeam.totalScore
        ? "leader-impact-up"
        : "leader-impact-neutral",
    },
    {
      label: "Projected Standing",
      headline: projectedRank != null ? `#${projectedRank}` : "pending",
      detail: projectedTeamScore != null ? `${projectedSwingLabel} · ${projectedTeamScore} pts` : "calculated after team selection",
      tone: projectedRank != null && selectedLeaderboardEntry != null && projectedRank < selectedLeaderboardEntry.rank
        ? "leader-impact-up"
        : "leader-impact-neutral",
    },
  ];
  const podiumEntries = leaderboard.slice(0, 3);
  const leaderboardModuleEntries = leaderboard.slice(0, 5);
  const unlockedHintCount = selectedChallenge?.hints.filter((hint) => hint.unlocked).length ?? 0;
  const lockedHintCount = selectedChallenge ? selectedChallenge.hints.length - unlockedHintCount : 0;
  const selectedChallengePriority = selectedChallenge == null
    ? null
    : selectedChallenge.score >= 400
      ? "high-value strike"
      : selectedChallenge.score >= 200
        ? "mid-tier recovery"
        : "fast capture";
  const selectedChallengeAccessLabel = selectedChallenge == null
    ? "challenge required"
    : selectedChallenge.attachments.length > 0
      ? "file-analysis entry"
      : selectedChallenge.hints.length > 0
        ? "hint-managed"
        : "direct assault";
  const selectedChallengeTacticalNote = selectedChallenge == null
    ? "Select a challenge to calculate attack priority and access conditions."
    : selectedChallenge.attachments.length > 0
      ? "Secure the attachment set first and open the local analysis path before solving."
      : lockedHintCount > 0
        ? "Compare hint cost against the active chase gap before spending on blocked sections."
        : "This route supports immediate solving without additional support resources.";
  const selectedChallengePressure = selectedChallenge == null
    ? "awaiting target"
    : leadingGap != null && leadingGap > 0 && selectedChallenge.score >= leadingGap
      ? "lead swing"
      : selectedChallenge.score >= 300
        ? "high-value pressure"
        : "stable points";
  const challengeIntelCards = selectedChallenge == null ? [] : [
    {
      label: "Chase Vector",
      headline: projectedSwingLabel,
      detail: projectedTeamScore != null
        ? `projected ${projectedTeamScore} pts after a ${selectedChallenge.score} pt solve`
        : "Projected swing appears when the selected team score is available.",
      tone: projectedRank != null && selectedLeaderboardEntry != null && projectedRank < selectedLeaderboardEntry.rank
        ? "intel-impact-up"
        : "intel-impact-neutral",
    },
    {
      label: "Pressure Target",
      headline: teamAheadEntry ? teamAheadEntry.teamName : "defend lead",
      detail: teamAheadEntry
        ? `${teamAheadEntry.totalScore - (selectedTeam?.totalScore ?? 0)} pts gap · target ${selectedChallenge.score} pts`
        : "There is no team ahead to chase right now.",
      tone: teamAheadEntry && selectedChallenge.score >= teamAheadEntry.totalScore - (selectedTeam?.totalScore ?? 0)
        ? "intel-impact-up"
        : "intel-impact-neutral",
    },
    {
      label: "Challenge Value",
      headline: selectedChallengePressure,
      detail: selectedTeam
        ? `${selectedTeam.name} · ${selectedChallenge.category} · ${selectedChallenge.score} pts`
        : "Challenge value sharpens after a team is selected.",
      tone: selectedChallengePressure === "lead swing" ? "intel-impact-up" : "intel-impact-neutral",
    },
  ];
  const resourcePriorityCards = selectedChallenge == null ? [] : [
    {
      label: "Hint Line",
      headline: lockedHintCount > 0 ? `${lockedHintCount} locked` : "available now",
      detail: lockedHintCount > 0
        ? "Unlock only after checking score cushion against the active chase pressure."
        : "Only unlocked hints remain, so the body can be reviewed immediately.",
      tone: lockedHintCount > 0 ? "resource-watch" : "resource-ready",
    },
    {
      label: "Attachment Line",
      headline: selectedChallenge.attachments.length > 0 ? `${selectedChallenge.attachments.length} ready` : "no attachments",
      detail: selectedChallenge.attachments.length > 0
        ? "For file-based challenges, open the download ticket first and secure the local analysis path."
        : "The solve path can continue directly through the body and hints.",
      tone: selectedChallenge.attachments.length > 0 ? "resource-ready" : "resource-idle",
    },
  ];
  const submissionGuidanceCards = selectedChallenge == null ? [] : [
    {
      label: "Latest Verdict",
      headline: lastSubmission?.result ?? "pending",
      detail: lastSubmission?.result === "CORRECT"
        ? "Solve confirmed. Move to the next high-value or chase target."
        : lastSubmission?.result === "INCORRECT"
          ? (lockedHintCount > 0
            ? "If misses repeat, compare hint cost against the live score gap before unlocking."
            : "Recheck the body and attachment clues before spending more on hints.")
          : "Before the first submission, sort the hint cost and attachment analysis order.",
      tone: lastSubmission?.result === "CORRECT" ? "guidance-success" : lastSubmission?.result === "INCORRECT" ? "guidance-warning" : "guidance-idle",
    },
    {
      label: "Next Action",
      headline: lockedHintCount > 0 ? "unlock hint" : selectedChallenge.attachments.length > 0 ? "review attachments" : "retry now",
      detail: lockedHintCount > 0
        ? `${lockedHintCount} locked hints · pressure before unlock: ${selectedChallengePressure}`
        : selectedChallenge.attachments.length > 0
          ? "Open the download ticket and recheck the local analysis output."
          : "You can continue the next attempt without consuming support resources.",
      tone: lockedHintCount > 0 ? "guidance-live" : "guidance-idle",
    },
  ];
  const challengeReadinessChecks = selectedChallenge == null ? [] : [
    {
      label: "Slug",
      headline: challengeForm.slug.trim() ? "confirmed" : "missing",
      detail: challengeForm.slug.trim() || "slug required",
      tone: challengeForm.slug.trim() ? "ops-check-ready" : "ops-check-missing",
    },
    {
      label: "Flag",
      headline: selectedChallenge.status === "DRAFT"
        ? (challengeForm.flag.trim() ? "draft-ready" : "required")
        : "locked",
      detail: selectedChallenge.status === "DRAFT"
        ? (challengeForm.flag.trim() ? "editable before release" : "flag required before release")
        : "cannot change after release",
      tone: selectedChallenge.status === "DRAFT"
        ? (challengeForm.flag.trim() ? "ops-check-ready" : "ops-check-missing")
        : "ops-check-locked",
    },
    {
      label: "Hints",
      headline: challengeForm.hints.length > 0 ? `${challengeForm.hints.length}` : "none",
      detail: challengeForm.hints.length > 0 ? "recheck cost and body copy" : "prepare at least one when needed",
      tone: challengeForm.hints.length > 0 ? "ops-check-ready" : "ops-check-watch",
    },
    {
      label: "Attachments",
      headline: `${selectedChallenge.attachments.length}`,
      detail: selectedChallenge.attachments.length > 0 ? "download ticket available" : "file challenges need metadata",
      tone: selectedChallenge.attachments.length > 0 ? "ops-check-ready" : "ops-check-watch",
    },
  ];
  const challengeCategorySummary = Array.from(
    challenges.reduce((map, challenge) => {
      const current = map.get(challenge.category) ?? 0;
      map.set(challenge.category, current + 1);
      return map;
    }, new Map<string, number>()),
  )
    .sort((left, right) => right[1] - left[1])
    .slice(0, 4);
  const recentAnnouncements = announcements.slice(0, 3);
  const challengeByFeedText = (text: string) => {
    const normalizedText = normalizeSearchText(text);
    if (!normalizedText) return null;
    return challenges.find((challenge) => {
      const normalizedTitle = normalizeSearchText(challenge.title);
      const normalizedSlug = normalizeSearchText(challenge.slug);
      return normalizedTitle.length > 0 && normalizedText.includes(normalizedTitle)
        || normalizedSlug.length > 0 && normalizedText.includes(normalizedSlug);
    }) ?? null;
  };
  const liveEventCards = liveEvents.map((event) => ({
    ...event,
    relatedChallenge: challengeByFeedText(event.label),
  }));
  const briefingCards = recentAnnouncements.map((announcement) => ({
    ...announcement,
    relatedChallenge: challengeByFeedText(`${announcement.title} ${announcement.bodyMarkdown}`),
  }));
  const listViewChallenges = rankedChallenges.slice(0, 10);
  const expandedLeaderboard = leaderboard.slice(0, 12);
  const warMapSlots = [
    { left: "17%", top: "28%" },
    { left: "34%", top: "22%" },
    { left: "52%", top: "34%" },
    { left: "69%", top: "26%" },
    { left: "44%", top: "56%" },
    { left: "74%", top: "60%" },
  ];
  const warMapChallenges = rankedChallenges.slice(0, warMapSlots.length).map((item, index) => ({
    ...item,
    slot: warMapSlots[index],
    isSelected: item.challenge.id === selectedChallenge?.id,
  }));
  const arenaRules = [
    "Teams can score only on public challenges.",
    "Hint unlock costs and score adjustments are all recorded in the audit trail.",
    "During frozen periods, the player leaderboard may lock while operations scoring still continues.",
    "Attachment drops and announcement briefings should be reviewed together with the battle feed.",
  ];
  const publicPageParam = new URLSearchParams(location.search).get("page");
  const appPageParam = new URLSearchParams(location.search).get("p");
  const publicPage: PublicPage = publicPageParam === "countdown"
    || publicPageParam === "rules"
    || publicPageParam === "login"
    || publicPageParam === "registration"
    ? publicPageParam
    : "main";
  const appPage: LoggedInPage = appPageParam === "viewmode" || appPageParam === "admin" ? appPageParam : "game";
  const isAdminPage = appPage === "admin" && hasStaffWorkspace;
  const publicCompetition = competition ?? competitions[0] ?? null;
  const publicCountdown = buildPublicCountdown(publicCompetition?.startsAt ?? null);
  const arenaTimeline = [
    { label: "Ready", value: formatDateTime(competition?.startsAt ?? null), tone: statusTone(competition?.status ?? "") },
    { label: "Freeze", value: formatDateTime(competition?.freezesAt ?? null), tone: competition?.status === "FROZEN" ? "is-warning" : "" },
    { label: "Finish", value: formatDateTime(competition?.endsAt ?? null), tone: competition?.status === "FINISHED" ? "is-muted" : "" },
  ];
  const competitionClock = buildCompetitionClock(competition, currentTime);
  const gameClockSegments = Array.from({ length: 10 }, (_, index) => index < Math.ceil(competitionClock.progressPercent / 10));
  const opsActionQueue = buildOpsActionQueue(competitionOverview, canOperateCompetition, canManageChallenges, canAdjustScores);
  const opsCapabilities = [
    canOperateCompetition ? "competition controls" : null,
    canManageChallenges ? "challenge operations" : null,
    canAdjustScores ? "score adjustments" : null,
    canReadAuditLogs ? "audit review" : null,
    canUseImportExport ? "import / export" : null,
  ].filter((value): value is string => value != null);
  const activityLogItems = [
    lastEventLabel ? { label: "live feed", value: lastEventLabel, tone: "opponent-team" } : null,
    lastSubmission ? { label: "submission", value: `${lastSubmission.result} · #${lastSubmission.submissionId}`, tone: lastSubmission.result === "CORRECT" ? "your-team" : "opponent-team" } : null,
    recentAnnouncements[0] ? { label: "briefing", value: recentAnnouncements[0].title, tone: "neutral" } : null,
    selectedLeaderboardEntry ? { label: "rank", value: `#${selectedLeaderboardEntry.rank} · ${selectedLeaderboardEntry.totalScore} pts`, tone: "your-team" } : null,
  ].filter((item): item is { label: string; value: string; tone: "your-team" | "opponent-team" | "neutral" } => item != null);
  const announcementOpsChecks = [
    {
      label: "Briefing Status",
      headline: recentAnnouncements[0] ? "recent bulletin exists" : "initial bulletin needed",
      detail: recentAnnouncements[0] ? recentAnnouncements[0].title : "Prepare the first announcement before kickoff or state transitions.",
      tone: recentAnnouncements[0] ? "ops-check-ready" : "ops-check-missing",
    },
    {
      label: "Message Length",
      headline: announcementTitle.trim() ? `${announcementTitle.trim().length} chars title` : "title pending",
      detail: announcementBody.trim() ? `${announcementBody.trim().length} chars body` : "An empty body weakens feed readability.",
      tone: announcementTitle.trim() && announcementBody.trim() ? "ops-check-ready" : "ops-check-watch",
    },
  ];
  const parsedImportBundle = parseImportBundle(exportBundleText);
  const scoreAdjustmentChecks = [
    {
      label: "Target Team",
      headline: selectedTeam ? selectedTeam.name : "selection required",
      detail: selectedTeam ? `${selectedTeam.totalScore} pts · ${teamStatusLabel(selectedTeam.status)}` : "Choose the team before applying a score change.",
      tone: selectedTeam ? "ops-check-ready" : "ops-check-missing",
    },
    {
      label: "Score Delta",
      headline: adjustPoints.trim() ? `${adjustPoints.trim()} pts` : "input required",
      detail: adjustReason.trim() ? adjustReason.trim() : "Write a specific reason for the audit trail.",
      tone: adjustPoints.trim() && adjustReason.trim() ? "ops-check-ready" : "ops-check-watch",
    },
  ];
  const importExportChecks = [
    {
      label: "Bundle Status",
      headline: parsedImportBundle ? "format valid" : exportBundleText.trim() ? "format error" : "input pending",
      detail: parsedImportBundle
        ? `${parsedImportBundle.challenges.length} challenges · ${parsedImportBundle.announcements.length} announcements`
        : exportBundleText.trim()
          ? "Recheck the JSON shape and exportVersion field."
          : "Paste an exported bundle to start review.",
      tone: parsedImportBundle ? "ops-check-ready" : exportBundleText.trim() ? "ops-check-missing" : "ops-check-watch",
    },
    {
      label: "Staging Result",
      headline: stagedImportJob ? importJobStatusLabel(stagedImportJob.status) : "not created",
      detail: stagedImportJob
        ? `${stagedImportJob.validationWarnings.length} warnings · ${stagedImportJob.validationErrors.length} errors`
        : "Create an import job before applyability can be evaluated.",
      tone: stagedImportJob
        ? (stagedImportJob.canApply ? "ops-check-ready" : "ops-check-missing")
        : "ops-check-watch",
    },
    {
      label: "Apply Target",
      headline: importTargetSlug.trim() && importTargetTitle.trim() ? "configured" : "input required",
      detail: importTargetSlug.trim() && importTargetTitle.trim()
        ? `${importTargetSlug.trim()} · ${importTargetTitle.trim()}`
        : "Prepare both a new draft competition slug and title.",
      tone: importTargetSlug.trim() && importTargetTitle.trim() ? "ops-check-ready" : "ops-check-watch",
    },
  ];
  const auditSummaryCards = [
    {
      label: "Latest Record",
      headline: auditLogs[0] ? auditLogs[0].action : "pending",
      detail: auditLogs[0] ? `${auditLogs[0].actorUsername} · ${new Date(auditLogs[0].occurredAt).toLocaleString()}` : "The audit log is still empty.",
    },
    {
      label: "Record Count",
      headline: `${auditLogs.length}`,
      detail: auditLogs.length > 0 ? "Based on the currently loaded audit slice." : "Operations actions will accumulate here.",
    },
    {
      label: "Primary Target",
      headline: auditLogs[0] ? auditLogs[0].targetType : "pending",
      detail: auditLogs[0] ? `latest target #${auditLogs[0].targetId}` : "No tracked target has appeared yet.",
    },
  ];
  const latestCompetitionAudit = auditLogs.find((log) => log.action.startsWith("competition."));
  const refreshTimerRef = useRef<number | null>(null);
  const eventPulseTimerRef = useRef<number | null>(null);
  const auditPanelRef = useRef<HTMLElement | null>(null);
  const importPanelRef = useRef<HTMLElement | null>(null);

  useEffect(() => {
    void bootstrap();
  }, []);

  useEffect(() => {
    const timer = window.setInterval(() => setCurrentTime(Date.now()), 1000);
    return () => window.clearInterval(timer);
  }, []);

  useEffect(() => {
    if (selectedCompetitionId == null) return;
    const savedTeamId = window.localStorage.getItem(teamStorageKey(selectedCompetitionId));
    setSelectedTeamId(savedTeamId ? Number(savedTeamId) : null);
    void loadCompetitionWorkspace(selectedCompetitionId);
  }, [selectedCompetitionId]);

  useEffect(() => {
    if (selectedChallengeId != null) return;
    if (challenges.length > 0) setSelectedChallengeId(challenges[0].id);
  }, [challenges, selectedChallengeId]);

  useEffect(() => {
    if (filteredChallenges.length === 0) return;
    if (filteredChallenges.some((challenge) => challenge.id === selectedChallengeId)) return;
    setSelectedChallengeId(filteredChallenges[0].id);
  }, [filteredChallenges, selectedChallengeId]);

  useEffect(() => {
    if (selectedCompetitionId == null || selectedTeamId == null) return;
    window.localStorage.setItem(teamStorageKey(selectedCompetitionId), String(selectedTeamId));
  }, [selectedCompetitionId, selectedTeamId]);

  useEffect(() => {
    const saved = window.localStorage.getItem(arenaModuleStorageKey);
    if (!saved) return;
    try {
      const parsed = JSON.parse(saved) as Partial<Record<ArenaModuleKey, boolean>>;
      setArenaModules((current) => ({ ...current, ...parsed }));
    } catch {
      return;
    }
  }, []);

  useEffect(() => {
    window.localStorage.setItem(arenaModuleStorageKey, JSON.stringify(arenaModules));
  }, [arenaModules]);

  useEffect(() => {
    if (overlayView == null) return;
    const handleEscape = (event: KeyboardEvent) => {
      if (event.key === "Escape") setOverlayView(null);
    };
    window.addEventListener("keydown", handleEscape);
    return () => window.removeEventListener("keydown", handleEscape);
  }, [overlayView]);

  useEffect(() => {
    if (!selectedChallenge) return;
    setChallengeForm({
      slug: selectedChallenge.slug,
      title: selectedChallenge.title,
      category: selectedChallenge.category,
      bodyMarkdown: selectedChallenge.bodyMarkdown,
      score: String(selectedChallenge.score),
      flag: "",
      hints: selectedChallenge.hints.map((hint) => ({
        title: hint.title,
        bodyMarkdown: hint.bodyMarkdown ?? "",
        cost: String(hint.cost),
      })),
    });
  }, [selectedChallengeId, selectedChallenge]);

  useEffect(() => {
    if (selectedCompetitionId == null) {
      setEventStreamState("idle");
      setLastEventLabel(null);
      setEventPulseTone("idle");
      setLiveEvents([]);
      return;
    }

    setEventStreamState("connecting");
    const eventSource = new EventSource(`/api/v1/competitions/${selectedCompetitionId}/events/live`, {
      withCredentials: true,
    });

    const scheduleRefresh = () => {
      if (refreshTimerRef.current != null) {
        window.clearTimeout(refreshTimerRef.current);
      }
      refreshTimerRef.current = window.setTimeout(() => {
        refreshTimerRef.current = null;
        void loadCompetitionWorkspace(selectedCompetitionId);
      }, 250);
    };

    const triggerEventPulse = (tone: EventPulseTone) => {
      setEventPulseTone(tone);
      if (eventPulseTimerRef.current != null) {
        window.clearTimeout(eventPulseTimerRef.current);
      }
      eventPulseTimerRef.current = window.setTimeout(() => {
        eventPulseTimerRef.current = null;
        setEventPulseTone("idle");
      }, 1800);
    };

    const handleCompetitionEvent = (event: Event) => {
      const message = event as MessageEvent<string>;
      const tone = eventPulseToneForType(message.type);
      const label = describeCompetitionEvent(message.type, message.data);
      setEventStreamState("live");
      setLastEventLabel(label);
      setLiveEvents((current) => [{ label, tone, receivedAt: Date.now() }, ...current].slice(0, 5));
      triggerEventPulse(tone);
      scheduleRefresh();
    };

    const handleResyncRequired = () => {
      const label = "Event history gap detected. Re-syncing the full workspace.";
      const tone: EventPulseTone = "system";
      setEventStreamState("retrying");
      setLastEventLabel(label);
      setLiveEvents((current) => [{ label, tone, receivedAt: Date.now() }, ...current].slice(0, 5));
      triggerEventPulse(tone);
      scheduleRefresh();
    };

    competitionEventTypes.forEach((eventType) => {
      eventSource.addEventListener(eventType, handleCompetitionEvent);
    });
    eventSource.addEventListener("resync-required", handleResyncRequired);

    eventSource.onopen = () => {
      setEventStreamState("live");
    };

    eventSource.onerror = () => {
      setEventStreamState("retrying");
    };

    return () => {
      competitionEventTypes.forEach((eventType) => {
        eventSource.removeEventListener(eventType, handleCompetitionEvent);
      });
      eventSource.removeEventListener("resync-required", handleResyncRequired);
      eventSource.close();
      if (refreshTimerRef.current != null) {
        window.clearTimeout(refreshTimerRef.current);
        refreshTimerRef.current = null;
      }
      if (eventPulseTimerRef.current != null) {
        window.clearTimeout(eventPulseTimerRef.current);
        eventPulseTimerRef.current = null;
      }
    };
  }, [selectedCompetitionId, canReadAuditLogs, canViewOperationsOverview]);

  async function bootstrap() {
    setLoading(true);
    try {
      const currentUser = await api<AuthUser>("/auth/me");
      setUser(currentUser);
    } catch {
      setUser(null);
    } finally {
      await loadCompetitions();
      setLoading(false);
    }
  }

  async function loadCompetitions() {
    try {
      const data = await api<{ items: Competition[] }>("/competitions");
      setCompetitions(data.items);
      setSelectedCompetitionId((current) => current ?? data.items[0]?.id ?? null);
    } catch (error) {
      setPageError(error instanceof Error ? error.message : "Failed to load competition list.");
    }
  }

  async function loadCompetitionWorkspace(competitionId: number) {
    setPageError(null);
    try {
      const requests = [
        api<Competition>(`/competitions/${competitionId}`),
        api<{ items: Team[] }>(`/competitions/${competitionId}/teams`),
        api<{ items: Challenge[] }>(`/competitions/${competitionId}/challenges`),
        api<{ items: LeaderboardEntry[] }>(`/competitions/${competitionId}/leaderboard`),
        api<{ items: Announcement[] }>(`/competitions/${competitionId}/announcements`),
      ] as const;
      const [competitionData, teamData, challengeData, leaderboardData, announcementData] = await Promise.all(requests);
      setCompetition(competitionData);
      setTeams(teamData.items);
      setChallenges(challengeData.items);
      setLeaderboard(leaderboardData.items);
      setAnnouncements(announcementData.items);
      setSelectedChallengeId((current) =>
        challengeData.items.some((challenge) => challenge.id === current) ? current : challengeData.items[0]?.id ?? null,
      );
      if (canReadAuditLogs) {
        const auditData = await api<{ items: AuditLog[] }>("/admin/audit-logs");
        setAuditLogs(auditData.items.slice(0, 10));
      } else {
        setAuditLogs([]);
      }

      if (canViewOperationsOverview) {
        const overviewData = await api<CompetitionOverview>(`/admin/competitions/${competitionId}/overview`);
        setCompetitionOverview(overviewData);
      } else {
        setCompetitionOverview(null);
      }
    } catch (error) {
      setPageError(error instanceof Error ? error.message : "Failed to load competition workspace.");
    }
  }

  async function refreshCompetitionData() {
    if (selectedCompetitionId == null) return;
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
      setAuthError(error instanceof Error ? error.message : "Login failed.");
    } finally {
      setBusyAction(null);
    }
  }

  async function handleLogout() {
    setAuthError(null);
    setBusyAction("logout");
    try {
      await api("/auth/logout", { method: "POST" });
    } catch {
      // Clear local session state even if the backend session has already expired.
    } finally {
      setUser(null);
      setOverlayView(null);
      setSubmissionState(null);
      setSelectedTeamId(null);
      setBusyAction(null);
      navigate("/");
    }
  }

  async function handleCreateTeam(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (selectedCompetitionId == null) return;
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
      setPageError(error instanceof Error ? error.message : "Failed to create team.");
    } finally {
      setBusyAction(null);
    }
  }

  async function handleSubmitFlag(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (selectedCompetitionId == null || selectedChallenge == null || selectedTeamId == null) return;
    setBusyAction("submit-flag");
    setSubmissionState(null);
    try {
      const result = await api<SubmissionResult>(
        `/competitions/${selectedCompetitionId}/challenges/${selectedChallenge.id}/submissions`,
        {
          method: "POST",
          headers: { "Idempotency-Key": crypto.randomUUID() },
          body: JSON.stringify({ teamId: selectedTeamId, flag: flagInput }),
        },
      );
      setLastSubmission(result);
      setSubmissionState(result.result === "CORRECT" ? `Solve confirmed, ${result.awardedScore} pts awarded` : result.result);
      setFlagInput("");
      await refreshCompetitionData();
    } catch (error) {
      setSubmissionState(error instanceof Error ? error.message : "Submission failed.");
    } finally {
      setBusyAction(null);
    }
  }

  async function handleUnlockHint(hintId: number) {
    if (selectedCompetitionId == null || selectedChallenge == null || selectedTeamId == null) return;
    setBusyAction(`hint-${hintId}`);
    try {
      await api(`/competitions/${selectedCompetitionId}/challenges/${selectedChallenge.id}/hints/${hintId}/unlock`, {
        method: "POST",
        body: JSON.stringify({ teamId: selectedTeamId }),
      });
      await refreshCompetitionData();
    } catch (error) {
      setPageError(error instanceof Error ? error.message : "Failed to unlock hint.");
    } finally {
      setBusyAction(null);
    }
  }

  async function handleCompetitionTransition(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (selectedCompetitionId == null) return;
    setBusyAction("competition-transition");
    setOpsNotice(null);
    try {
      await api(`/competitions/${selectedCompetitionId}/transitions`, {
        method: "POST",
        body: JSON.stringify({ targetStatus: competitionTargetStatus }),
      });
      await refreshCompetitionData();
      setOpsNotice({ tone: "success", message: `Competition state changed to ${competitionStatusLabel(competitionTargetStatus)}.` });
    } catch (error) {
      setPageError(error instanceof Error ? error.message : "Failed to change competition state.");
      setOpsNotice({ tone: "error", message: error instanceof Error ? error.message : "Failed to change competition state." });
    } finally {
      setBusyAction(null);
    }
  }

  async function handleChallengeCreate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (selectedCompetitionId == null) return;
    setBusyAction("challenge-create");
    setOpsNotice(null);
    try {
      await api<Challenge>(`/competitions/${selectedCompetitionId}/challenges`, {
        method: "POST",
        body: JSON.stringify({
          ...challengeForm,
          score: Number(challengeForm.score),
          hints: challengeForm.hints.map((hint) => ({
            title: hint.title,
            bodyMarkdown: hint.bodyMarkdown,
            cost: Number(hint.cost),
          })),
        }),
      });
      setChallengeForm(emptyChallengeForm);
      await refreshCompetitionData();
      setOpsNotice({ tone: "success", message: "Challenge created." });
    } catch (error) {
      setPageError(error instanceof Error ? error.message : "Failed to create challenge.");
      setOpsNotice({ tone: "error", message: error instanceof Error ? error.message : "Failed to create challenge." });
    } finally {
      setBusyAction(null);
    }
  }

  async function handleChallengeUpdate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (selectedCompetitionId == null || selectedChallenge == null) return;
    setBusyAction("challenge-update");
    setOpsNotice(null);
    try {
      await api<Challenge>(`/competitions/${selectedCompetitionId}/challenges/${selectedChallenge.id}`, {
        method: "PATCH",
        body: JSON.stringify({
          ...challengeForm,
          score: Number(challengeForm.score),
          flag: selectedChallenge.status === "DRAFT" ? challengeForm.flag : "",
          hints: challengeForm.hints.map((hint) => ({
            title: hint.title,
            bodyMarkdown: hint.bodyMarkdown,
            cost: Number(hint.cost),
          })),
        }),
      });
      await refreshCompetitionData();
      setOpsNotice({ tone: "success", message: `Saved challenge "${selectedChallenge.title}".` });
    } catch (error) {
      setPageError(error instanceof Error ? error.message : "Failed to update challenge.");
      setOpsNotice({ tone: "error", message: error instanceof Error ? error.message : "Failed to update challenge." });
    } finally {
      setBusyAction(null);
    }
  }

  async function handleChallengeTransition(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (selectedCompetitionId == null || selectedChallenge == null) return;
    setBusyAction("challenge-transition");
    setOpsNotice(null);
    try {
      await api(`/competitions/${selectedCompetitionId}/challenges/${selectedChallenge.id}/transitions`, {
        method: "POST",
        body: JSON.stringify({ targetStatus: challengeTransitionStatus }),
      });
      await refreshCompetitionData();
      setOpsNotice({ tone: "success", message: `Challenge state changed to ${challengeStatusLabel(challengeTransitionStatus)}.` });
    } catch (error) {
      setPageError(error instanceof Error ? error.message : "Failed to change challenge state.");
      setOpsNotice({ tone: "error", message: error instanceof Error ? error.message : "Failed to change challenge state." });
    } finally {
      setBusyAction(null);
    }
  }

  async function handleAnnouncementCreate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (selectedCompetitionId == null) return;
    setBusyAction("announcement-create");
    setOpsNotice(null);
    try {
      await api(`/competitions/${selectedCompetitionId}/announcements`, {
        method: "POST",
        body: JSON.stringify({ title: announcementTitle, bodyMarkdown: announcementBody }),
      });
      setAnnouncementTitle("");
      setAnnouncementBody("");
      await refreshCompetitionData();
      setOpsNotice({ tone: "success", message: "Announcement published." });
    } catch (error) {
      setPageError(error instanceof Error ? error.message : "Failed to publish announcement.");
      setOpsNotice({ tone: "error", message: error instanceof Error ? error.message : "Failed to publish announcement." });
    } finally {
      setBusyAction(null);
    }
  }

  async function handleScoreAdjustment(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (selectedCompetitionId == null || selectedTeamId == null) return;
    setBusyAction("score-adjustment");
    setOpsNotice(null);
    try {
      await api("/admin/score-adjustments", {
        method: "POST",
        headers: { "Idempotency-Key": crypto.randomUUID() },
        body: JSON.stringify({
          competitionId: selectedCompetitionId,
          teamId: selectedTeamId,
          points: Number(adjustPoints),
          reason: adjustReason,
        }),
      });
      setAdjustReason("");
      setAdjustPoints("10");
      await refreshCompetitionData();
      setOpsNotice({ tone: "success", message: "Score adjustment applied." });
    } catch (error) {
      setPageError(error instanceof Error ? error.message : "Failed to apply score adjustment.");
      setOpsNotice({ tone: "error", message: error instanceof Error ? error.message : "Failed to apply score adjustment." });
    } finally {
      setBusyAction(null);
    }
  }

  async function handleCompetitionExport() {
    if (selectedCompetitionId == null) return;
    setBusyAction("competition-export");
    setOpsNotice(null);
    try {
      const bundle = await api<CompetitionExportBundle>(`/admin/competitions/${selectedCompetitionId}/export`);
      setExportBundleText(JSON.stringify(bundle, null, 2));
      setImportTargetSlug(`${bundle.competition.slug}-copy`);
      setImportTargetTitle(`${bundle.competition.title} Copy`);
      setOpsNotice({ tone: "success", message: "Competition bundle prepared." });
    } catch (error) {
      setPageError(error instanceof Error ? error.message : "Failed to export competition.");
      setOpsNotice({ tone: "error", message: error instanceof Error ? error.message : "Failed to export competition." });
    } finally {
      setBusyAction(null);
    }
  }

  async function handleCreateImportJob(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusyAction("import-job-create");
    setOpsNotice(null);
    try {
      const bundle = JSON.parse(exportBundleText) as CompetitionExportBundle;
      const response = await api<ImportJobResponse>("/admin/import-jobs", {
        method: "POST",
        body: JSON.stringify({ bundle }),
      });
      setStagedImportJob(response);
      setImportTargetSlug((current) => current || `${response.sourceSlug}-copy`);
      setImportTargetTitle((current) => current || `${response.sourceTitle} Copy`);
      setOpsNotice({ tone: "success", message: `Import job #${response.jobId} created.` });
    } catch (error) {
      setPageError(error instanceof Error ? error.message : "Failed to create import job.");
      setOpsNotice({ tone: "error", message: error instanceof Error ? error.message : "Failed to create import job." });
    } finally {
      setBusyAction(null);
    }
  }

  async function handleApplyImportJob(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (stagedImportJob == null) return;
    setBusyAction("import-job-apply");
    setOpsNotice(null);
    try {
      const response = await api<ApplyImportJobResponse>(`/admin/import-jobs/${stagedImportJob.jobId}/apply`, {
        method: "POST",
        body: JSON.stringify({ targetSlug: importTargetSlug, targetTitle: importTargetTitle }),
      });
      setSelectedCompetitionId(response.importedCompetition.id);
      setStagedImportJob(null);
      await loadCompetitions();
      await loadCompetitionWorkspace(response.importedCompetition.id);
      setOpsNotice({ tone: "success", message: `Import applied as new competition "${response.importedCompetition.title}".` });
    } catch (error) {
      setPageError(error instanceof Error ? error.message : "Failed to apply import.");
      setOpsNotice({ tone: "error", message: error instanceof Error ? error.message : "Failed to apply import." });
    } finally {
      setBusyAction(null);
    }
  }

  async function handleAttachmentCreate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (selectedCompetitionId == null || selectedChallenge == null) return;
    setBusyAction("attachment-create");
    setOpsNotice(null);
    try {
      await api<Challenge>(`/competitions/${selectedCompetitionId}/challenges/${selectedChallenge.id}/attachments`, {
        method: "POST",
        body: JSON.stringify({
          fileName: attachmentForm.fileName,
          storageKey: attachmentForm.storageKey,
          contentType: attachmentForm.contentType,
          sizeBytes: Number(attachmentForm.sizeBytes),
        }),
      });
      setAttachmentForm({
        fileName: "",
        storageKey: "",
        contentType: "application/octet-stream",
        sizeBytes: "1024",
      });
      await refreshCompetitionData();
      setOpsNotice({ tone: "success", message: "Attachment metadata registered." });
    } catch (error) {
      setPageError(error instanceof Error ? error.message : "Failed to register attachment metadata.");
      setOpsNotice({ tone: "error", message: error instanceof Error ? error.message : "Failed to register attachment metadata." });
    } finally {
      setBusyAction(null);
    }
  }

  async function handleAttachmentUpload(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (selectedCompetitionId == null || selectedChallenge == null || attachmentFile == null) return;
    setBusyAction("attachment-upload");
    setOpsNotice(null);
    try {
      const session = await api<AttachmentUploadSessionResponse>(
        `/competitions/${selectedCompetitionId}/challenges/${selectedChallenge.id}/attachment-upload-sessions`,
        {
          method: "POST",
          body: JSON.stringify({
            fileName: attachmentFile.name,
            contentType: attachmentFile.type || "application/octet-stream",
            sizeBytes: attachmentFile.size,
          }),
        },
      );
      const uploadResponse = await fetch(session.uploadUrl, {
        method: session.method,
        credentials: session.uploadUrl.startsWith("/") ? "include" : "omit",
        headers: session.requiredHeaders,
        body: attachmentFile,
      });
      if (!uploadResponse.ok) {
        const problem = (await uploadResponse.json().catch(() => null)) as Problem | null;
        throw new Error(problem?.detail ?? `${uploadResponse.status} ${uploadResponse.statusText}`);
      }
      const completionResponse = await fetch(session.completionUrl, {
        method: "POST",
        credentials: "include",
      });
      if (!completionResponse.ok) {
        const problem = (await completionResponse.json().catch(() => null)) as Problem | null;
        throw new Error(problem?.detail ?? `${completionResponse.status} ${completionResponse.statusText}`);
      }
      setAttachmentFile(null);
      await refreshCompetitionData();
      setOpsNotice({ tone: "success", message: "Attachment upload completed." });
    } catch (error) {
      setPageError(error instanceof Error ? error.message : "Failed to upload attachment.");
      setOpsNotice({ tone: "error", message: error instanceof Error ? error.message : "Failed to upload attachment." });
    } finally {
      setBusyAction(null);
    }
  }

  async function handleAttachmentDownload(attachmentId: number) {
    if (selectedCompetitionId == null || selectedChallenge == null) return;
    setBusyAction(`attachment-download-${attachmentId}`);
    try {
      const ticket = await api<AttachmentDownloadTicketResponse>(
        `/competitions/${selectedCompetitionId}/challenges/${selectedChallenge.id}/attachments/${attachmentId}/download-ticket`,
      );
      window.open(ticket.downloadUrl, "_blank", "noopener,noreferrer");
    } catch (error) {
      setPageError(error instanceof Error ? error.message : "Failed to prepare attachment download.");
    } finally {
      setBusyAction(null);
    }
  }

  function statusTone(status: string) {
    switch (status) {
      case "RUNNING":
      case "OPEN":
      case "READY":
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

  function competitionStatusLabel(status: string) {
    switch (status) {
      case "READY":
        return "Ready";
      case "RUNNING":
        return "Running";
      case "FROZEN":
        return "Frozen";
      case "FINISHED":
        return "Finished";
      default:
        return status || "-";
    }
  }

  function challengeStatusLabel(status: string) {
    switch (status) {
      case "DRAFT":
        return "Draft";
      case "OPEN":
        return "Open";
      case "CLOSED":
        return "Closed";
      default:
        return status || "-";
    }
  }

  function roleLabel(roleValue: string | null | undefined) {
    switch (roleValue) {
      case "USER":
        return "Player";
      case "AUTHOR":
        return "Author";
      case "OPERATOR":
        return "Operator";
      case "ADMIN":
        return "Admin";
      default:
        return roleValue ?? "-";
    }
  }

  function scoreVisibilityLabel(value: string | null | undefined) {
    switch (value) {
      case "PUBLIC":
        return "Public";
      case "PRIVATE":
        return "Private";
      case "FROZEN":
        return "Frozen";
      default:
        return value ?? "-";
    }
  }

  function teamStatusLabel(value: string | null | undefined) {
    switch (value) {
      case "ACTIVE":
        return "Active";
      case "DISABLED":
        return "Disabled";
      case "PENDING":
        return "Pending";
      default:
        return value ?? "team status pending";
    }
  }

  function importJobStatusLabel(value: string) {
    switch (value) {
      case "STAGED":
        return "Staged";
      case "APPLIED":
        return "Applied";
      case "FAILED":
        return "Failed";
      default:
        return value;
    }
  }

  function eventStreamLabel(state: EventStreamState) {
    switch (state) {
      case "live":
        return "Live";
      case "retrying":
        return "Retrying";
      case "connecting":
        return "Connecting";
      default:
        return "Competition Pending";
    }
  }

  function formatDateTime(value: string | null) {
    return value ? new Date(value).toLocaleString() : "n/a";
  }

  function formatDuration(ms: number) {
    if (ms <= 0) return "00:00:00";
    const totalSeconds = Math.floor(ms / 1000);
    const hours = Math.floor(totalSeconds / 3600);
    const minutes = Math.floor((totalSeconds % 3600) / 60);
    const seconds = totalSeconds % 60;
    return [hours, minutes, seconds].map((value) => String(value).padStart(2, "0")).join(":");
  }

  function parseTimestamp(value: string | null) {
    if (value == null) return null;
    const parsed = new Date(value).getTime();
    return Number.isNaN(parsed) ? null : parsed;
  }

  function buildCompetitionClock(competition: Competition | null, now: number) {
    if (competition == null) {
      return {
        headline: "Arena Pending",
        detail: "Select a competition to activate the game clock and stage transitions.",
        nextLabel: "Competition Required",
        nextTime: "n/a",
        statusLabel: "Pending",
        phaseSummary: "No arena is currently selected.",
        progressPercent: 0,
        progressLabel: "Progress 0%",
        tone: "clock-idle",
      };
    }

    const startAt = parseTimestamp(competition.startsAt);
    const freezeAt = parseTimestamp(competition.freezesAt);
    const endAt = parseTimestamp(competition.endsAt);
    const stagePoints = [startAt, freezeAt, endAt].filter((value): value is number => value != null);
    const firstPoint = stagePoints[0] ?? now;
    const lastPoint = stagePoints[stagePoints.length - 1] ?? now;
    const overallWindow = Math.max(lastPoint - firstPoint, 1);
    const elapsedWindow = Math.min(Math.max(now - firstPoint, 0), overallWindow);
    const progressPercent = Math.round((elapsedWindow / overallWindow) * 100);

    if (startAt != null && now < startAt) {
      return {
        headline: formatDuration(startAt - now),
        detail: "Pre-start briefing window. Finalize teams, announcements, and early opening routes.",
        nextLabel: "Ready Opens",
        nextTime: formatDateTime(competition.startsAt),
        statusLabel: competitionStatusLabel(competition.status),
        phaseSummary: "waiting for arena entry",
        progressPercent,
        progressLabel: `Starts in ${formatDuration(startAt - now)}`,
        tone: "clock-ready",
      };
    }

    if (freezeAt != null && now < freezeAt) {
      return {
        headline: formatDuration(freezeAt - now),
        detail: "Public scoring window with live score updates.",
        nextLabel: "Freeze Starts",
        nextTime: formatDateTime(competition.freezesAt),
        statusLabel: competitionStatusLabel(competition.status),
        phaseSummary: "public scoring window",
        progressPercent,
        progressLabel: `Overall progress ${progressPercent}%`,
        tone: "clock-live",
      };
    }

    if (endAt != null && now < endAt) {
      return {
        headline: formatDuration(endAt - now),
        detail: "Freeze window. Player leaderboard does not include hidden scores.",
        nextLabel: "Finish",
        nextTime: formatDateTime(competition.endsAt),
        statusLabel: competitionStatusLabel(competition.status),
        phaseSummary: "score freeze window",
        progressPercent,
        progressLabel: `Ends in ${formatDuration(endAt - now)}`,
        tone: "clock-freeze",
      };
    }

    return {
      headline: "00:00:00",
      detail: "Competition finished. Review operations records and final standings.",
      nextLabel: "Finished",
      nextTime: formatDateTime(competition.endsAt),
      statusLabel: competitionStatusLabel(competition.status),
      phaseSummary: "archive stage",
      progressPercent: 100,
      progressLabel: "Overall progress 100%",
      tone: "clock-finished",
    };
  }

  function buildOpsActionQueue(
    overview: CompetitionOverview | null,
    canOperate: boolean,
    canManage: boolean,
    canAdjust: boolean,
  ) {
    if (overview == null) {
      return [
        { label: "Ops Queue", headline: "Overview Pending", detail: "Select a competition to calculate the immediate response queue.", tone: "ops-action-idle" },
      ];
    }

    const items: Array<{ label: string; headline: string; detail: string; tone: string }> = [];

    if (canOperate) {
      if (overview.competition.status === "READY") {
        items.push({
          label: "Immediate Control",
          headline: "Final Checks Before Start",
          detail: "Reconfirm teams, challenges, and announcement timing before the next transition.",
          tone: "ops-action-hot",
        });
      } else if (overview.competition.status === "RUNNING") {
        items.push({
          label: "Live Watch",
          headline: "Monitor Active Events",
          detail: `Latest submission ${formatDateTime(overview.activity.lastSubmissionAt)} · announcements ${overview.activity.announcements}`,
          tone: "ops-action-live",
        });
      } else if (overview.competition.status === "FROZEN") {
        items.push({
          label: "Freeze Ops",
          headline: "Score Freeze Window",
          detail: "Manage announcements and judging carefully around the gap between public and internal scores.",
          tone: "ops-action-watch",
        });
      }
    }

    if (canManage) {
      if (overview.challenges.draft > 0) {
        items.push({
          label: "Challenge Ops",
          headline: `Review ${overview.challenges.draft} Drafts`,
          detail: "Recheck flags, hints, and attachment metadata before opening them.",
          tone: "ops-action-watch",
        });
      } else {
        items.push({
          label: "Challenge Ops",
          headline: "Open Set Stable",
          detail: `open ${overview.challenges.open} · closed ${overview.challenges.closed}`,
          tone: "ops-action-idle",
        });
      }
    }

    if (canAdjust) {
      const hasIncorrectPressure = overview.activity.incorrectSubmissions > overview.activity.correctSubmissions * 2
        && overview.activity.incorrectSubmissions >= 4;
      items.push({
        label: "Judging Pressure",
        headline: hasIncorrectPressure ? "High Incorrect Pressure" : "Judging Flow Stable",
        detail: `correct ${overview.activity.correctSubmissions} · incorrect ${overview.activity.incorrectSubmissions}`,
        tone: hasIncorrectPressure ? "ops-action-hot" : "ops-action-idle",
      });
    }

    return items.slice(0, 3);
  }

  function eventPulseToneForType(eventType: string): EventPulseTone {
    switch (eventType as CompetitionEventType) {
      case "announcement.created":
        return "announcement";
      case "score.adjusted":
      case "submission.correct":
        return "score";
      default:
        return "system";
    }
  }

  function describeCompetitionEvent(eventType: string, payloadText: string) {
    let payload: Record<string, unknown> | null = null;
    try {
      payload = JSON.parse(payloadText) as Record<string, unknown>;
    } catch {
      payload = null;
    }

    switch (eventType as CompetitionEventType) {
      case "announcement.created":
        return `Announcement Updated: ${stringValue(payload?.title) ?? "new announcement"}`;
      case "competition.created":
        return `Competition Created: ${stringValue(payload?.title) ?? "new competition"}`;
      case "competition.transitioned":
        return `State Changed: ${stringValue(payload?.targetStatus) ?? "updated"}`;
      case "resync-required":
        return "Event Gap Detected: Full Resync";
      case "score.adjusted":
        return `Score Adjusted: ${stringValue(payload?.teamName) ?? "team"} ${numberValue(payload?.points) ?? 0} pts`;
      case "submission.correct":
        return `Correct Submission: ${stringValue(payload?.teamName) ?? "team"} · ${stringValue(payload?.challengeTitle) ?? "challenge"} +${numberValue(payload?.awardedScore) ?? 0} pts`;
      default:
        return "Competition Event Received";
    }
  }

  function stringValue(value: unknown) {
    return typeof value === "string" ? value : null;
  }

  function numberValue(value: unknown) {
    return typeof value === "number" ? value : null;
  }

  function parseImportBundle(bundleText: string) {
    if (!bundleText.trim()) return null;
    try {
      return JSON.parse(bundleText) as CompetitionExportBundle;
    } catch {
      return null;
    }
  }

  function updateHintDraft(index: number, key: keyof HintDraft, value: string) {
    setChallengeForm((current) => ({
      ...current,
      hints: current.hints.map((hint, hintIndex) => (hintIndex === index ? { ...hint, [key]: value } : hint)),
    }));
  }

  function addHintDraft() {
    setChallengeForm((current) => ({
      ...current,
      hints: [...current.hints, { title: "", bodyMarkdown: "", cost: "10" }],
    }));
  }

  function removeHintDraft(index: number) {
    setChallengeForm((current) => ({
      ...current,
      hints: current.hints.filter((_, hintIndex) => hintIndex !== index),
    }));
  }

  function focusOpsPanel(ref: { current: HTMLElement | null }) {
    ref.current?.scrollIntoView({ behavior: "smooth", block: "start" });
  }

  function focusArenaSection(sectionId: string) {
    document.getElementById(sectionId)?.scrollIntoView({ behavior: "smooth", block: "start" });
  }

  function toggleArenaModule(moduleKey: ArenaModuleKey) {
    setArenaModules((current) => ({ ...current, [moduleKey]: !current[moduleKey] }));
  }

  function navigatePublicPage(page: PublicPage) {
    navigate(page === "main" ? "/" : `/?page=${page}`);
  }

  function navigateAppPage(page: LoggedInPage) {
    navigate(page === "game" ? "/" : `/?p=${page}`);
  }

  function updateRegistrationMember(index: number, key: "name" | "email", value: string) {
    setRegistrationDraft((current) => ({
      ...current,
      members: current.members.map((member, memberIndex) => (memberIndex === index ? { ...member, [key]: value } : member)),
    }));
  }

  if (user == null) {
    return (
      <main className="guest-landing-shell">
        <section className="guest-landing-frame">
          <nav className="fb-navigation fb-main-nav guest-landing-nav" aria-label="guest navigation">
            <ul className="nav-left">
              <li>
                <button type="button" className={`guest-nav-link ${publicPage === "countdown" ? "active" : ""}`} onClick={() => navigatePublicPage("countdown")}>PLAY CTF</button>
              </li>
              <li aria-hidden="true" />
              <li>
                <button type="button" className={`guest-nav-link ${publicPage === "rules" ? "active" : ""}`} onClick={() => navigatePublicPage("rules")}>RULES</button>
              </li>
            </ul>
            <div className="branding guest-branding">
              <button type="button" className="branding-rules guest-branding-button" onClick={() => navigatePublicPage("main")}>
                POWERED BY FACEBOOK
              </button>
            </div>
            <ul className="nav-right">
              <li>
                <button type="button" className={`guest-nav-link ${publicPage === "registration" ? "active" : ""}`} onClick={() => navigatePublicPage("registration")}>REGISTRATION</button>
              </li>
              <li aria-hidden="true" />
              <li>
                <button type="button" className={`guest-nav-link ${publicPage === "login" ? "active" : ""}`} onClick={() => navigatePublicPage("login")}>LOGIN</button>
              </li>
            </ul>
          </nav>

          {publicPage === "main" ? (
            <section className="guest-landing-hero fb-row-container full-height fb-scroll">
              <main className="fb-main page--landing row-fluid no-shrink center-vertically fb-img-glitch guest-public-main">
                <div className="fb-container fb-centered-main guest-public-center">
                  <div className="guest-world-map" aria-hidden="true" />
                  <div className="guest-hero-copy">
                    <h1 className="public-glitch-title guest-hero-title">CONQUER THE WORLD</h1>
                    <button type="button" className="guest-play-button" onClick={() => navigatePublicPage("countdown")}>PLAY</button>
                  </div>
                </div>
              </main>
            </section>
          ) : null}

          {publicPage === "countdown" ? (
            <section className="public-page-shell public-page-centered guest-public-page">
              <main className="public-page-main public-page-status page--game-status guest-public-main">
                <div className="public-page-copy fb-centered-main guest-public-center">
                  <h3 className="title-lead">UPCOMING GAME</h3>
                  <h1 className="public-glitch-title">{publicCountdown.headline}</h1>
                  <ul className="public-countdown upcoming-game-countdown">
                    <li><span className="count-number">{publicCountdown.parts[0]}</span>DAYS</li>
                    <li><span className="count-number">{publicCountdown.parts[1]}</span>HOURS</li>
                    <li><span className="count-number">{publicCountdown.parts[2]}</span>MINUTES</li>
                    <li><span className="count-number">{publicCountdown.parts[3]}</span>SECONDS</li>
                  </ul>
                  <form className="fb-form inner-container public-countdown-form">
                    <p>Get ready for the CTF to start and register your team now!</p>
                    <div className="form-el--actions public-actions">
                      <button type="button" className="guest-play-button" onClick={() => navigatePublicPage("registration")}>REGISTER TEAM</button>
                      <button type="button" className="guest-play-button" onClick={() => navigatePublicPage("login")}>LOGIN</button>
                    </div>
                  </form>
                </div>
              </main>
            </section>
          ) : null}

          {publicPage === "rules" ? (
            <section className="public-page-shell guest-public-page">
              <main className="public-page-main public-rules-page page--rules">
                <header className="public-section-header fb-container">
                  <h1 className="public-glitch-title">OFFICIAL CTF RULES</h1>
                  <p className="inner-container public-typed-text">Following actions are prohibited, unless explicitly told otherwise by event Admins.</p>
                </header>
                <div className="fb-rules">
                  {PUBLIC_RULES.map(([label, title, body]) => (
                    <section key={label} className="public-rule-section">
                      <header className="rule-section-header">
                        <h3>{label}</h3>
                        <h6>{title}</h6>
                      </header>
                      <div className="rule-main">
                        <p>{body}</p>
                        <p />
                      </div>
                    </section>
                  ))}
                </div>
              </main>
            </section>
          ) : null}

          {publicPage === "login" ? (
            <section className="public-page-shell guest-public-page">
              <main className="public-page-main public-form-page page--login">
                <header className="public-section-header fb-container">
                  <h1 className="public-glitch-title">TEAM LOGIN</h1>
                  <p className="inner-container public-typed-text">Please login here with username and password. If you have not registered, you may do so by clicking Sign Up below.</p>
                </header>
                <div className="fb-registration public-login-box">
                  <form className="fb-form" onSubmit={handleLogin} data-testid="login-form">
                    <fieldset className="form-set fb-container container--small">
                      <div className="form-el el--text">
                        <label>Team Name</label>
                        <input data-testid="login-username" name="team_name" autoComplete="off" value={loginUsername} onChange={(e) => setLoginUsername(e.target.value)} />
                      </div>
                      <div className="form-el el--text">
                        <label>Password</label>
                        <input data-testid="login-password" name="password" autoComplete="off" type="password" value={loginPassword} onChange={(e) => setLoginPassword(e.target.value)} />
                      </div>
                    </fieldset>
                    <div className="form-el--actions fb-container container--small public-actions public-actions-centered">
                      <button data-testid="login-submit" type="submit" className="guest-play-button" disabled={busyAction === "login"}>{busyAction === "login" ? "LOGGING IN" : "LOGIN"}</button>
                    </div>
                    <div className="form-el--footer public-form-footer">
                      <button type="button" className="public-secondary-cta" onClick={() => navigatePublicPage("registration")}>SIGN UP</button>
                    </div>
                    {authError ? <p className="notice error">{authError}</p> : null}
                  </form>
                </div>
              </main>
            </section>
          ) : null}

          {publicPage === "registration" ? (
            <section className="public-page-shell guest-public-page">
              <main className="public-page-main public-form-page page--registration">
                <header className="public-section-header fb-container">
                  <h1 className="public-glitch-title">TEAM REGISTRATION</h1>
                  <p className="inner-container public-typed-text">Register to play Capture The Flag with the fields below. Once backend onboarding is fully wired, this screen will create the team session directly like the original FBCTF flow.</p>
                </header>
                <div className="fb-registration public-registration-box">
                  <form className="fb-form">
                    <fieldset className="form-set multiple-registration-list public-member-list">
                      {registrationDraft.members.map((member, index) => (
                        <div key={`member-${index}`} className="public-member-row fb-container container--small">
                          <div className="form-el el--text registration-name">
                            <label>Name</label>
                            <input name={`registration_name_${index}`} autoComplete="off" value={member.name} onChange={(e) => updateRegistrationMember(index, "name", e.target.value)} />
                          </div>
                          <div className="form-el el--text registration-email">
                            <label>Email</label>
                            <input name={`registration_email_${index}`} autoComplete="off" type="email" value={member.email} onChange={(e) => updateRegistrationMember(index, "email", e.target.value)} />
                          </div>
                        </div>
                      ))}
                    </fieldset>
                    <fieldset className="form-set fb-container container--small public-registration-fields">
                      <div className="form-el el--text">
                        <label>Team Name</label>
                        <input name="team_name" autoComplete="off" value={registrationDraft.teamName} onChange={(e) => setRegistrationDraft((current) => ({ ...current, teamName: e.target.value }))} />
                      </div>
                      <div className="form-el el--text">
                        <label>Password</label>
                        <input name="password" autoComplete="off" type="password" value={registrationDraft.password} onChange={(e) => setRegistrationDraft((current) => ({ ...current, password: e.target.value }))} />
                      </div>
                      <div className="form-el el--text">
                        <label>Token</label>
                        <input name="token" autoComplete="off" value={registrationDraft.token} onChange={(e) => setRegistrationDraft((current) => ({ ...current, token: e.target.value }))} />
                      </div>
                    </fieldset>
                    <div className="fb-choose-emblem">
                      <h6>Choose an Emblem</h6>
                      <h6><a href="#" onClick={(event) => event.preventDefault()}>or upload your own</a></h6>
                      <div className="emblem-carousel">
                        <div className="slides">
                          <ul className="registration-emblem-grid">
                            {REGISTRATION_EMBLEMS.map((emblem) => (
                              <li key={emblem}>
                                <button
                                  type="button"
                                  className={`registration-emblem-button ${selectedRegistrationEmblem === emblem ? "active" : ""}`}
                                  onClick={() => setSelectedRegistrationEmblem(emblem)}
                                >
                                  <span className={`team-badge-mark ${selectedRegistrationEmblem === emblem ? "active" : ""}`}>{emblem}</span>
                                </button>
                              </li>
                            ))}
                          </ul>
                        </div>
                      </div>
                    </div>
                    <div className="form-el--actions fb-container container--small public-actions public-actions-centered">
                      <button type="button" className="guest-play-button">REGISTER</button>
                    </div>
                    <div className="form-el--footer public-form-footer">
                      <button type="button" className="public-secondary-cta" onClick={() => navigatePublicPage("login")}>LOGIN</button>
                    </div>
                    <p className="form-note public-form-note">Current backend onboarding still creates playable teams after login inside the arena. This page is being ported to the original FBCTF registration structure first.</p>
                  </form>
                </div>
              </main>
            </section>
          ) : null}

          {loading ? <div className="loading-curtain">Loading session and competition workspace...</div> : null}
        </section>
      </main>
    );
  }

  if (appPage === "viewmode") {
    return (
      <main className="app-shell fbctf-port-shell viewmode-shell">
        <section className="fb-gameboard gameboard--viewmode">
          <div className="gameboard-header">
            <nav className="fb-navigation fb-gameboard-nav" aria-label="viewmode navigation">
              <div className="branding">
                <button type="button" className="branding-rules gameboard-branding-button" onClick={() => navigateAppPage("game")}>
                  POWERED BY FACEBOOK
                </button>
              </div>
            </nav>
          </div>
          <div className="fb-map viewmode-map-surface" />
          <section className="fb-module-container container--row viewmode-row">
            <aside className="panel fb-module fb-module-leaderboard module--outer-left module-open">
              <div className="panel-head"><h2>Leaderboard</h2><span>{expandedLeaderboard.length} teams</span></div>
              <div className="module-body">
                <div className="module-content module-scrollable leaderboard-viewmode">
                  <ul className="leaderboard-module-list">
                    {expandedLeaderboard.map((entry) => (
                      <li key={`viewer-leader-${entry.teamId}`} className="fb-user-card">
                        <div className="user-avatar">
                          <span className={`team-badge-mark ${entry.teamId === selectedTeamId ? "active" : ""}`}>{entry.teamName.slice(0, 2).toUpperCase()}</span>
                        </div>
                        <div className="player-info">
                          <h6>{entry.teamName}</h6>
                          <span className="player-rank">Rank {entry.rank}</span>
                          <br />
                          <span className="player-score">{entry.totalScore} pts</span>
                        </div>
                      </li>
                    ))}
                  </ul>
                </div>
              </div>
            </aside>

            <aside className="panel fb-module fb-module-announcements module--inner-right activity-viewmode module-open">
              <div className="panel-head"><h2>Activity</h2><span>{liveEventCards.length + briefingCards.length} items</span></div>
              <div className="module-body">
                <div className="module-content">
                  <div className="fb-section-border">
                    <div className="module-scrollable">
                      <ul className="activity-stream announcements-list">
                        {liveEventCards.map((item, index) => (
                          <li key={`viewer-activity-live-${index}`} className="opponent-team">
                            [{new Date(item.receivedAt).toLocaleTimeString()}]
                            <span className="opponent-name">{item.label}</span>
                          </li>
                        ))}
                        {briefingCards.map((item) => (
                          <li key={`viewer-activity-briefing-${item.id}`} className="opponent-team">
                            [{new Date(item.createdAt).toLocaleTimeString()}]
                            <span className="announcement-highlight">{item.title}</span>
                          </li>
                        ))}
                      </ul>
                    </div>
                  </div>
                </div>
              </div>
            </aside>

            <aside className="panel fb-module fb-module-clock module--outer-right module-open">
              <div className="panel-head"><h2>Game Clock</h2><span>{competitionClock.progressLabel}</span></div>
              <div className="module-body">
                <div className="module-content module-scrollable">
                  <div className="game-clock fb-numbers">
                    <span className="clock-hours">{competitionClock.headline}</span>
                  </div>
                  <div className="game-progress fb-progress-bar">
                    <span className="label label--left">[Start]</span>
                    <span className="label label--right">[End]</span>
                    <div className="indicator game-progress-indicator">
                      {gameClockSegments.map((active, index) => (
                        <span key={`viewer-clock-segment-${index}`} className={`indicator-cell ${active ? "active" : ""}`} />
                      ))}
                    </div>
                  </div>
                  <div className="clock-meta-grid">
                    <article><span>Next Transition</span><strong>{competitionClock.nextLabel}</strong><small>{competitionClock.nextTime}</small></article>
                    <article><span>Status</span><strong>{competitionClock.statusLabel}</strong><small>{competitionClock.phaseSummary}</small></article>
                  </div>
                </div>
              </div>
            </aside>
          </section>
        </section>

        {overlayView ? (
          <div className="fb-overlay-backdrop fb-modal-wrapper visible modal--popup" role="presentation" onClick={() => setOverlayView(null)}>
            <section
              className={`fb-overlay-panel fb-modal-content fb-overlay-${overlayView}`}
              role="dialog"
              aria-modal="true"
              aria-label={overlayView}
              onClick={(event) => event.stopPropagation()}
            >
              <div className="fb-overlay-head modal-title">
                <div>
                  <span className="eyebrow">FBCTF OVERLAY</span>
                  <h2>{overlayView === "scoreboard" ? "Scoreboard" : overlayView === "account" ? "Account" : "Rules"}</h2>
                </div>
                <button type="button" className="overlay-close" onClick={() => setOverlayView(null)}>Close</button>
              </div>
              <div className="fb-overlay-body">
                <div className="overlay-scoreboard-list">
                  {expandedLeaderboard.map((entry) => (
                    <button
                      key={`overlay-viewmode-${entry.teamId}`}
                      type="button"
                      className={`overlay-scoreboard-row ${entry.teamId === selectedTeamId ? "active" : ""}`}
                      onClick={() => setSelectedTeamId(entry.teamId)}
                    >
                      <strong>#{entry.rank}</strong>
                      <span>{entry.teamName}</span>
                      <em>{entry.totalScore} pts</em>
                    </button>
                  ))}
                </div>
              </div>
            </section>
          </div>
        ) : null}
      </main>
    );
  }

  return (
    <main className={`app-shell fbctf-port-shell ${isAdminPage ? "admin-page-shell" : ""}`}>
      {isAdminPage ? (
      <section className="masthead">
        <div className="masthead-nav-stack masthead-nav-left" aria-label="arena navigation">
          <nav className="masthead-nav">
            <button type="button" className="masthead-link active" onClick={() => focusArenaSection("arena-registry")}>Navigation</button>
          </nav>
          <div className="masthead-subnav">
            <button type="button" className="masthead-subnav-link" onClick={() => navigateAppPage("viewmode")}>View Mode</button>
            <button type="button" className="masthead-subnav-link" onClick={() => focusArenaSection("arena-feed")}>Tutorial</button>
            <button type="button" className="masthead-subnav-link" onClick={() => setOverlayView("account")}>Account</button>
            {hasStaffWorkspace ? <button type="button" className="masthead-subnav-link" onClick={() => navigateAppPage("admin")}>Admin</button> : null}
            <button type="button" className="masthead-subnav-link" onClick={() => setOverlayView("rules")}>Rules</button>
          </div>
        </div>
        <div className="masthead-brand">
          <p className="eyebrow">{isAdminPage ? "POWERED BY FACEBOOK // GAME ADMIN" : "POWERED BY FACEBOOK"}</p>
          <h1>{isAdminPage ? "FlagGrid Admin" : "FlagGrid"}</h1>
          <p className="lede">
            {isAdminPage
              ? "Admin controls are separated into their own page state to match the original FBCTF flow."
              : "Gameboard, challenges, leaderboard, and operations are being ported toward the original FBCTF layout and rhythm."}
          </p>
          <div className="brand-status">
            <span>{competition?.title ?? "Arena Pending"}</span>
            <strong>{selectedTeam?.name ?? "No Team Selected"}</strong>
            <small className={`stream-badge stream-${eventStreamState}`}>{eventStreamLabel(eventStreamState)}</small>
          </div>
        </div>
        <div className="masthead-nav-stack masthead-nav-right" aria-label="ops navigation">
          <nav className="masthead-nav">
            <button type="button" className="masthead-link" onClick={() => setOverlayView("scoreboard")}>Scoreboard</button>
          </nav>
          <div className="masthead-subnav masthead-subnav-right">
            <button type="button" className="masthead-subnav-link" onClick={() => focusArenaSection("arena-intel")}>Intel</button>
            <button type="button" className="masthead-subnav-link" onClick={() => hasStaffWorkspace ? navigateAppPage("admin") : setOverlayView("account")}>Ops Console</button>
            <span className="masthead-identity">
              <strong>{user?.username ?? "guest"}</strong>
              <small>{user ? roleLabel(user.role) : "login required"}</small>
              <button type="button" className="masthead-mini-action" onClick={() => setOverlayView("account")}>Profile</button>
            </span>
          </div>
        </div>
      </section>
      ) : (
      <section className="fb-gameboard-top-shell">
        <div className="gameboard-header">
          <nav className="fb-navigation fb-gameboard-nav" aria-label="arena navigation">
            <ul className="nav-left">
              <li>
                <button type="button" className="fb-nav-button active" onClick={() => focusArenaSection("arena-registry")}>Navigation</button>
                <ul className="subnav">
                  <li><button type="button" className="fb-subnav-button" onClick={() => navigateAppPage("viewmode")}>View Mode</button></li>
                  <li><button type="button" className="fb-subnav-button" onClick={() => focusArenaSection("arena-feed")}>Tutorial</button></li>
                  <li><button type="button" className="fb-subnav-button" onClick={() => setOverlayView("account")}>Account</button></li>
                  {hasStaffWorkspace ? <li><button type="button" className="fb-subnav-button" onClick={() => navigateAppPage("admin")}>Admin</button></li> : null}
                  <li><button type="button" className="fb-subnav-button" onClick={() => setOverlayView("rules")}>Rules</button></li>
                </ul>
              </li>
            </ul>
            <div className="branding">
              <button type="button" className="branding-rules gameboard-branding-button" onClick={() => navigateAppPage("game")}>
                POWERED BY FACEBOOK
              </button>
            </div>
            <ul className="nav-right">
              <li>
                <button type="button" className="fb-nav-button" onClick={() => setOverlayView("scoreboard")}>Scoreboard</button>
              </li>
            </ul>
          </nav>
          <div className="radio-tabs fb-map-select gameboard-map-select">
            <button type="button" className={`click-effect ${selectedTeam ? "active" : ""}`}><span className="your-name">You</span></button>
            <button type="button" className="click-effect"><span className="opponent-name">Others</span></button>
            <button type="button" className="click-effect active"><span>All</span></button>
          </div>
        </div>
      </section>
      )}
      {isAdminPage ? (
        <section className="admin-nav-shell" aria-label="admin navigation">
          <div className="admin-nav-header">
            <h2>Game Admin</h2>
          </div>
          <nav className="admin-nav-links">
            <button type="button" className="admin-nav-link" onClick={() => focusArenaSection("admin-configuration")}>Configuration</button>
            <button type="button" className="admin-nav-link" onClick={() => focusArenaSection("admin-controls")}>Controls</button>
            <button type="button" className="admin-nav-link" onClick={() => focusArenaSection("admin-announcements")}>Announcements</button>
            <button type="button" className="admin-nav-link" onClick={() => focusArenaSection("admin-levels-quiz")}>Levels: Quiz</button>
            <button type="button" className="admin-nav-link" onClick={() => focusArenaSection("admin-levels-flags")}>Levels: Flags</button>
            <button type="button" className="admin-nav-link" onClick={() => focusArenaSection("admin-bases")}>Bases</button>
            <button type="button" className="admin-nav-link" onClick={() => focusArenaSection("admin-levels-categories")}>Levels: Categories</button>
            <button type="button" className="admin-nav-link" onClick={() => focusArenaSection("admin-countries")}>Levels: Countries</button>
            <button type="button" className="admin-nav-link" onClick={() => focusArenaSection("admin-teams-manage")}>Teams</button>
            <button type="button" className="admin-nav-link" onClick={() => focusArenaSection("admin-teams-logos")}>Teams: Logos</button>
            <button type="button" className="admin-nav-link" onClick={() => focusArenaSection("admin-teams-sessions")}>Teams: Sessions</button>
            <button type="button" className="admin-nav-link" onClick={() => focusArenaSection("admin-logs")}>Game Logs</button>
          </nav>
          <div className="admin-nav-controls">
            <span className="admin-nav-status">
              <small>Competition</small>
              <strong>{competitionStatusLabel(competition?.status ?? "")}</strong>
            </span>
            <span className="admin-nav-status">
              <small>Stream</small>
              <strong>{eventStreamLabel(eventStreamState)}</strong>
            </span>
          </div>
          <div className="admin-nav-footer">
            <button type="button" className="admin-nav-link" onClick={() => navigateAppPage("game")}>Gameboard</button>
            <button type="button" className="admin-nav-link" onClick={handleLogout}>Logout</button>
            <span className="admin-nav-spacer" aria-hidden="true" />
            <span className="admin-nav-brand">Powered By Facebook</span>
          </div>
        </section>
      ) : null}
      {isAdminPage ? (
        <section className="admin-subnav-shell" aria-label="admin subsections">
          <button type="button" className="admin-subnav-link" onClick={() => focusArenaSection("admin-scoreboard")}>Scoreboard</button>
          <button type="button" className="admin-subnav-link" onClick={() => focusArenaSection("admin-import-export")}>Import / Export</button>
          <button type="button" className="admin-subnav-link" onClick={() => focusArenaSection("admin-announcements")}>Announcements</button>
          <button type="button" className="admin-subnav-link" onClick={() => focusArenaSection("admin-controls")}>Controls</button>
          <button type="button" className="admin-subnav-link" onClick={() => focusArenaSection("admin-logs")}>Logs</button>
        </section>
      ) : null}

      <section className={`workspace ${isAdminPage ? "workspace-admin-page" : hasStaffWorkspace ? "workspace-admin" : ""}`}>
        <aside className="rail">
          <section className="panel">
            <div className="panel-head"><h2>Session Link</h2></div>
            <div className="entry-hero">
              <article>
                <span>Session</span>
                <strong>{user?.username ?? "guest"}</strong>
                <small>{user ? roleLabel(user.role) : "write access after login"}</small>
              </article>
              <article>
                <span>Realtime</span>
                <strong>{eventStreamLabel(eventStreamState)}</strong>
                <small>{selectedCompetitionId ? `arena #${selectedCompetitionId}` : "competition pending"}</small>
              </article>
            </div>
            <form className="stack-form" onSubmit={handleLogin} data-testid="login-form">
              <label><span>Username</span><input data-testid="login-username" value={loginUsername} onChange={(e) => setLoginUsername(e.target.value)} /></label>
              <label><span>Password</span><input data-testid="login-password" type="password" value={loginPassword} onChange={(e) => setLoginPassword(e.target.value)} /></label>
              <button data-testid="login-submit" type="submit" disabled={busyAction === "login"}>{busyAction === "login" ? "Logging In..." : "Start Session"}</button>
              {authError ? <p className="notice error">{authError}</p> : null}
            </form>
          </section>

          <section className="panel">
            <div className="panel-head"><h2>Arena</h2><span>{competitions.length} items</span></div>
            <p className="rail-note">Select the competition to enter. Live feed and challenge board sync against the current selection.</p>
            <div className="arena-entry-summary">
              <article>
                <span>Selected Arena</span>
                <strong>{competition?.title ?? "none"}</strong>
                <small>{competition ? `${competition.slug} · ${competition.mode}` : "choose a competition to open the arena"}</small>
              </article>
              <article>
                <span>Status</span>
                <strong className={statusTone(competition?.status ?? "")}>{competitionStatusLabel(competition?.status ?? "")}</strong>
                <small>{competition ? `${openChallengeCount} open challenges` : "challenge pending"}</small>
              </article>
            </div>
            <div className="competition-list" data-testid="competition-list">
              {competitions.map((item) => (
                <button
                  key={item.id}
                  data-testid={`competition-chip-${item.id}`}
                  className={`competition-chip ${item.id === selectedCompetitionId ? "active" : ""}`}
                  onClick={() => setSelectedCompetitionId(item.id)}
                  type="button"
                >
                  <strong>{item.title}</strong>
                  <span>{item.mode}</span>
                  <em className={statusTone(item.status)}>{competitionStatusLabel(item.status)}</em>
                </button>
              ))}
            </div>
          </section>

          <section className="panel">
            <div className="panel-head"><h2>Squad</h2><span>{selectedTeamId ? `selected #${selectedTeamId}` : "none"}</span></div>
            <div className="squad-hero">
              <article>
                <span>Current Squad</span>
                <strong>{selectedTeam?.name ?? "none"}</strong>
                <small>{selectedTeam ? `${selectedTeam.totalScore} pts` : "select a team or create a new one"}</small>
              </article>
              <article>
                <span>Access State</span>
                <strong>{user ? "connected" : "guest"}</strong>
                <small>{selectedCompetitionId ? `arena #${selectedCompetitionId}` : "competition required"}</small>
              </article>
            </div>
            <form className="stack-form compact" onSubmit={handleCreateTeam} data-testid="team-create-form">
              <label><span>New Team Name</span><input data-testid="team-name-input" placeholder="red-team" value={teamName} onChange={(e) => setTeamName(e.target.value)} /></label>
              <button data-testid="team-create-submit" type="submit" disabled={!user || !selectedCompetitionId || busyAction === "create-team"}>
                {busyAction === "create-team" ? "Creating..." : "Create My Team"}
              </button>
            </form>
            <div className="team-list" data-testid="team-list">
              {teams.map((team) => (
                <button key={team.id} data-testid={`team-row-${team.id}`} className={`team-row ${team.id === selectedTeamId ? "active" : ""}`} type="button" onClick={() => setSelectedTeamId(team.id)}>
                  <div className="team-row-main">
                    <strong>{team.name}</strong>
                    <span>{team.totalScore} pts</span>
                  </div>
                  <div className="team-row-meta">
                    <small>{teamStatusLabel(team.status)}</small>
                    <em>{scoreVisibilityLabel(team.scoreVisibility)}</em>
                  </div>
                </button>
              ))}
            </div>
          </section>
        </aside>

        <section className="main-stage fb-gameboard-stage">
          <section className={`panel hero-panel event-pulse-${eventPulseTone}`}>
            <div className="panel-head">
              <h2 data-testid="competition-title">{competition?.title ?? "Select a Competition"}</h2>
              {competition ? <span className={statusTone(competition.status)}>{competitionStatusLabel(competition.status)}</span> : null}
            </div>
            <div className="hero-banner">
              <strong>{competition ? `${competition.slug} // ${competition.mode}` : "No Arena Selected"}</strong>
              <span>
                {selectedTeam
                  ? `${selectedTeam.name} is attached to the current arena.`
                  : "Select a team or create a new one to enter the arena."}
              </span>
            </div>
            <div className="arena-clock-grid">
              <article className={`arena-phase-card arena-phase-card-wide ${competitionClock.tone}`}>
                <span>Game Clock</span>
                <strong>{competitionClock.headline}</strong>
                <small>{competitionClock.detail}</small>
              </article>
              <article className="arena-phase-card">
                <span>Next Transition</span>
                <strong>{competitionClock.nextLabel}</strong>
                <small>{competitionClock.nextTime}</small>
              </article>
              <article className="arena-phase-card">
                <span>Arena Status</span>
                <strong>{competitionClock.statusLabel}</strong>
                <small>{competitionClock.phaseSummary}</small>
              </article>
            </div>
            <div className="hero-metrics">
              <article><span>Mode</span><strong>{competition?.mode ?? "-"}</strong></article>
              <article><span>Open Challenges</span><strong>{openChallengeCount}</strong></article>
              <article><span>Teams</span><strong>{teams.length}</strong></article>
              <article><span>Current Score</span><strong>{selectedTeam?.totalScore ?? "-"}</strong></article>
            </div>
            <div className="hero-statusbar">
              <article><span>Current Session</span><strong>{user ? `${user.username} / ${roleLabel(user.role)}` : "guest"}</strong></article>
              <article><span>Selected Squad</span><strong>{selectedTeam ? selectedTeam.name : "team pending"}</strong></article>
              <article><span>Current Rank</span><strong>{selectedLeaderboardEntry ? `#${selectedLeaderboardEntry.rank}` : "-"}</strong></article>
            </div>
            <div className="gameboard-toggle-strip">
              <button type="button" className={`gameboard-toggle ${selectedTeam ? "active" : ""}`}>You</button>
              <button type="button" className="gameboard-toggle">Others</button>
              <button type="button" className="gameboard-toggle active">All</button>
            </div>
            <div className="arena-ribbon">
              <article className="arena-ribbon-card">
                <span>Arena Timeline</span>
                <div className="timeline-strip">
                  {arenaTimeline.map((item) => (
                    <div key={item.label} className="timeline-node">
                      <strong className={item.tone}>{item.label}</strong>
                      <small>{item.value}</small>
                    </div>
                  ))}
                </div>
              </article>
              <article className="arena-ribbon-card">
                <span>Category Density</span>
                <div className="tag-cloud">
                  {challengeCategorySummary.length > 0 ? (
                    challengeCategorySummary.map(([category, count]) => (
                      <span key={category} className="tag-chip">{category} · {count}</span>
                    ))
                  ) : (
                    <span className="tag-chip">category pending</span>
                  )}
                </div>
              </article>
            </div>
            <div className={`stream-status stream-status-${eventPulseTone}`} aria-live="polite">
              <strong>{eventStreamLabel(eventStreamState)}</strong>
              <span>{lastEventLabel ?? "Workspace refreshes automatically when new events arrive."}</span>
            </div>
            {pageError ? <p className="notice error" data-testid="page-error">{pageError}</p> : null}
            {submissionState ? <p className="notice success" data-testid="submission-state">{submissionState}</p> : null}
          </section>

          <section className="content-grid fb-gameboard-grid">
            <div className="side-stack fb-column fb-column-left fb-module-container container--column column-left">
              <section id="arena-leaderboard" className={`panel board-panel fb-module fb-module-leaderboard ${arenaModules.leaderboard ? "module-open" : "module-closed"}`}>
                <button type="button" className="panel-head panel-head-toggle" onClick={() => toggleArenaModule("leaderboard")}><h2>Leaderboard</h2><span>{leaderboard.length} teams</span></button>
                <div className="module-body">
                <div className="module-viewmode-strip">
                  <button type="button" className={`gameboard-toggle ${leaderboardViewMode === "compact" ? "active" : ""}`} onClick={() => setLeaderboardViewMode("compact")}>Module</button>
                  <button type="button" className={`gameboard-toggle ${leaderboardViewMode === "full" ? "active" : ""}`} onClick={() => setLeaderboardViewMode("full")}>View Mode</button>
                </div>
                {leaderboardViewMode === "compact" ? (
                <div className="module-content module-content-open">
                  <div className="fb-section-border">
                    <div className="module-top player-info">
                      <h5 className="player-name">{selectedTeam?.name ?? "NO TEAM"}</h5>
                      <span className="player-rank">YOUR RANK: {selectedLeaderboardEntry ? selectedLeaderboardEntry.rank : "N/A"}</span>
                      <br />
                      <span className="player-score">YOUR SCORE: {selectedTeam?.totalScore ?? 0} pts</span>
                    </div>
                    <div className="module-scrollable leaderboard-info">
                      <ul className="leaderboard-module-list">
                        {leaderboardModuleEntries.map((entry) => (
                          <li key={`leader-module-${entry.teamId}`} className="fb-user-card">
                            <button type="button" className="fb-user-card-button" onClick={() => setSelectedTeamId(entry.teamId)}>
                              <div className="user-avatar">
                                <span className={`team-badge-mark ${entry.teamId === selectedTeamId ? "active" : ""}`}>#{entry.rank}</span>
                              </div>
                              <div className="player-info">
                                <h6>{entry.teamName}</h6>
                                <span className="player-rank">Rank {entry.rank}</span>
                                <br />
                                <span className="player-score">{entry.totalScore} pts</span>
                              </div>
                            </button>
                          </li>
                        ))}
                      </ul>
                    </div>
                  </div>
                </div>
                ) : (
                  <div className="module-content module-scrollable leaderboard-viewmode">
                    <ul className="leaderboard-module-list">
                      {expandedLeaderboard.map((entry) => (
                        <li key={`leaderboard-viewmode-${entry.teamId}`} className="fb-user-card">
                          <div className="user-avatar">
                            <span className={`team-badge-mark ${entry.teamId === selectedTeamId ? "active" : ""}`}>{entry.teamName.slice(0, 2).toUpperCase()}</span>
                          </div>
                          <div className="player-info">
                            <h6>{entry.teamName}</h6>
                            <span className="player-rank">Rank {entry.rank}</span>
                            <br />
                            <span className="player-score">{entry.totalScore} pts</span>
                          </div>
                        </li>
                      ))}
                    </ul>
                  </div>
                )}
                <div className="leader-impact-strip">
                  {leaderboardImpactCards.map((item) => (
                    <article key={item.label} className={`leader-impact-card ${item.tone}`}>
                      <span>{item.label}</span>
                      <strong>{item.headline}</strong>
                      <small>{item.detail}</small>
                    </article>
                  ))}
                </div>
                <div className="leader-impact-actions">
                  <button
                    type="button"
                    className="ghost-button"
                    disabled={!teamAheadEntry}
                    onClick={() => teamAheadEntry && setSelectedTeamId(teamAheadEntry.teamId)}
                  >
                    {teamAheadEntry ? `Track ${teamAheadEntry.teamName}` : "chase pending"}
                  </button>
                  <button
                    type="button"
                    className="ghost-button"
                    disabled={!selectedChallenge}
                    onClick={() => selectedChallenge && setSelectedChallengeId(selectedChallenge.id)}
                  >
                    {selectedChallenge ? `Keep ${selectedChallenge.title}` : "challenge pending"}
                  </button>
                  <button
                    type="button"
                    className="ghost-button"
                    disabled={!nextChallengeCandidate}
                    onClick={() => nextChallengeCandidate && setSelectedChallengeId(nextChallengeCandidate.id)}
                  >
                    {nextChallengeCandidate ? `Switch ${nextChallengeCandidate.title}` : "no next target"}
                  </button>
                </div>
                <div className="leaderboard-snapshot">
                  {leaderboardWindow.length > 0 ? (
                    leaderboardWindow.map((entry) => {
                      const width = leaderboardMaxScore > 0 ? Math.max((entry.totalScore / leaderboardMaxScore) * 100, 8) : 8;
                      const isSelected = entry.teamId === selectedTeamId;
                      return (
                        <button
                          key={`snapshot-${entry.teamId}`}
                          type="button"
                          className={`leaderboard-snapshot-row ${isSelected ? "active" : ""}`}
                          onClick={() => setSelectedTeamId(entry.teamId)}
                        >
                          <span>#{entry.rank}</span>
                          <strong>{entry.teamName}</strong>
                          <div className="leaderboard-score-rail">
                            <div className="leaderboard-score-fill" style={{ width: `${width}%` }} />
                          </div>
                          <em>{entry.totalScore} pts</em>
                        </button>
                      );
                    })
                  ) : (
                    <p className="empty">leaderboard pending</p>
                  )}
                </div>
                <div className="podium-strip">
                  {podiumEntries.length > 0 ? (
                    podiumEntries.map((entry) => (
                      <button
                        key={`podium-${entry.teamId}`}
                        type="button"
                        className={`podium-card ${entry.teamId === selectedTeamId ? "active" : ""}`}
                        onClick={() => setSelectedTeamId(entry.teamId)}
                      >
                        <span>#{entry.rank}</span>
                        <strong>{entry.teamName}</strong>
                        <small>{entry.totalScore} pts</small>
                      </button>
                    ))
                  ) : (
                    <p className="empty">leaderboard pending</p>
                  )}
                </div>
                <div className="leaderboard" data-testid="leaderboard">
                  {leaderboard.map((entry) => (
                    <button
                      key={entry.teamId}
                      data-testid={`leaderboard-row-${entry.teamId}`}
                      className={`leaderboard-row ${entry.teamId === selectedTeamId ? "active" : ""}`}
                      type="button"
                      onClick={() => setSelectedTeamId(entry.teamId)}
                    >
                      <strong>#{entry.rank}</strong><span>{entry.teamName}</span><em>{entry.totalScore} pts</em>
                    </button>
                  ))}
                </div>
                {lastSubmission ? <div className="last-result"><span>Latest Submission #{lastSubmission.submissionId}</span><strong>{lastSubmission.result}</strong></div> : null}
                </div>
              </section>

              <section id="arena-feed" className={`panel board-panel fb-module fb-module-announcements ${arenaModules.feed ? "module-open" : "module-closed"}`}>
                <button type="button" className="panel-head panel-head-toggle" onClick={() => toggleArenaModule("feed")}><h2>Announcements</h2><span>{announcements.length} items</span></button>
                <div className="module-body">
                <div className="module-viewmode-strip">
                  <button type="button" className={`gameboard-toggle ${activityViewMode === "compact" ? "active" : ""}`} onClick={() => setActivityViewMode("compact")}>Module</button>
                  <button type="button" className={`gameboard-toggle ${activityViewMode === "full" ? "active" : ""}`} onClick={() => setActivityViewMode("full")}>View Mode</button>
                </div>
                <div className={`feed-signal feed-signal-${eventPulseTone}`}>
                  <strong>Latest Briefing</strong>
                  <span>{recentAnnouncements[0] ? recentAnnouncements[0].title : "no announcements yet"}</span>
                </div>
                <div className="feed-lanes">
                  <section className="feed-lane">
                    <div className="feed-lane-head">
                      <h3>Live Telemetry</h3>
                      <span>{liveEvents.length} items</span>
                    </div>
                    <div className="feed-ticker">
                      {liveEventCards.length === 0 ? <p className="empty">waiting for live events</p> : null}
                      {liveEventCards.map((event, index) => (
                        <article key={`live-event-${event.receivedAt}-${index}`} className={`feed-ticker-item feed-ticker-item-${event.tone}`}>
                          <strong>{event.label}</strong>
                          <small>{new Date(event.receivedAt).toLocaleTimeString()}</small>
                          <div className="feed-ticker-actions">
                            <button
                              type="button"
                              className="ghost-button"
                              onClick={() => setSelectedChallengeId((event.relatedChallenge ?? selectedChallenge ?? nextChallengeCandidate)?.id ?? null)}
                              disabled={event.relatedChallenge == null && selectedChallenge == null && nextChallengeCandidate == null}
                            >
                              {event.relatedChallenge
                                ? `Open ${event.relatedChallenge.title}`
                                : nextChallengeCandidate
                                  ? `Recommend ${nextChallengeCandidate.title}`
                                  : "challenge pending"}
                            </button>
                          </div>
                        </article>
                      ))}
                    </div>
                  </section>
                  <section className="feed-lane">
                    <div className="feed-lane-head">
                      <h3>Operations Briefing</h3>
                      <span>{recentAnnouncements.length} items</span>
                    </div>
                    <div className="feed-ticker feed-ticker-briefing">
                      {briefingCards.length === 0 ? <p className="empty">briefing pending</p> : null}
                      {briefingCards.map((announcement) => (
                        <article key={`ticker-${announcement.id}`} className="feed-ticker-item feed-ticker-item-announcement">
                          <strong>{announcement.title}</strong>
                          <small>{new Date(announcement.createdAt).toLocaleString()}</small>
                          <div className="feed-ticker-actions">
                            <button
                              type="button"
                              className="ghost-button"
                              onClick={() => setSelectedChallengeId((announcement.relatedChallenge ?? priorityChallenge?.challenge ?? nextChallengeCandidate)?.id ?? null)}
                              disabled={announcement.relatedChallenge == null && priorityChallenge == null && nextChallengeCandidate == null}
                            >
                              {announcement.relatedChallenge
                                ? `Open ${announcement.relatedChallenge.title}`
                                : priorityChallenge
                                  ? `Review ${priorityChallenge.challenge.title}`
                                  : "challenge pending"}
                            </button>
                          </div>
                        </article>
                      ))}
                    </div>
                  </section>
                </div>
                <div className="announcement-list">
                  {activityViewMode === "compact" ? (
                    <div className="module-content module-content-open">
                      <div className="fb-section-border">
                        <div className="module-scrollable">
                          <ul className="activity-stream announcements-list">
                            {announcements.map((announcement) => (
                              <li key={announcement.id}>
                                [{new Date(announcement.createdAt).toLocaleTimeString()}]
                                <span className="announcement-highlight">
                                  {announcement.title}
                                </span>
                              </li>
                            ))}
                          </ul>
                        </div>
                      </div>
                    </div>
                  ) : (
                    <div className="module-content">
                      <div className="fb-section-border">
                        <div className="module-scrollable">
                          <ul className="activity-stream announcements-list">
                            {liveEventCards.map((item, index) => (
                              <li key={`activity-viewmode-live-${index}`} className="opponent-team">
                                [{new Date(item.receivedAt).toLocaleTimeString()}]
                                <span className="opponent-name">{item.label}</span>
                              </li>
                            ))}
                            {briefingCards.map((item) => (
                              <li key={`activity-viewmode-briefing-${item.id}`} className="opponent-team">
                                [{new Date(item.createdAt).toLocaleTimeString()}]
                                <span className="announcement-highlight">{item.title}</span>
                              </li>
                            ))}
                          </ul>
                        </div>
                      </div>
                    </div>
                  )}
                </div>
                </div>
              </section>
            </div>

            <div className="fb-column fb-column-center fb-module-container">
            <div className={`panel detail-panel fb-module fb-module-board ${arenaModules.detail ? "module-open" : "module-closed"}`}>
              <button type="button" className="panel-head panel-head-toggle" onClick={() => toggleArenaModule("detail")}><h2>{selectedChallenge?.title ?? "Select a Challenge"}</h2>{selectedChallenge ? <span>{selectedChallenge.score} pts</span> : null}</button>
              <div className="module-body">
              {selectedChallenge ? (
                <>
                  <div className="war-map-board">
                    <div className="war-map-stage">
                      <div className="war-map-glow" />
                      {warMapChallenges.map((item) => (
                        <button
                          key={`war-map-${item.challenge.id}`}
                          type="button"
                          className={`war-map-marker ${item.isSelected ? "active" : ""}`}
                          style={{ left: item.slot.left, top: item.slot.top }}
                          onClick={() => setSelectedChallengeId(item.challenge.id)}
                        >
                          <span>{item.focusLabel}</span>
                          <strong>{item.challenge.title}</strong>
                          <small>{item.challenge.score} pts</small>
                        </button>
                      ))}
                    </div>
                    <div className="war-map-legend">
                      <article>
                        <span>Selected Target</span>
                        <strong>{selectedChallenge.title}</strong>
                        <small>{selectedChallenge.category} · {selectedChallenge.score} pts</small>
                      </article>
                      <article>
                        <span>Priority Target</span>
                        <strong>{priorityChallenge?.challenge.title ?? "pending"}</strong>
                        <small>{priorityChallenge ? `${priorityChallenge.focusLabel} · ${priorityChallenge.challenge.score} pts` : "priority calculation pending"}</small>
                      </article>
                      <article>
                        <span>Chase Vector</span>
                        <strong>{projectedSwingLabel}</strong>
                        <small>{projectedRank != null ? `projected #${projectedRank} on solve` : "calculated when team and challenge are selected"}</small>
                      </article>
                    </div>
                  </div>
                  <div className="hero-statusbar detail-statusbar">
                    <article><span>Category</span><strong>{selectedChallenge.category}</strong></article>
                    <article><span>Status</span><strong>{challengeStatusLabel(selectedChallenge.status)}</strong></article>
                    <article><span>Attachments</span><strong>{selectedChallenge.attachments.length}</strong></article>
                  </div>
                  <div className="challenge-command-bar">
                    <article>
                      <span>Hints Unlocked</span>
                      <strong>{unlockedHintCount} / {selectedChallenge.hints.length}</strong>
                    </article>
                    <article>
                      <span>Latest Submission</span>
                      <strong>{lastSubmission ? `${lastSubmission.result} · #${lastSubmission.submissionId}` : "pending"}</strong>
                    </article>
                    <article>
                      <span>Arena Access</span>
                      <strong>{selectedTeam ? "armed" : "team required"}</strong>
                    </article>
                  </div>
                  <div className="tactical-strip">
                    <article className="tactical-card">
                      <span>Attack Priority</span>
                      <strong>{selectedChallengePriority ?? "pending"}</strong>
                      <small>{selectedChallengeTacticalNote}</small>
                    </article>
                    <article className="tactical-card">
                      <span>Access Path</span>
                      <strong>{selectedChallengeAccessLabel}</strong>
                      <small>{selectedChallenge?.attachments.length ?? 0} attachments · {lockedHintCount} locked hints</small>
                    </article>
                    <article className="tactical-card">
                      <span>Score Pressure</span>
                      <strong>{selectedChallengePressure}</strong>
                      <small>
                        {selectedChallenge == null
                          ? "leaderboard pressure pending"
                          : leadingGap != null
                            ? `${leadingGap} pts behind first place`
                            : "leaderboard reference pending"}
                      </small>
                    </article>
                  </div>
                  <div className="selection-context-strip">
                    <article className="selection-context-card">
                      <span>Current Selection</span>
                      <strong>{selectedChallengeRank != null ? `priority #${selectedChallengeRank}` : "pending"}</strong>
                      <small>{selectedChallenge.title} · {selectedChallenge.score} pts · {selectedChallenge.category}</small>
                    </article>
                    <article className="selection-context-card">
                      <span>Next Target</span>
                      <strong>{nextChallengeCandidate ? nextChallengeCandidate.title : "none"}</strong>
                      <small>
                        {nextChallengeCandidate
                          ? `${nextChallengeCandidate.score} pts · ${nextChallengeCandidate.hints.length} hints · ${nextChallengeCandidate.attachments.length} attachments`
                          : "No follow-up target matches the current filters."}
                      </small>
                    </article>
                    <article className="selection-context-card selection-context-impact">
                      <span>Score Impact</span>
                      <strong>{projectedRank != null ? `projected #${projectedRank}` : "calculation pending"}</strong>
                      <small>
                        {projectedTeamScore != null
                          ? `${selectedChallenge.score} pts on solve -> ${projectedTeamScore} pts · ${projectedSwingLabel}`
                          : "Select a team and challenge to calculate the projected rank."}
                      </small>
                    </article>
                  </div>
                  <div className="detail-flow">
                    <section className="detail-column detail-column-main">
                      <div className="detail-block">
                        <div className="detail-block-head">
                          <h3>Challenge Brief</h3>
                          <span>{selectedChallenge.category}</span>
                        </div>
                        <p className="markdown-block">{selectedChallenge.bodyMarkdown}</p>
                      </div>
                      <div className="detail-block submission-block">
                        <div className="detail-block-head">
                          <h3>Submission Console</h3>
                          <span>{selectedChallenge.score} pts</span>
                        </div>
                        <div className="submission-guidance-strip">
                          {submissionGuidanceCards.map((item) => (
                            <article key={item.label} className={`submission-guidance-card ${item.tone}`}>
                              <span>{item.label}</span>
                              <strong>{item.headline}</strong>
                              <small>{item.detail}</small>
                            </article>
                          ))}
                        </div>
                        <form className="stack-form" onSubmit={handleSubmitFlag} data-testid="flag-submit-form">
                          <label><span>Submit Flag</span><input data-testid="flag-input" placeholder="FLAG{...}" value={flagInput} onChange={(e) => setFlagInput(e.target.value)} /></label>
                          <button data-testid="flag-submit-button" type="submit" disabled={!user || !selectedTeamId || busyAction === "submit-flag" || !flagInput}>
                            {busyAction === "submit-flag" ? "Submitting..." : "Submit Flag"}
                          </button>
                        </form>
                        <div className="submission-notes">
                          <article>
                            <span>Selected Team</span>
                            <strong>{selectedTeam?.name ?? "team required"}</strong>
                          </article>
                          <article>
                            <span>Latest Result</span>
                            <strong>{lastSubmission?.result ?? "pending"}</strong>
                          </article>
                        </div>
                      </div>
                    </section>
                    <section className="detail-column detail-column-side">
                      <div className="resource-strip">
                        {resourcePriorityCards.map((item) => (
                          <article key={item.label} className={`resource-card ${item.tone}`}>
                            <span>{item.label}</span>
                            <strong>{item.headline}</strong>
                            <small>{item.detail}</small>
                          </article>
                        ))}
                      </div>
                      <div className="detail-block">
                        <div className="detail-block-head">
                          <h3>Hints</h3>
                          <span>{selectedChallenge.hints.length} items</span>
                        </div>
                      <div className="hint-list">
                        {selectedChallenge.hints.length === 0 ? <p className="empty">no hints registered</p> : null}
                        {selectedChallenge.hints.map((hint) => (
                          <article key={hint.id} className="hint-card">
                            <div className="hint-head"><strong>{hint.title}</strong><span>{hint.cost} pts</span></div>
                            {hint.unlocked ? <p>{hint.bodyMarkdown}</p> : <button type="button" disabled={!selectedTeamId || busyAction === `hint-${hint.id}`} onClick={() => void handleUnlockHint(hint.id)}>{busyAction === `hint-${hint.id}` ? "Opening..." : "Open Hint"}</button>}
                          </article>
                        ))}
                      </div>
                      </div>
                      <div className="detail-block">
                        <div className="detail-block-head">
                          <h3>Attachment Metadata</h3>
                          <span>{selectedChallenge.attachments.length} items</span>
                        </div>
                        <div className="attachment-list">
                          {selectedChallenge.attachments.length === 0 ? <p className="empty">no attachments registered</p> : null}
                          {selectedChallenge.attachments.map((attachment) => (
                            <article key={attachment.id} className="attachment-card">
                              <strong>{attachment.fileName}</strong>
                              <span>{attachment.contentType}</span>
                              <code>{attachment.storageKey}</code>
                              <small>{attachment.sizeBytes.toLocaleString()} bytes</small>
                              <button
                                type="button"
                                className="ghost-button"
                                onClick={() => void handleAttachmentDownload(attachment.id)}
                                disabled={busyAction === `attachment-download-${attachment.id}`}
                              >
                                {busyAction === `attachment-download-${attachment.id}` ? "Preparing..." : "Open Download Ticket"}
                              </button>
                            </article>
                          ))}
                        </div>
                      </div>
                    </section>
                  </div>
                </>
              ) : <p className="empty">There are no open challenges in this competition yet.</p>}
              </div>
            </div>
            </div>

            <div className="side-stack fb-column fb-column-right fb-module-container container--column column-right">
              <section id="arena-intel" className={`panel board-panel fb-module fb-module-teams ${arenaModules.intel ? "module-open" : "module-closed"}`}>
                <button type="button" className="panel-head panel-head-toggle" onClick={() => toggleArenaModule("intel")}><h2>Teams</h2><span>{selectedTeam ? selectedTeam.name : "team required"}</span></button>
                <div className="module-body">
                <div className="module-content module-content-open">
                  <div className="fb-section-border">
                    <div className="module-top">
                      <ul className="grid-list">
                        {leaderboardModuleEntries.map((entry) => (
                          <li key={`team-badge-${entry.teamId}`}>
                            <button type="button" className="team-badge-button" onClick={() => setSelectedTeamId(entry.teamId)}>
                              <span className={`team-badge-mark ${entry.teamId === selectedTeamId ? "active" : ""}`}>#{entry.rank}</span>
                              <small>{entry.teamName}</small>
                            </button>
                          </li>
                        ))}
                      </ul>
                    </div>
                    <div className="module-scrollable">
                <div className="team-intel-grid">
                  <article>
                    <span>Squad</span>
                    <strong>{selectedTeam?.name ?? "none"}</strong>
                    <small>{selectedTeam ? `arena #${selectedTeam.competitionId}` : "select a team to join the arena"}</small>
                  </article>
                  <article>
                    <span>Rank</span>
                    <strong>{selectedLeaderboardEntry ? `#${selectedLeaderboardEntry.rank}` : "-"}</strong>
                    <small>{selectedLeaderboardEntry ? `${selectedLeaderboardEntry.totalScore} pts` : "leaderboard pending"}</small>
                  </article>
                  <article>
                    <span>Score Visibility</span>
                    <strong>{scoreVisibilityLabel(selectedTeam?.scoreVisibility)}</strong>
                    <small>{teamStatusLabel(selectedTeam?.status)}</small>
                  </article>
                </div>
                    </div>
                  </div>
                </div>
                <div className="challenge-intel-strip">
                  {challengeIntelCards.map((item) => (
                    <article key={item.label} className={`challenge-intel-card ${item.tone}`}>
                      <span>{item.label}</span>
                      <strong>{item.headline}</strong>
                      <small>{item.detail}</small>
                    </article>
                  ))}
                </div>
                <div className="chase-grid">
                  <article className="chase-card">
                    <span>Gap To Lead</span>
                    <strong>{leadingGap == null ? "-" : `${leadingGap} pts`}</strong>
                    <small>
                      {selectedLeaderboardEntry == null
                        ? "Select a team to calculate the gap to first place."
                        : selectedLeaderboardEntry.rank === 1
                          ? "Currently leading. Watch defensive challenges and operations events."
                          : `Chasing ${leaderEntry?.teamName ?? "the lead team"}`}
                    </small>
                  </article>
                  <article className="chase-card">
                    <span>Next Chase</span>
                    <strong>{teamAheadEntry ? `${teamAheadEntry.teamName} · ${teamAheadEntry.totalScore} pts` : "none"}</strong>
                    <small>
                      {selectedLeaderboardEntry == null
                        ? "Select a leaderboard team to show the next chase target."
                        : teamAheadEntry
                          ? `${teamAheadEntry.totalScore - selectedLeaderboardEntry.totalScore} pts behind`
                          : "There is no team ahead."}
                    </small>
                  </article>
                  <article className="chase-card">
                    <span>Rear Gap</span>
                    <strong>{teamBehindEntry && selectedLeaderboardEntry ? `${selectedLeaderboardEntry.totalScore - teamBehindEntry.totalScore} pts` : "-"}</strong>
                    <small>
                      {selectedLeaderboardEntry == null
                        ? "Shows the defensive buffer for the selected team."
                        : teamBehindEntry
                          ? `${teamBehindEntry.teamName} is directly behind.`
                          : "There is no trailing challenger."}
                    </small>
                  </article>
                </div>
                <div className="activity-log">
                  <div className="panel-head"><h2>Recent Activity</h2><span>{activityLogItems.length} items</span></div>
                  <div className="module-content module-content-open">
                    <div className="fb-section-border">
                      <div className="module-scrollable">
                        {activityLogItems.length === 0 ? <p className="empty">activity log pending</p> : null}
                        <ul className="activity-stream">
                          {activityLogItems.map((item, index) => (
                            <li key={`${item.label}-${index}`} className={item.tone}>
                              [{item.label}]
                              <span className={item.tone === "your-team" ? "your-name" : item.tone === "opponent-team" ? "opponent-name" : "announcement-highlight"}>
                                {item.value}
                              </span>
                            </li>
                          ))}
                        </ul>
                      </div>
                    </div>
                  </div>
                </div>
                </div>
              </section>

              <div id="arena-registry" className={`panel fb-module fb-module-filter ${arenaModules.registry ? "module-open" : "module-closed"}`}>
                <button type="button" className="panel-head panel-head-toggle" onClick={() => toggleArenaModule("registry")}><h2>Filter</h2><span>{selectedChallenge ? `selected #${selectedChallenge.id}` : "no selection"}</span></button>
                <div className="module-body">
                <p className="rail-note">Scan the currently open arena by category and score, then continue directly into the main board flow.</p>
                <div className="registry-summary">
                  <article><span>Open</span><strong>{openChallengeCount}</strong></article>
                  <article><span>Draft</span><strong>{draftChallengeCount}</strong></article>
                  <article><span>Closed</span><strong>{closedChallengeCount}</strong></article>
                </div>
                <div className="registry-priority-banner">
                  <span>Priority Target</span>
                  <strong>{priorityChallenge ? `${priorityChallenge.challenge.title} · ${priorityChallenge.challenge.score} pts` : "priority pending"}</strong>
                  <small>
                    {priorityChallenge
                      ? `${priorityChallenge.focusLabel} · ${priorityChallenge.challenge.category} · ${priorityChallenge.challenge.hints.length} hints`
                      : "Priority is not calculated when no challenge matches the active filters."}
                  </small>
                </div>
                <div className="module-content">
                  <div className="fb-section-border">
                    <div className="radio-tabs">
                      <button type="button" className={`click-effect ${filterTab === "category" ? "active" : ""}`} onClick={() => setFilterTab("category")}><span>Category</span></button>
                      <button type="button" className={`click-effect ${filterTab === "status" ? "active" : ""}`} onClick={() => setFilterTab("status")}><span>Status</span></button>
                    </div>
                    <div className="tab-content-container module-scrollable">
                      {filterTab === "category" ? (
                        <div className="radio-tab-content active" data-tab="category" id="category-filter-content">
                          <ul className="radio-list">
                            <li>
                              <button type="button" className={`click-effect ${challengeCategoryFilter === "ALL" ? "active" : ""}`} onClick={() => setChallengeCategoryFilter("ALL")}>
                                <span>All</span>
                              </button>
                            </li>
                            {challengeCategories.map((category) => (
                              <li key={category}>
                                <button type="button" className={`click-effect ${challengeCategoryFilter === category ? "active" : ""}`} onClick={() => setChallengeCategoryFilter(category)}>
                                  <span>{category}</span>
                                </button>
                              </li>
                            ))}
                          </ul>
                        </div>
                      ) : (
                        <div className="radio-tab-content active" data-tab="status" id="status-filter-content">
                          <ul className="radio-list">
                            {[
                              ["ALL", "All"],
                              ["OPEN", "Completed"],
                              ["DRAFT", "Remaining"],
                              ["CLOSED", "Closed"],
                            ].map(([value, label]) => (
                              <li key={value}>
                                <button type="button" className={`click-effect ${challengeStatusFilter === value ? "active" : ""}`} onClick={() => setChallengeStatusFilter(value as "ALL" | "OPEN" | "DRAFT" | "CLOSED")}>
                                  <span>{label}</span>
                                </button>
                              </li>
                            ))}
                          </ul>
                        </div>
                      )}
                    </div>
                  </div>
                </div>
                <div className="challenge-list" data-testid="challenge-list">
                  {rankedChallenges.length === 0 ? <p className="empty">No challenge matches the current filters.</p> : null}
                  {rankedChallenges.map(({ challenge, focusLabel }, index) => (
                    <button
                      key={challenge.id}
                      data-testid={`challenge-card-${challenge.id}`}
                      className={`challenge-card ${challenge.id === selectedChallenge?.id ? "active" : ""}`}
                      type="button"
                      onClick={() => setSelectedChallengeId(challenge.id)}
                    >
                      <div className="challenge-rank">{String(index + 1).padStart(2, "0")}</div>
                      <div className="challenge-card-body">
                        <strong>{challenge.title}</strong>
                        <p>{challenge.category}</p>
                        <small className="challenge-state">{challengeStatusLabel(challenge.status)}</small>
                        <div className="challenge-card-tags">
                          <span className="challenge-focus-tag">{focusLabel}</span>
                          <span>{challenge.hints.length} hints</span>
                          <span>{challenge.attachments.length} attachments</span>
                        </div>
                      </div>
                      <div className="challenge-meta"><span>{challenge.score} pts</span><em className={statusTone(challenge.status)}>{challengeStatusLabel(challenge.status)}</em></div>
                    </button>
                  ))}
                </div>
                <div className="fb-listview-inline">
                  <div className="panel-head"><h2>List View</h2><span>{listViewChallenges.length} items</span></div>
                  <div className="listview-table-wrap">
                    <table className="listview-table">
                      <tbody>
                        {listViewChallenges.map(({ challenge }) => (
                          <tr key={`listview-${challenge.id}`} onClick={() => setSelectedChallengeId(challenge.id)}>
                            <td>{challenge.title}</td>
                            <td>{challenge.score}</td>
                            <td>{challenge.category}</td>
                            <td>{challengeStatusLabel(challenge.status)}</td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                </div>
                </div>
              </div>
            </div>
          </section>

          <section className="fb-module-container container--row gameboard-bottom-tray">
            <aside className="panel fb-module fb-module-activity tray-module module-open">
              <div className="panel-head"><h2>Activity</h2><span>{activityLogItems.length} items</span></div>
              <div className="module-body">
                <div className="module-content module-content-open">
                  <div className="fb-section-border">
                    <div className="module-scrollable">
                      {activityLogItems.length === 0 ? <p className="empty">activity log pending</p> : null}
                      <ul className="activity-stream">
                        {activityLogItems.map((item, index) => (
                          <li key={`tray-${item.label}-${index}`} className={item.tone}>
                            [{item.label}]
                            <span className={item.tone === "your-team" ? "your-name" : item.tone === "opponent-team" ? "opponent-name" : "announcement-highlight"}>
                              {item.value}
                            </span>
                          </li>
                        ))}
                      </ul>
                    </div>
                  </div>
                </div>
              </div>
            </aside>
            <aside className="panel fb-module fb-module-clock tray-module module-open">
              <div className="panel-head"><h2>Game Clock</h2><span>{competitionClock.progressLabel}</span></div>
              <div className="module-body">
                <div className="module-content module-scrollable">
                  <div className="game-clock fb-numbers">
                    <span className="clock-hours">{competitionClock.headline}</span>
                  </div>
                  <div className="game-progress fb-progress-bar">
                    <span className="label label--left">[Start]</span>
                    <span className="label label--right">[End]</span>
                    <div className="indicator game-progress-indicator">
                      {gameClockSegments.map((active, index) => (
                        <span key={`tray-clock-segment-${index}`} className={`indicator-cell ${active ? "active" : ""}`} />
                      ))}
                    </div>
                  </div>
                  <div className="clock-meta-grid">
                    <article><span>Next Transition</span><strong>{competitionClock.nextLabel}</strong><small>{competitionClock.nextTime}</small></article>
                    <article><span>Status</span><strong>{competitionClock.statusLabel}</strong><small>{competitionClock.phaseSummary}</small></article>
                  </div>
                </div>
              </div>
            </aside>
          </section>
        </section>

        {hasStaffWorkspace ? (
          <aside className="admin-rail admin-sections-shell">
            <section id="ops-console" className="panel ops-console-head admin-page-header">
              <p className="eyebrow">OPERATIONS</p>
              <h2>Game Admin Console</h2>
              <span className="admin-section-status">status <strong>OK</strong></span>
              <p className="rail-note">
                Dedicated operator rail separated from the player gameboard. Only controls allowed by the current role are shown.
              </p>
              {opsNotice ? <p className={`notice ${opsNotice.tone === "error" ? "error" : "success"}`}>{opsNotice.message}</p> : null}
              <div className="ops-summary-strip">
                <article>
                  <span>Role</span>
                  <strong>{roleLabel(user?.role) ?? "guest"}</strong>
                </article>
                <article>
                  <span>Competition</span>
                  <strong>{competition?.slug ?? "not selected"}</strong>
                </article>
                <article>
                  <span>Actions</span>
                  <strong>{opsCapabilities.length}</strong>
                </article>
              </div>
              <div className="ops-capability-cloud">
                {opsCapabilities.map((capability) => (
                  <span key={capability} className="ops-capability-chip">{capability}</span>
                ))}
              </div>
            </section>

            {(canViewOperationsOverview || canOperateCompetition) ? (
              <section id="admin-controls" className="ops-cluster admin-sections">
                <div className="ops-section-label admin-section-heading">Configuration / Controls</div>
                {canViewOperationsOverview && competitionOverview ? (
                  <section id="admin-configuration" className="panel ops-panel admin-box">
                    <div className="panel-head admin-box-header"><h2>Configuration Overview</h2><span>{competitionStatusLabel(competitionOverview.competition.status)}</span></div>
                    <div className="ops-action-queue admin-config-summary">
                      {opsActionQueue.map((item, index) => (
                        <article key={`ops-action-${index}`} className={`ops-action-card ${item.tone}`}>
                          <span>{item.label}</span>
                          <strong>{item.headline}</strong>
                          <small>{item.detail}</small>
                        </article>
                      ))}
                    </div>
                    <div className="admin-config-groups">
                      <section className="admin-config-group">
                        <header className="admin-config-group-head">
                          <h3>Registration / Login</h3>
                        </header>
                        <div className="ops-priority-strip admin-config-strip">
                          <article>
                            <span>Status</span>
                            <strong>{competitionStatusLabel(competitionOverview.competition.status)}</strong>
                            <small>{competitionOverview.competition.title}</small>
                          </article>
                          <article>
                            <span>Active Teams</span>
                            <strong>{competitionOverview.teams.active}</strong>
                            <small>{competitionOverview.teams.total} total teams</small>
                          </article>
                          <article>
                            <span>Disabled Teams</span>
                            <strong>{competitionOverview.teams.disabled}</strong>
                            <small>registration visibility bridge</small>
                          </article>
                        </div>
                      </section>
                      <section className="admin-config-group">
                        <header className="admin-config-group-head">
                          <h3>Game</h3>
                        </header>
                        <div className="ops-priority-strip admin-config-strip">
                          <article>
                            <span>Open Challenges</span>
                            <strong>{competitionOverview.challenges.open}</strong>
                            <small>{competitionOverview.challenges.total} total challenges</small>
                          </article>
                          <article>
                            <span>Draft Challenges</span>
                            <strong>{competitionOverview.challenges.draft}</strong>
                            <small>awaiting release</small>
                          </article>
                          <article>
                            <span>Closed Challenges</span>
                            <strong>{competitionOverview.challenges.closed}</strong>
                            <small>removed from play</small>
                          </article>
                        </div>
                      </section>
                      <section className="admin-config-group">
                        <header className="admin-config-group-head">
                          <h3>Activity</h3>
                        </header>
                        <div className="ops-priority-strip admin-config-strip">
                          <article>
                            <span>Top Team</span>
                            <strong>{competitionOverview.teams.topTeam ? competitionOverview.teams.topTeam.name : "none"}</strong>
                            <small>{competitionOverview.teams.topTeam ? `${competitionOverview.teams.topTeam.totalScore} pts` : "leader data pending"}</small>
                          </article>
                          <article>
                            <span>Latest Submission</span>
                            <strong>{formatDateTime(competitionOverview.activity.lastSubmissionAt)}</strong>
                            <small>live event stream</small>
                          </article>
                          <article>
                            <span>Latest Announcement</span>
                            <strong>{formatDateTime(competitionOverview.activity.lastAnnouncementAt)}</strong>
                            <small>operations briefing feed</small>
                          </article>
                        </div>
                      </section>
                    </div>
                    <div className="subgrid compact-stats admin-config-stats">
                      <article><span>Teams</span><strong>{competitionOverview.teams.total}</strong><small>active {competitionOverview.teams.active} / disabled {competitionOverview.teams.disabled}</small></article>
                      <article><span>Attachments</span><strong>{competitionOverview.attachments.total}</strong><small>uploaded {competitionOverview.attachments.uploaded} · pending {competitionOverview.attachments.pending}</small></article>
                      <article><span>Submissions</span><strong>{competitionOverview.activity.submissions}</strong><small>correct {competitionOverview.activity.correctSubmissions} · incorrect {competitionOverview.activity.incorrectSubmissions}</small></article>
                      <article><span>Score Events</span><strong>{competitionOverview.activity.scoreEvents}</strong><small>latest {formatDateTime(competitionOverview.activity.lastScoreEventAt)}</small></article>
                    </div>
                  </section>
                ) : null}
                {canOperateCompetition ? (
                  <section className="panel ops-panel admin-box">
                    <div className="panel-head admin-box-header"><h2>Game Controls</h2></div>
                    <div className="ops-priority-strip ops-control-strip">
                      <article>
                        <span>Game Status</span>
                        <strong>{competitionClock.statusLabel}</strong>
                        <small>{competitionClock.phaseSummary}</small>
                      </article>
                      <article>
                        <span>Start</span>
                        <strong>{competition?.startsAt ? formatDateTime(competition.startsAt) : "Not started yet"}</strong>
                        <small>competition schedule</small>
                      </article>
                      <article>
                        <span>End</span>
                        <strong>{competition?.endsAt ? formatDateTime(competition.endsAt) : "Not started yet"}</strong>
                        <small>competition schedule</small>
                      </article>
                      <article>
                        <span>Next Transition</span>
                        <strong>{competitionClock.nextLabel}</strong>
                        <small>{competitionClock.nextTime}</small>
                      </article>
                    </div>
                    {canReadAuditLogs ? (
                      <div className="ops-audit-bridge">
                        <article className="ops-audit-bridge-card">
                          <span>Latest Transition</span>
                          <strong>{latestCompetitionAudit ? latestCompetitionAudit.action : "pending"}</strong>
                          <small>
                            {latestCompetitionAudit
                              ? `${latestCompetitionAudit.actorUsername} · ${new Date(latestCompetitionAudit.occurredAt).toLocaleString()}`
                              : "Review the audit log after competition creation or state transitions."}
                          </small>
                        </article>
                        <button type="button" className="ghost-button" onClick={() => focusOpsPanel(auditPanelRef)}>
                          Open Game Logs
                        </button>
                      </div>
                    ) : null}
                    <form className="stack-form compact" onSubmit={handleCompetitionTransition}>
                      <label>
                        <span>Target State</span>
                        <select value={competitionTargetStatus} onChange={(e) => setCompetitionTargetStatus(e.target.value)}>
                          <option value="READY">Ready</option>
                          <option value="RUNNING">Running</option>
                          <option value="FROZEN">Frozen</option>
                          <option value="FINISHED">Finished</option>
                        </select>
                      </label>
                      <p className="form-note">Operator sequence example: READY to RUNNING to FROZEN to FINISHED.</p>
                      <div className="ops-inline-actions">
                        <button type="submit" disabled={!selectedCompetitionId || busyAction === "competition-transition"}>Apply Competition State</button>
                        <button type="button" className="ghost-button" onClick={() => focusArenaSection("admin-configuration")}>Open Configuration</button>
                      </div>
                    </form>
                  </section>
                ) : null}
                <section id="admin-bases" className="panel ops-panel admin-box">
                  <div className="panel-head admin-box-header"><h2>Bases</h2></div>
                  <div className="ops-priority-strip">
                    {arenaTimeline.map((item) => (
                      <article key={`base-${item.label}`}>
                        <span>{item.label}</span>
                        <strong className={item.tone}>{item.value}</strong>
                        <small>{competition?.title ?? "competition pending"}</small>
                      </article>
                    ))}
                    <article>
                      <span>Phase</span>
                      <strong>{competitionClock.statusLabel}</strong>
                      <small>{competitionClock.phaseSummary}</small>
                    </article>
                  </div>
                  <p className="form-note">Current port maps the original FBCTF bases page to competition lifecycle anchors and phase control checkpoints.</p>
                </section>
              </section>
            ) : null}

            {canManageChallenges ? (
              <section id="admin-teams" className="ops-cluster admin-sections">
                <div className="ops-section-label admin-section-heading">Quiz / Flags / Categories</div>
                <section id="admin-levels-quiz" className="panel ops-panel admin-box">
                  <div className="panel-head admin-box-header"><h2>Levels: Quiz</h2></div>
                  <div className="ops-form-sequence">
                    <article className="ops-sequence-card">
                      <span>Step 1</span>
                      <strong>Base Metadata</strong>
                      <small>Lock slug, title, category, body, and score before deeper edits.</small>
                    </article>
                    <article className="ops-sequence-card">
                      <span>Step 2</span>
                      <strong>Hints And Flag</strong>
                      <small>Finish the flag and hint costs before the challenge goes live.</small>
                    </article>
                  </div>
                  <form className="stack-form compact" onSubmit={handleChallengeCreate}>
                    <label><span>Slug</span><input value={challengeForm.slug} onChange={(e) => setChallengeForm((c) => ({ ...c, slug: e.target.value }))} /></label>
                    <label><span>Title</span><input value={challengeForm.title} onChange={(e) => setChallengeForm((c) => ({ ...c, title: e.target.value }))} /></label>
                    <label><span>Category</span><input value={challengeForm.category} onChange={(e) => setChallengeForm((c) => ({ ...c, category: e.target.value }))} /></label>
                    <label><span>Body</span><textarea value={challengeForm.bodyMarkdown} onChange={(e) => setChallengeForm((c) => ({ ...c, bodyMarkdown: e.target.value }))} /></label>
                    <label><span>Score</span><input value={challengeForm.score} onChange={(e) => setChallengeForm((c) => ({ ...c, score: e.target.value }))} /></label>
                    <label><span>Flag</span><input value={challengeForm.flag} onChange={(e) => setChallengeForm((c) => ({ ...c, flag: e.target.value }))} /></label>
                    <div className="hint-editor">
                      <div className="inline-actions">
                        <span>Hints</span>
                        <button type="button" className="ghost-button" onClick={addHintDraft}>Add Hint</button>
                      </div>
                      {challengeForm.hints.length === 0 ? <p className="empty">No hints are queued for creation.</p> : null}
                      {challengeForm.hints.map((hint, index) => (
                        <article key={`create-hint-${index}`} className="hint-draft-card">
                          <label><span>Hint Title</span><input value={hint.title} onChange={(e) => updateHintDraft(index, "title", e.target.value)} /></label>
                          <label><span>Hint Body</span><textarea value={hint.bodyMarkdown} onChange={(e) => updateHintDraft(index, "bodyMarkdown", e.target.value)} /></label>
                          <label><span>Cost</span><input value={hint.cost} onChange={(e) => updateHintDraft(index, "cost", e.target.value)} /></label>
                          <button type="button" className="ghost-button danger-button" onClick={() => removeHintDraft(index)}>Remove Hint</button>
                        </article>
                      ))}
                    </div>
                    <button type="submit" disabled={!selectedCompetitionId || busyAction === "challenge-create"}>Create Challenge</button>
                  </form>
                </section>

                <section id="admin-levels-flags" className="panel ops-panel admin-box">
                  <div className="panel-head admin-box-header"><h2>Levels: Flags</h2></div>
                  <div className="admin-subsection-ribbon">
                    <button type="button" className="ghost-button" onClick={() => focusArenaSection("admin-levels-categories")}>Open Categories</button>
                    <button type="button" className="ghost-button" onClick={() => focusArenaSection("admin-import-export")}>Open Utilities</button>
                  </div>
                  <div className="ops-form-sequence">
                    <article className="ops-sequence-card">
                      <span>Edit</span>
                      <strong>Draft-First Updates</strong>
                      <small>Draft challenges can still change slug, score, flag, and hints together.</small>
                    </article>
                    <article className="ops-sequence-card">
                      <span>After Release</span>
                      <strong>Body-Focused Corrections</strong>
                      <small>Once public, keep edits to title, category, and body to avoid player confusion.</small>
                    </article>
                  </div>
                  <div className="ops-check-strip">
                    {challengeReadinessChecks.length > 0 ? (
                      challengeReadinessChecks.map((item) => (
                        <article key={item.label} className={`ops-check-card ${item.tone}`}>
                          <span>{item.label}</span>
                          <strong>{item.headline}</strong>
                          <small>{item.detail}</small>
                        </article>
                      ))
                    ) : (
                      <article className="ops-check-card ops-check-watch">
                        <span>Challenge Selection</span>
                        <strong>Pending</strong>
                        <small>Select a challenge to view readiness checks.</small>
                      </article>
                    )}
                  </div>
                  <form className="stack-form compact" onSubmit={handleChallengeUpdate}>
                    <label><span>Slug</span><input disabled={!isDraftChallenge} value={challengeForm.slug} onChange={(e) => setChallengeForm((c) => ({ ...c, slug: e.target.value }))} /></label>
                    <label><span>Title</span><input value={challengeForm.title} onChange={(e) => setChallengeForm((c) => ({ ...c, title: e.target.value }))} /></label>
                    <label><span>Category</span><input value={challengeForm.category} onChange={(e) => setChallengeForm((c) => ({ ...c, category: e.target.value }))} /></label>
                    <label><span>Body</span><textarea value={challengeForm.bodyMarkdown} onChange={(e) => setChallengeForm((c) => ({ ...c, bodyMarkdown: e.target.value }))} /></label>
                    <label><span>Score</span><input disabled={!isDraftChallenge} value={challengeForm.score} onChange={(e) => setChallengeForm((c) => ({ ...c, score: e.target.value }))} /></label>
                    <label><span>Flag</span><input disabled={!isDraftChallenge} placeholder={isDraftChallenge ? "FLAG{...}" : "locked after release"} value={challengeForm.flag} onChange={(e) => setChallengeForm((c) => ({ ...c, flag: e.target.value }))} /></label>
                    <div className="hint-editor">
                      <div className="inline-actions">
                        <span>Hints</span>
                        <button type="button" className="ghost-button" disabled={!isDraftChallenge} onClick={addHintDraft}>Add Hint</button>
                      </div>
                      {challengeForm.hints.length === 0 ? <p className="empty">No hints are registered.</p> : null}
                      {challengeForm.hints.map((hint, index) => (
                        <article key={`update-hint-${index}`} className="hint-draft-card">
                          <label><span>Hint Title</span><input disabled={!isDraftChallenge} value={hint.title} onChange={(e) => updateHintDraft(index, "title", e.target.value)} /></label>
                          <label><span>Hint Body</span><textarea disabled={!isDraftChallenge} value={hint.bodyMarkdown} onChange={(e) => updateHintDraft(index, "bodyMarkdown", e.target.value)} /></label>
                          <label><span>Cost</span><input disabled={!isDraftChallenge} value={hint.cost} onChange={(e) => updateHintDraft(index, "cost", e.target.value)} /></label>
                          <button type="button" className="ghost-button danger-button" disabled={!isDraftChallenge} onClick={() => removeHintDraft(index)}>Remove Hint</button>
                        </article>
                      ))}
                    </div>
                    <p className="form-note">
                      {isDraftChallenge
                        ? "Draft challenges can edit slug, score, flag, and hints together."
                        : "Released challenges should only change title, category, and body."}
                    </p>
                    <button type="submit" disabled={!selectedChallenge || busyAction === "challenge-update"}>Update Challenge</button>
                  </form>
                  <section id="admin-levels-categories" className="admin-inline-box">
                    <div className="admin-inline-box-head">
                      <h3>Levels: Categories</h3>
                      <span>{challengeCategories.length} categories</span>
                    </div>
                    <div className="admin-category-cloud">
                      {challengeCategories.length > 0 ? challengeCategories.map((category) => (
                        <button
                          key={`admin-category-${category}`}
                          type="button"
                          className={`admin-category-chip ${challengeCategoryFilter === category ? "active" : ""}`}
                          onClick={() => {
                            setFilterTab("category");
                            setChallengeCategoryFilter(category);
                          }}
                        >
                          {category}
                        </button>
                      )) : <span className="tag-chip">No Categories</span>}
                    </div>
                    <p className="form-note">This keeps the FBCTF category-management flow directly reachable from the active challenge workspace.</p>
                  </section>
                  <section id="admin-countries" className="admin-inline-box">
                    <div className="admin-inline-box-head">
                      <h3>Countries</h3>
                      <span>{Math.max(leaderboardModuleEntries.length, 1)} visible slots</span>
                    </div>
                    <div className="admin-logo-grid">
                      {(leaderboardModuleEntries.length > 0 ? leaderboardModuleEntries : [{ rank: 0, teamId: 0, teamName: "No Team", totalScore: 0 }]).map((entry, index) => {
                        const emblem = REGISTRATION_EMBLEMS[index % REGISTRATION_EMBLEMS.length];
                        return (
                          <article key={`admin-country-${entry.teamId}-${emblem}`} className="admin-logo-card">
                            <span className="team-badge-mark">{emblem}</span>
                            <strong>{entry.teamName}</strong>
                            <small>{entry.rank > 0 ? `rank ${entry.rank} · ${entry.totalScore} pts` : "country ownership pending"}</small>
                          </article>
                        );
                      })}
                    </div>
                    <p className="form-note">Per-country ownership data is not fully ported yet, so the current countries page uses visible team slots as the migration bridge.</p>
                  </section>
                  <form className="stack-form compact form-spacer" onSubmit={handleChallengeTransition}>
                    <label>
                      <span>Challenge Status</span>
                      <select value={challengeTransitionStatus} onChange={(e) => setChallengeTransitionStatus(e.target.value)}>
                        <option value="OPEN">Open</option>
                        <option value="CLOSED">Closed</option>
                      </select>
                    </label>
                    <p className="form-note">Status transitions apply only to the currently selected challenge.</p>
                    <button type="submit" disabled={!selectedChallenge || busyAction === "challenge-transition"}>Apply Challenge State</button>
                  </form>
                  <form className="stack-form compact form-spacer" onSubmit={handleAttachmentCreate}>
                    <label><span>Attachment Name</span><input value={attachmentForm.fileName} onChange={(e) => setAttachmentForm((current) => ({ ...current, fileName: e.target.value }))} /></label>
                    <label><span>Storage Key</span><input placeholder="challenge-assets/forensics/packet.zip" value={attachmentForm.storageKey} onChange={(e) => setAttachmentForm((current) => ({ ...current, storageKey: e.target.value }))} /></label>
                    <label><span>Content Type</span><input value={attachmentForm.contentType} onChange={(e) => setAttachmentForm((current) => ({ ...current, contentType: e.target.value }))} /></label>
                    <label><span>Byte Size</span><input value={attachmentForm.sizeBytes} onChange={(e) => setAttachmentForm((current) => ({ ...current, sizeBytes: e.target.value }))} /></label>
                    <button type="submit" disabled={!selectedChallenge || selectedChallenge.status !== "DRAFT" || busyAction === "attachment-create"}>
                      {busyAction === "attachment-create" ? "Registering..." : "Register Attachment Metadata"}
                    </button>
                  </form>
                  <form className="stack-form compact form-spacer" onSubmit={handleAttachmentUpload}>
                    <label>
                      <span>Local File Upload</span>
                      <input
                        type="file"
                        onChange={(e) => setAttachmentFile(e.target.files?.[0] ?? null)}
                      />
                    </label>
                    <p className="form-note">Direct file upload is limited to draft challenges.</p>
                    <button type="submit" disabled={!selectedChallenge || selectedChallenge.status !== "DRAFT" || !attachmentFile || busyAction === "attachment-upload"}>
                      {busyAction === "attachment-upload" ? "Uploading..." : "Upload Attachment Session"}
                    </button>
                  </form>
                </section>
              </section>
            ) : null}

            {(canOperateCompetition || canAdjustScores || canReadAuditLogs || canUseImportExport) ? (
              <section className="ops-cluster admin-sections">
                <div className="ops-section-label admin-section-heading">Announcements / Teams / Logs</div>
                {canOperateCompetition ? (
                  <section id="admin-announcements" className="panel ops-panel admin-box">
                    <div className="panel-head admin-box-header"><h2>Announcements</h2></div>
                    <div className="ops-form-sequence">
                      <article className="ops-sequence-card">
                        <span>Draft</span>
                        <strong>Title And Body First</strong>
                        <small>Finalize the core message before it hits the player feed.</small>
                      </article>
                      <article className="ops-sequence-card">
                        <span>Publish</span>
                        <strong>Verify Live Propagation</strong>
                        <small>Confirm the same message appears in the battle feed and briefing cards.</small>
                      </article>
                    </div>
                    <div className="ops-check-strip ops-check-strip-compact">
                      {announcementOpsChecks.map((item) => (
                        <article key={item.label} className={`ops-check-card ${item.tone}`}>
                          <span>{item.label}</span>
                          <strong>{item.headline}</strong>
                          <small>{item.detail}</small>
                        </article>
                      ))}
                    </div>
                    <form className="stack-form compact" onSubmit={handleAnnouncementCreate}>
                      <label><span>Title</span><input value={announcementTitle} onChange={(e) => setAnnouncementTitle(e.target.value)} /></label>
                      <label><span>Body</span><textarea value={announcementBody} onChange={(e) => setAnnouncementBody(e.target.value)} /></label>
                      <p className="form-note">Short titles and scan-friendly body copy read better in the battle feed.</p>
                      <button type="submit" disabled={!selectedCompetitionId || busyAction === "announcement-create"}>Publish Announcement</button>
                    </form>
                  </section>
                ) : null}

                {canAdjustScores ? (
                  <section id="admin-teams-manage" className="panel ops-panel admin-box">
                    <div className="panel-head admin-box-header"><h2>Teams</h2></div>
                    <div className="ops-form-sequence">
                      <article className="ops-sequence-card">
                        <span>Target</span>
                        <strong>Team And Score Input</strong>
                        <small>Confirm the team and delta first to reduce accidental adjustments.</small>
                      </article>
                      <article className="ops-sequence-card">
                        <span>Reason</span>
                        <strong>Record The Cause</strong>
                        <small>Keep the rationale specific enough for the audit trail.</small>
                      </article>
                    </div>
                    <div className="ops-check-strip ops-check-strip-compact">
                      {scoreAdjustmentChecks.map((item) => (
                        <article key={item.label} className={`ops-check-card ${item.tone}`}>
                          <span>{item.label}</span>
                          <strong>{item.headline}</strong>
                          <small>{item.detail}</small>
                        </article>
                      ))}
                    </div>
                    <form className="stack-form compact" onSubmit={handleScoreAdjustment}>
                      <label><span>Target Team</span><select value={selectedTeamId ?? ""} onChange={(e) => setSelectedTeamId(Number(e.target.value))}>
                        <option value="" disabled>Select team</option>
                        {teams.map((team) => <option key={team.id} value={team.id}>{team.name}</option>)}
                      </select></label>
                      <label><span>Score Delta</span><input value={adjustPoints} onChange={(e) => setAdjustPoints(e.target.value)} /></label>
                      <label><span>Reason</span><input value={adjustReason} onChange={(e) => setAdjustReason(e.target.value)} /></label>
                      <p className="form-note">Both positive and negative adjustments are allowed, and the reason becomes part of operations history.</p>
                      <button type="submit" disabled={!selectedCompetitionId || !selectedTeamId || busyAction === "score-adjustment"}>Apply Score Adjustment</button>
                    </form>
                  </section>
                ) : null}

                <section id="admin-teams-logos" className="panel ops-panel admin-box">
                  <div className="panel-head admin-box-header"><h2>Teams: Logos</h2></div>
                  <div className="admin-logo-grid">
                    {expandedLeaderboard.length > 0 ? expandedLeaderboard.map((entry) => (
                      <button
                        key={`admin-logo-${entry.teamId}`}
                        type="button"
                        className={`admin-logo-card ${entry.teamId === selectedTeamId ? "active" : ""}`}
                        onClick={() => setSelectedTeamId(entry.teamId)}
                      >
                        <span className={`team-badge-mark ${entry.teamId === selectedTeamId ? "active" : ""}`}>{entry.teamName.slice(0, 2).toUpperCase()}</span>
                        <strong>{entry.teamName}</strong>
                        <small>Rank {entry.rank} · {entry.totalScore} pts</small>
                      </button>
                    )) : <p className="empty">team badges pending</p>}
                  </div>
                  <p className="form-note">Current team badges are grouped into admin-only cards to echo the original FBCTF logos page.</p>
                </section>

                <section id="admin-teams-sessions" className="panel ops-panel admin-box">
                  <div className="panel-head admin-box-header"><h2>Teams: Sessions</h2></div>
                  <div className="admin-session-grid">
                    <article className="admin-session-card">
                      <span>Current Session</span>
                      <strong>{user?.username ?? "guest"}</strong>
                      <small>{user ? `${roleLabel(user.role)} · ${competition?.slug ?? "competition pending"}` : "login required"}</small>
                    </article>
                    <article className="admin-session-card">
                      <span>Selected Team</span>
                      <strong>{selectedTeam?.name ?? "none"}</strong>
                      <small>{selectedTeam ? `${selectedTeam.totalScore} pts · ${teamStatusLabel(selectedTeam.status)}` : "team selection pending"}</small>
                    </article>
                    <article className="admin-session-card">
                      <span>Event Stream</span>
                      <strong>{eventStreamLabel(eventStreamState)}</strong>
                      <small>{lastEventLabel ?? "recent event pending"}</small>
                    </article>
                    <article className="admin-session-card">
                      <span>Clock</span>
                      <strong>{competitionClock.statusLabel}</strong>
                      <small>{competitionClock.nextLabel} · {competitionClock.nextTime}</small>
                    </article>
                  </div>
                  <p className="form-note">This maps the original FBCTF sessions page to the current auth session, selected team, live stream, and game clock bundle.</p>
                </section>

                <section id="admin-scoreboard" className="panel ops-panel admin-box">
                  <div className="panel-head admin-box-header"><h2>Scoreboard</h2></div>
                  <div className="audit-summary-strip">
                    <article className="audit-summary-card">
                      <span>Leader</span>
                      <strong>{leaderEntry?.teamName ?? "pending"}</strong>
                      <small>{leaderEntry ? `${leaderEntry.totalScore} pts` : "leaderboard pending"}</small>
                    </article>
                    <article className="audit-summary-card">
                      <span>Selected Team</span>
                      <strong>{selectedTeam?.name ?? "none"}</strong>
                      <small>{selectedLeaderboardEntry ? `rank ${selectedLeaderboardEntry.rank} · ${selectedLeaderboardEntry.totalScore} pts` : "team pending"}</small>
                    </article>
                    <article className="audit-summary-card">
                      <span>Projected Swing</span>
                      <strong>{projectedRank != null ? `#${projectedRank}` : "pending"}</strong>
                      <small>{projectedTeamScore != null ? `${projectedTeamScore} pts · ${projectedSwingLabel}` : "challenge selection required"}</small>
                    </article>
                  </div>
                  <div className="leaderboard" data-testid="admin-scoreboard-list">
                    {leaderboard.map((entry) => (
                      <button
                        key={`admin-scoreboard-${entry.teamId}`}
                        type="button"
                        className={`leaderboard-row ${entry.teamId === selectedTeamId ? "active" : ""}`}
                        onClick={() => setSelectedTeamId(entry.teamId)}
                      >
                        <strong>#{entry.rank}</strong><span>{entry.teamName}</span><em>{entry.totalScore} pts</em>
                      </button>
                    ))}
                  </div>
                  {leaderboard.length === 0 ? <p className="empty">scoreboard pending</p> : null}
                </section>

                {canReadAuditLogs ? (
                  <section id="admin-logs" ref={auditPanelRef} className="panel ops-panel admin-box">
                    <div className="panel-head admin-box-header"><h2>Audit Logs</h2></div>
                    <div className="audit-summary-strip">
                      {auditSummaryCards.map((item) => (
                        <article key={item.label} className="audit-summary-card">
                          <span>{item.label}</span>
                          <strong>{item.headline}</strong>
                          <small>{item.detail}</small>
                        </article>
                      ))}
                    </div>
                    {stagedImportJob ? (
                      <div className="audit-import-bridge">
                        <article className="audit-import-bridge-card">
                          <span>Import Tracking</span>
                          <strong>Job #{stagedImportJob.jobId} · {importJobStatusLabel(stagedImportJob.status)}</strong>
                          <small>{stagedImportJob.validationErrors.length} errors · {stagedImportJob.validationWarnings.length} warnings</small>
                        </article>
                        <button type="button" className="ghost-button" onClick={() => focusOpsPanel(importPanelRef)}>
                          Open Utilities
                        </button>
                      </div>
                    ) : null}
                    {latestCompetitionAudit ? (
                      <div className="audit-import-bridge">
                        <article className="audit-import-bridge-card">
                          <span>Competition Transition</span>
                          <strong>{latestCompetitionAudit.action}</strong>
                          <small>{latestCompetitionAudit.actorUsername} · {new Date(latestCompetitionAudit.occurredAt).toLocaleString()}</small>
                        </article>
                        <button type="button" className="ghost-button" onClick={() => focusOpsPanel(importPanelRef)}>
                          Open Utilities
                        </button>
                      </div>
                    ) : null}
                    <div className="audit-list">
                      {auditLogs.map((log) => (
                        <article key={log.id} className="audit-card">
                          <div className="audit-card-head">
                            <strong>{log.action}</strong>
                            <small>{new Date(log.occurredAt).toLocaleString()}</small>
                          </div>
                          <span>{log.actorUsername} · {log.targetType} #{log.targetId}</span>
                          <small>{log.detail}</small>
                        </article>
                      ))}
                    </div>
                  </section>
                ) : null}

                {canUseImportExport ? (
                  <section id="admin-import-export" ref={importPanelRef} className="panel ops-panel admin-box">
                    <div className="panel-head admin-box-header"><h2>Utilities</h2></div>
                    <div className="ops-form-sequence">
                      <article className="ops-sequence-card">
                        <span>Export</span>
                        <strong>Create Current Competition Bundle</strong>
                        <small>Package the live competition so it can be cloned or transferred later.</small>
                      </article>
                      <article className="ops-sequence-card">
                        <span>Import</span>
                        <strong>Stage Before Apply</strong>
                        <small>Upload bundles into validation first, then review the result before applying.</small>
                      </article>
                    </div>
                    <div className="ops-check-strip ops-check-strip-import">
                      {importExportChecks.map((item) => (
                        <article key={item.label} className={`ops-check-card ${item.tone}`}>
                          <span>{item.label}</span>
                          <strong>{item.headline}</strong>
                          <small>{item.detail}</small>
                        </article>
                      ))}
                    </div>
                    <div className="stack-form compact">
                      <button type="button" onClick={() => void handleCompetitionExport()} disabled={!selectedCompetitionId || busyAction === "competition-export"}>
                        {busyAction === "competition-export" ? "Exporting..." : "Export Current Competition Bundle"}
                      </button>
                      {parsedImportBundle ? (
                        <article className="import-bundle-summary">
                          <div className="import-card-head">
                            <strong>{parsedImportBundle.competition.title}</strong>
                            <small>{parsedImportBundle.exportVersion}</small>
                          </div>
                          <span>{parsedImportBundle.competition.slug} · {parsedImportBundle.challenges.length} challenges · {parsedImportBundle.announcements.length} announcements</span>
                          <small>{new Date(parsedImportBundle.exportedAt).toLocaleString()}</small>
                        </article>
                      ) : exportBundleText.trim() ? (
                        <p className="notice error">The bundle format is invalid, so an import job cannot be created.</p>
                      ) : null}
                      <label>
                        <span>Competition Bundle</span>
                        <textarea
                          className="bundle-editor"
                          placeholder="Paste an exported bundle here to stage it before applying to a new competition."
                          value={exportBundleText}
                          onChange={(e) => setExportBundleText(e.target.value)}
                        />
                      </label>
                    </div>
                    <form className="stack-form compact form-spacer" onSubmit={handleCreateImportJob}>
                      <p className="form-note">When the bundle parses cleanly, create a staging job first and review validation output.</p>
                      <button type="submit" disabled={!parsedImportBundle || busyAction === "import-job-create"}>
                        {busyAction === "import-job-create" ? "Staging..." : "Create Import Job"}
                      </button>
                    </form>
                    {stagedImportJob ? (
                      <>
                        <article className="import-job-card">
                          <div className="import-card-head">
                            <strong>Job #{stagedImportJob.jobId}</strong>
                            <small>{importJobStatusLabel(stagedImportJob.status)}</small>
                          </div>
                          <span>{stagedImportJob.sourceTitle} · {stagedImportJob.challengeCount} challenges · {stagedImportJob.attachmentCount} attachments</span>
                          <div className="import-job-flags">
                            <span>{stagedImportJob.canApply ? "ready to apply" : "blocked"}</span>
                            <span>warnings {stagedImportJob.validationWarnings.length}</span>
                            <span>errors {stagedImportJob.validationErrors.length}</span>
                          </div>
                          {canReadAuditLogs ? (
                            <button type="button" className="ghost-button" onClick={() => focusOpsPanel(auditPanelRef)}>
                              Review In Audit Logs
                            </button>
                          ) : null}
                        </article>
                        {stagedImportJob.validationErrors.map((issue) => (
                          <p key={`import-error-${issue.code}-${issue.message}`} className="notice error">
                            {issue.code}: {issue.message}
                          </p>
                        ))}
                        {stagedImportJob.validationWarnings.map((issue) => (
                          <p key={`import-warning-${issue.code}-${issue.message}`} className="notice">
                            {issue.code}: {issue.message}
                          </p>
                        ))}
                        <form className="stack-form compact form-spacer" onSubmit={handleApplyImportJob}>
                          <label><span>Target Slug</span><input value={importTargetSlug} onChange={(e) => setImportTargetSlug(e.target.value)} /></label>
                          <label><span>Target Title</span><input value={importTargetTitle} onChange={(e) => setImportTargetTitle(e.target.value)} /></label>
                          <p className="form-note">Before applying, verify warning and error counts and confirm the job is applyable.</p>
                          <button type="submit" disabled={!importTargetSlug || !importTargetTitle || !stagedImportJob.canApply || busyAction === "import-job-apply"}>
                            {busyAction === "import-job-apply" ? "Applying..." : "Apply Import As New Draft Competition"}
                          </button>
                        </form>
                      </>
                    ) : null}
                  </section>
                ) : null}
              </section>
            ) : null}
          </aside>
        ) : null}
      </section>

      {overlayView ? (
        <div className="fb-overlay-backdrop fb-modal-wrapper visible modal--popup" role="presentation" onClick={() => setOverlayView(null)}>
          <section
            className={`fb-overlay-panel fb-modal-content fb-overlay-${overlayView}`}
            role="dialog"
            aria-modal="true"
            aria-label={overlayView}
            onClick={(event) => event.stopPropagation()}
          >
            <div className="fb-overlay-head modal-title">
              <div>
                <span className="eyebrow">FBCTF OVERLAY</span>
                <h2>{overlayView === "scoreboard" ? "Scoreboard" : overlayView === "account" ? "Account" : "Rules"}</h2>
              </div>
              <button type="button" className="overlay-close" onClick={() => setOverlayView(null)}>Close</button>
            </div>

            {overlayView === "scoreboard" ? (
              <div className="fb-overlay-body">
                <div className="overlay-score-summary">
                  <article>
                    <span>Selected Team</span>
                    <strong>{selectedTeam?.name ?? "none"}</strong>
                    <small>{selectedLeaderboardEntry ? `rank ${selectedLeaderboardEntry.rank} · ${selectedLeaderboardEntry.totalScore} pts` : "leaderboard pending"}</small>
                  </article>
                  <article>
                    <span>Lead</span>
                    <strong>{leaderEntry?.teamName ?? "pending"}</strong>
                    <small>{leaderEntry ? `${leaderEntry.totalScore} pts` : "leader data unavailable"}</small>
                  </article>
                  <article>
                    <span>Projected Swing</span>
                    <strong>{projectedRank != null ? `#${projectedRank}` : "pending"}</strong>
                    <small>{projectedTeamScore != null ? `${projectedTeamScore} pts · ${projectedSwingLabel}` : "calculated when a challenge is selected"}</small>
                  </article>
                </div>
                <div className="overlay-scoreboard-list">
                  {expandedLeaderboard.map((entry) => (
                    <button
                      key={`overlay-leader-${entry.teamId}`}
                      type="button"
                      className={`overlay-scoreboard-row ${entry.teamId === selectedTeamId ? "active" : ""}`}
                      onClick={() => {
                        setSelectedTeamId(entry.teamId);
                        setOverlayView(null);
                      }}
                    >
                      <span>#{entry.rank}</span>
                      <strong>{entry.teamName}</strong>
                      <em>{entry.totalScore} pts</em>
                    </button>
                  ))}
                </div>
              </div>
            ) : null}

            {overlayView === "account" ? (
              <div className="fb-overlay-body">
                <div className="overlay-account-grid">
                  <article>
                    <span>Session User</span>
                    <strong>{user?.username ?? "guest"}</strong>
                    <small>{user ? roleLabel(user.role) : "login required"}</small>
                  </article>
                  <article>
                    <span>Connected Arena</span>
                    <strong>{competition?.title ?? "none"}</strong>
                    <small>{selectedCompetitionId ? `competition #${selectedCompetitionId}` : "competition pending"}</small>
                  </article>
                  <article>
                    <span>Selected Team</span>
                    <strong>{selectedTeam?.name ?? "none"}</strong>
                    <small>{selectedTeam ? `${selectedTeam.totalScore} pts` : "select a team first"}</small>
                  </article>
                </div>
                <div className="overlay-action-row">
                  <button type="button" className="ghost-button" onClick={() => { focusArenaSection("arena-intel"); setOverlayView(null); }}>Open Intel</button>
                  <button type="button" className="ghost-button" onClick={() => { focusArenaSection("arena-feed"); setOverlayView(null); }}>Open Briefing</button>
                  <button type="button" className="ghost-button" onClick={() => { focusArenaSection("ops-console"); setOverlayView(null); }} disabled={!hasStaffWorkspace}>Open Ops Console</button>
                </div>
              </div>
            ) : null}

            {overlayView === "rules" ? (
              <div className="fb-overlay-body">
                <div className="overlay-rules-callout">
                  <strong>{competition?.title ?? "Arena Rules"}</strong>
                  <span>{competition ? `${competition.slug} · ${competition.mode}` : "Rules summary for the currently selected arena."}</span>
                </div>
                <div className="overlay-rules-list">
                  {arenaRules.map((rule) => (
                    <article key={rule} className="overlay-rule-card">
                      <span>Rule</span>
                      <strong>{rule}</strong>
                    </article>
                  ))}
                </div>
              </div>
            ) : null}
          </section>
        </div>
      ) : null}

      {loading ? <div className="loading-curtain">Loading session and competition data...</div> : null}
    </main>
  );
}
