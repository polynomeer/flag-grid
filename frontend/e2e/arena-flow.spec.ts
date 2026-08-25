import { expect, request, test } from "@playwright/test";

type SeedCompetition = {
  title: string;
  challengeTitle: string;
  flag: string;
};

const backendBaseURL = process.env.BACKEND_BASE_URL ?? "http://localhost:8080";

async function seedCompetition(): Promise<SeedCompetition> {
  const api = await request.newContext({
    baseURL: backendBaseURL,
    extraHTTPHeaders: {
      "Content-Type": "application/json",
    },
  });

  const suffix = Date.now().toString(36);
  const competitionSlug = `e2e-${suffix}`;
  const competitionTitle = `E2E Arena ${suffix}`;
  const challengeTitle = `Warmup ${suffix}`;
  const challengeSlug = `warmup-${suffix}`;
  const flag = `FLAG{e2e-${suffix}}`;

  const loginResponse = await api.post("/api/v1/auth/login", {
    data: { username: "admin", password: "admin123!" },
  });
  expect(loginResponse.ok()).toBeTruthy();

  const competitionResponse = await api.post("/api/v1/competitions", {
    data: {
      slug: competitionSlug,
      title: competitionTitle,
      mode: "JEOPARDY",
    },
  });
  expect(competitionResponse.ok()).toBeTruthy();
  const competition = (await competitionResponse.json()) as { id: number };

  const challengeResponse = await api.post(`/api/v1/competitions/${competition.id}/challenges`, {
    data: {
      slug: challengeSlug,
      title: challengeTitle,
      category: "misc",
      bodyMarkdown: "Playwright seeded challenge",
      score: 100,
      flag,
      hints: [],
    },
  });
  expect(challengeResponse.ok()).toBeTruthy();
  const challenge = (await challengeResponse.json()) as { id: number };

  const readyResponse = await api.post(`/api/v1/competitions/${competition.id}/transitions`, {
    data: { targetStatus: "READY" },
  });
  expect(readyResponse.ok()).toBeTruthy();

  const runningResponse = await api.post(`/api/v1/competitions/${competition.id}/transitions`, {
    data: { targetStatus: "RUNNING" },
  });
  expect(runningResponse.ok()).toBeTruthy();

  const openResponse = await api.post(
    `/api/v1/competitions/${competition.id}/challenges/${challenge.id}/transitions`,
    {
      data: { targetStatus: "OPEN" },
    },
  );
  expect(openResponse.ok()).toBeTruthy();

  await api.dispose();

  return {
    title: competitionTitle,
    challengeTitle,
    flag,
  };
}

test("player can solve a seeded challenge from the arena UI", async ({ page }) => {
  const seeded = await seedCompetition();
  const teamName = `e2e-team-${Date.now().toString(36)}`;

  await page.goto("/");

  await page.getByTestId("competition-list").waitFor();
  await page
    .locator('[data-testid^="competition-chip-"]')
    .filter({ hasText: seeded.title })
    .first()
    .click();

  await expect(page.getByTestId("competition-title")).toHaveText(seeded.title);

  await page.getByTestId("login-username").fill("player");
  await page.getByTestId("login-password").fill("player123!");
  await page.getByTestId("login-submit").click();

  await page.getByTestId("team-name-input").fill(teamName);
  await page.getByTestId("team-create-submit").click();

  await expect(page.getByTestId("team-list")).toContainText(teamName);

  await page
    .locator('[data-testid^="challenge-card-"]')
    .filter({ hasText: seeded.challengeTitle })
    .first()
    .click();

  await page.getByTestId("flag-input").fill(seeded.flag);
  await page.getByTestId("flag-submit-button").click();

  await expect(page.getByTestId("submission-state")).toContainText("정답 처리 완료");
  await expect(page.getByTestId("leaderboard")).toContainText(teamName);
  await expect(page.getByTestId("leaderboard")).toContainText("100 pts");
});
