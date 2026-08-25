package io.flaggrid

import io.flaggrid.integration.application.EventStreamService
import io.flaggrid.integration.infrastructure.OutboxEventEntity
import io.flaggrid.integration.infrastructure.OutboxEventRepository
import org.hamcrest.Matchers.equalTo
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockHttpSession
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@SpringBootTest
@AutoConfigureMockMvc
class FlagGridApplicationTests {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var outboxEventRepository: OutboxEventRepository

    @Autowired
    private lateinit var eventStreamService: EventStreamService

    private fun login(username: String, password: String): MockHttpSession =
        mockMvc.perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"username":"$username","password":"$password"}""")
        )
            .andExpect(status().isOk)
            .andReturn()
            .request
            .session as MockHttpSession

    private fun openChallenge(competitionId: String, challengeId: String, adminSession: MockHttpSession) {
        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$challengeId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"OPEN"}""")
        ).andExpect(status().isOk)
    }

    @Test
    fun `health endpoint returns service status`() {
        mockMvc.perform(get("/api/v1/health"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status", equalTo("UP")))
            .andExpect(jsonPath("$.service", equalTo("flaggrid-api")))
    }

    @Test
    fun `competition challenge and submission flow works`() {
        val adminSession = login("admin", "admin123!")
        val playerSession = login("player", "player123!")

        val competitionResponse = mockMvc.perform(
            post("/api/v1/competitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "slug": "summer-ctf",
                      "title": "Summer CTF",
                      "mode": "JEOPARDY"
                    }
                    """.trimIndent()
                )
        )
            .andExpect(status().isCreated)
            .andReturn()
            .response
            .contentAsString

        val competitionId = Regex("\"id\":(\\d+)").find(competitionResponse)!!.groupValues[1]

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"READY"}""")
        ).andExpect(status().isOk)

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"RUNNING"}""")
        ).andExpect(status().isOk)

        val teamResponse = mockMvc.perform(
            post("/api/v1/competitions/$competitionId/teams")
                .session(playerSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"name":"red-team"}""")
        )
            .andExpect(status().isCreated)
            .andReturn()
            .response
            .contentAsString

        val teamId = Regex("\"id\":(\\d+)").find(teamResponse)!!.groupValues[1]

        val challengeResponse = mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "slug": "hello-flag",
                      "title": "Hello Flag",
                      "category": "misc",
                      "bodyMarkdown": "Find the flag",
                      "score": 100,
                      "flag": "FLAG{hello}"
                    }
                    """.trimIndent()
                )
        )
            .andExpect(status().isCreated)
            .andReturn()
            .response
            .contentAsString

        val challengeId = Regex("\"id\":(\\d+)").find(challengeResponse)!!.groupValues[1]
        openChallenge(competitionId, challengeId, adminSession)

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$challengeId/submissions")
                .session(playerSession)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "92e0318a-9f85-4b04-a0be-338435558022")
                .content(
                    """
                    {
                      "teamId": $teamId,
                      "flag": "FLAG{hello}"
                    }
                    """.trimIndent()
                )
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.result", equalTo("CORRECT")))
            .andExpect(jsonPath("$.awardedScore", equalTo(100)))
    }

    @Test
    fun `duplicate solve with different idempotency key returns conflict`() {
        val adminSession = login("admin", "admin123!")
        val playerSession = login("player", "player123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"autumn-ctf","title":"Autumn CTF","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"READY"}""")
        ).andExpect(status().isOk)

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"RUNNING"}""")
        ).andExpect(status().isOk)

        val teamId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/teams")
                    .session(playerSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"name":"blue-team"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val challengeId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/challenges")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"warmup","title":"Warmup","category":"misc","bodyMarkdown":"body","score":50,"flag":"FLAG{warmup}"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]
        openChallenge(competitionId, challengeId, adminSession)

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$challengeId/submissions")
                .session(playerSession)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "3b4a741f-0ba1-4020-a36d-c87fdb676ef1")
                .content("""{"teamId":$teamId,"flag":"FLAG{warmup}"}""")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.result", equalTo("CORRECT")))

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$challengeId/submissions")
                .session(playerSession)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "7c0e1bf0-b9b0-4d31-a065-248f3abf4d2b")
                .content("""{"teamId":$teamId,"flag":"FLAG{warmup}"}""")
        )
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.code", equalTo("SUBMISSION-003")))
    }

    @Test
    fun `invalid idempotency key returns bad request`() {
        val adminSession = login("admin", "admin123!")
        val playerSession = login("player", "player123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"invalid-key-ctf","title":"Invalid Key CTF","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"READY"}""")
        ).andExpect(status().isOk)

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"RUNNING"}""")
        ).andExpect(status().isOk)

        val teamId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/teams")
                    .session(playerSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"name":"invalid-key-team"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val challengeId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/challenges")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"invalid-key-flag","title":"Invalid Key Flag","category":"misc","bodyMarkdown":"body","score":10,"flag":"FLAG{invalid}"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]
        openChallenge(competitionId, challengeId, adminSession)

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$challengeId/submissions")
                .session(playerSession)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "not-a-uuid")
                .content("""{"teamId":$teamId,"flag":"FLAG{invalid}"}""")
        )
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.code", equalTo("SUBMISSION-400")))
    }

    @Test
    fun `concurrent duplicate solve returns conflict instead of server error`() {
        val adminSession = login("admin", "admin123!")
        val playerSession = login("player", "player123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"race-ctf","title":"Race CTF","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"READY"}""")
        ).andExpect(status().isOk)

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"RUNNING"}""")
        ).andExpect(status().isOk)

        val teamId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/teams")
                    .session(playerSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"name":"race-team"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val challengeId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/challenges")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"race-flag","title":"Race Flag","category":"misc","bodyMarkdown":"body","score":75,"flag":"FLAG{race}"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]
        openChallenge(competitionId, challengeId, adminSession)

        val startLatch = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        try {
            val futures = listOf(
                executor.submit<Int> {
                    startLatch.await(5, TimeUnit.SECONDS)
                    mockMvc.perform(
                        post("/api/v1/competitions/$competitionId/challenges/$challengeId/submissions")
                            .session(playerSession)
                            .contentType(MediaType.APPLICATION_JSON)
                            .header("Idempotency-Key", "a13d9b5d-3d8a-4e61-a779-276e146d7d01")
                            .content("""{"teamId":$teamId,"flag":"FLAG{race}"}""")
                    ).andReturn().response.status
                },
                executor.submit<Int> {
                    startLatch.await(5, TimeUnit.SECONDS)
                    mockMvc.perform(
                        post("/api/v1/competitions/$competitionId/challenges/$challengeId/submissions")
                            .session(playerSession)
                            .contentType(MediaType.APPLICATION_JSON)
                            .header("Idempotency-Key", "4cb7e9d0-14c0-4e31-b753-f4dfd5f684f1")
                            .content("""{"teamId":$teamId,"flag":"FLAG{race}"}""")
                    ).andReturn().response.status
                },
            )
            startLatch.countDown()

            val statuses = futures.map { it.get(5, TimeUnit.SECONDS) }.sorted()
            check(statuses == listOf(200, 409)) {
                "expected one success and one conflict, but got $statuses"
            }
        } finally {
            executor.shutdownNow()
        }

        mockMvc.perform(get("/api/v1/competitions/$competitionId/leaderboard"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items[0].teamName", equalTo("race-team")))
            .andExpect(jsonPath("$.items[0].totalScore", equalTo(75)))
    }

    @Test
    fun `leaderboard is sorted by total score descending`() {
        val adminSession = login("admin", "admin123!")
        val playerSession = login("player", "player123!")
        val player2Session = login("player2", "player2123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"winter-ctf","title":"Winter CTF","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"READY"}""")
        ).andExpect(status().isOk)

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"RUNNING"}""")
        ).andExpect(status().isOk)

        val alphaId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/teams")
                    .session(playerSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"name":"alpha"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val betaId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/teams")
                    .session(player2Session)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"name":"beta"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val easyId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/challenges")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"easy","title":"Easy","category":"misc","bodyMarkdown":"body","score":50,"flag":"FLAG{easy}"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]
        openChallenge(competitionId, easyId, adminSession)

        val hardId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/challenges")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"hard","title":"Hard","category":"misc","bodyMarkdown":"body","score":150,"flag":"FLAG{hard}"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]
        openChallenge(competitionId, hardId, adminSession)

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$easyId/submissions")
                .session(playerSession)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "5f433bb8-fadf-4e46-aa47-f8cfa0213349")
                .content("""{"teamId":$alphaId,"flag":"FLAG{easy}"}""")
        ).andExpect(status().isOk)

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$hardId/submissions")
                .session(playerSession)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "7b289cc1-a267-4797-9fb7-d51e5103d2ff")
                .content("""{"teamId":$betaId,"flag":"FLAG{hard}"}""")
        ).andExpect(status().isOk)

        mockMvc.perform(get("/api/v1/competitions/$competitionId/leaderboard"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items[0].teamName", equalTo("beta")))
            .andExpect(jsonPath("$.items[0].totalScore", equalTo(150)))
            .andExpect(jsonPath("$.items[1].teamName", equalTo("alpha")))
            .andExpect(jsonPath("$.items[1].totalScore", equalTo(50)))
    }

    @Test
    fun `team creator becomes owner and another player can join`() {
        val adminSession = login("admin", "admin123!")
        val playerSession = login("player", "player123!")
        val player2Session = login("player2", "player2123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"members-ctf","title":"Members CTF","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val teamId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/teams")
                    .session(playerSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"name":"squad"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(get("/api/v1/competitions/$competitionId/teams/$teamId/members"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items[0].username", equalTo("player")))
            .andExpect(jsonPath("$.items[0].role", equalTo("OWNER")))

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/teams/$teamId/members")
                .session(player2Session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{}""")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.username", equalTo("player2")))
            .andExpect(jsonPath("$.role", equalTo("MEMBER")))

        mockMvc.perform(get("/api/v1/competitions/$competitionId/teams/$teamId/members"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items[1].username", equalTo("player2")))
            .andExpect(jsonPath("$.items[1].role", equalTo("MEMBER")))
    }

    @Test
    fun `user cannot join two teams in one competition`() {
        val adminSession = login("admin", "admin123!")
        val playerSession = login("player", "player123!")
        val player2Session = login("player2", "player2123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"roster-ctf","title":"Roster CTF","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val alphaId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/teams")
                    .session(playerSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"name":"alpha-roster"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val betaId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/teams")
                    .session(player2Session)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"name":"beta-roster"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/teams/$alphaId/members")
                .session(player2Session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{}""")
        )
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.code", equalTo("TEAM-002")))

        mockMvc.perform(get("/api/v1/competitions/$competitionId/teams/$betaId/members"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items[0].username", equalTo("player2")))
    }

    @Test
    fun `hint unlock deducts score and stays idempotent`() {
        val adminSession = login("admin", "admin123!")
        val playerSession = login("player", "player123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"hint-ctf","title":"Hint CTF","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"READY"}""")
        ).andExpect(status().isOk)

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"RUNNING"}""")
        ).andExpect(status().isOk)

        val teamId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/teams")
                    .session(playerSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"name":"delta"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val scoringChallengeId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/challenges")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"score-source","title":"Score Source","category":"misc","bodyMarkdown":"body","score":100,"flag":"FLAG{score}"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val hintedChallengeResponse = mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "slug":"hinted",
                      "title":"Hinted",
                      "category":"misc",
                      "bodyMarkdown":"body",
                      "score":50,
                      "flag":"FLAG{hinted}",
                      "hints":[
                        {
                          "title":"Needle",
                          "bodyMarkdown":"Look near the entrypoint",
                          "cost":30
                        }
                      ]
                    }
                    """.trimIndent()
                )
        )
            .andExpect(status().isCreated)
            .andExpect(jsonPath("$.hints[0].unlocked", equalTo(false)))
            .andExpect(jsonPath("$.hints[0].bodyMarkdown").doesNotExist())
            .andReturn()
            .response
            .contentAsString

        val hintedChallengeId = Regex("\"id\":(\\d+)").find(hintedChallengeResponse)!!.groupValues[1]
        val hintId = Regex("\"hints\":\\[\\{\"id\":(\\d+)").find(hintedChallengeResponse)!!.groupValues[1]
        openChallenge(competitionId, scoringChallengeId, adminSession)
        openChallenge(competitionId, hintedChallengeId, adminSession)

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$scoringChallengeId/submissions")
                .session(playerSession)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "4f31ca43-1fc4-4e39-977f-93df62307f72")
                .content("""{"teamId":$teamId,"flag":"FLAG{score}"}""")
        ).andExpect(status().isOk)

        mockMvc.perform(get("/api/v1/competitions/$competitionId/challenges/$hintedChallengeId"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.hints[0].unlocked", equalTo(false)))
            .andExpect(jsonPath("$.hints[0].bodyMarkdown").doesNotExist())

        mockMvc.perform(get("/api/v1/competitions/$competitionId/challenges/$hintedChallengeId").session(playerSession))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.hints[0].unlocked", equalTo(false)))
            .andExpect(jsonPath("$.hints[0].bodyMarkdown").doesNotExist())

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$hintedChallengeId/hints/$hintId/unlock")
                .session(playerSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"teamId":$teamId}""")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.hintId", equalTo(hintId.toInt())))
            .andExpect(jsonPath("$.cost", equalTo(30)))
            .andExpect(jsonPath("$.unlocked", equalTo(true)))
            .andExpect(jsonPath("$.totalScore", equalTo(70)))
            .andExpect(jsonPath("$.bodyMarkdown", equalTo("Look near the entrypoint")))

        mockMvc.perform(get("/api/v1/competitions/$competitionId/challenges/$hintedChallengeId").session(playerSession))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.hints[0].unlocked", equalTo(true)))
            .andExpect(jsonPath("$.hints[0].bodyMarkdown", equalTo("Look near the entrypoint")))

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$hintedChallengeId/hints/$hintId/unlock")
                .session(playerSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"teamId":$teamId}""")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.totalScore", equalTo(70)))

        mockMvc.perform(get("/api/v1/competitions/$competitionId/leaderboard"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items[0].teamName", equalTo("delta")))
            .andExpect(jsonPath("$.items[0].totalScore", equalTo(70)))
    }

    @Test
    fun `hint unlock is rejected when team score is insufficient`() {
        val adminSession = login("admin", "admin123!")
        val playerSession = login("player", "player123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"poor-ctf","title":"Poor CTF","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val teamId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/teams")
                    .session(playerSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"name":"epsilon"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val challengeResponse = mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "slug":"expensive-hint",
                      "title":"Expensive Hint",
                      "category":"misc",
                      "bodyMarkdown":"body",
                      "score":10,
                      "flag":"FLAG{expensive}",
                      "hints":[
                        {
                          "title":"Costly",
                          "bodyMarkdown":"too expensive",
                          "cost":20
                        }
                      ]
                    }
                    """.trimIndent()
                )
        )
            .andExpect(status().isCreated)
            .andReturn()
            .response
            .contentAsString

        val challengeId = Regex("\"id\":(\\d+)").find(challengeResponse)!!.groupValues[1]
        val hintId = Regex("\"hints\":\\[\\{\"id\":(\\d+)").find(challengeResponse)!!.groupValues[1]
        openChallenge(competitionId, challengeId, adminSession)

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$challengeId/hints/$hintId/unlock")
                .session(playerSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"teamId":$teamId}""")
        )
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.code", equalTo("HINT-001")))
    }

    @Test
    fun `submission is rejected when competition is not running`() {
        val adminSession = login("admin", "admin123!")
        val playerSession = login("player", "player123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"draft-submit","title":"Draft Submit","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val teamId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/teams")
                    .session(playerSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"name":"theta"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val challengeId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/challenges")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"draft-flag","title":"Draft Flag","category":"misc","bodyMarkdown":"body","score":30,"flag":"FLAG{draft}"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]
        openChallenge(competitionId, challengeId, adminSession)

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$challengeId/submissions")
                .session(playerSession)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "60d38754-5ce5-427a-b475-0045f8fcc9a5")
                .content("""{"teamId":$teamId,"flag":"FLAG{draft}"}""")
        )
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.code", equalTo("SUBMISSION-001")))
    }

    @Test
    fun `admin can transition competition through allowed states`() {
        val adminSession = login("admin", "admin123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"state-ctf","title":"State CTF","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"READY"}""")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status", equalTo("READY")))

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"RUNNING"}""")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status", equalTo("RUNNING")))

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"FROZEN"}""")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status", equalTo("FROZEN")))
    }

    @Test
    fun `admin can transition challenge from draft to open to closed`() {
        val adminSession = login("admin", "admin123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"challenge-state","title":"Challenge State","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val challengeId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/challenges")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"stateful","title":"Stateful","category":"misc","bodyMarkdown":"body","score":10,"flag":"FLAG{stateful}"}""")
            ).andExpect(status().isCreated).andExpect(jsonPath("$.status", equalTo("DRAFT"))).andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$challengeId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"OPEN"}""")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status", equalTo("OPEN")))

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$challengeId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"CLOSED"}""")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status", equalTo("CLOSED")))
    }

    @Test
    fun `admin can fully update draft challenge`() {
        val adminSession = login("admin", "admin123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"draft-edit","title":"Draft Edit","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val challengeId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/challenges")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"old-slug","title":"Old Title","category":"misc","bodyMarkdown":"old body","score":10,"flag":"FLAG{old}","hints":[{"title":"old hint","bodyMarkdown":"old hint body","cost":5}]}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(
            patch("/api/v1/competitions/$competitionId/challenges/$challengeId")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"slug":"new-slug","title":"New Title","category":"crypto","bodyMarkdown":"new body","score":200,"flag":"FLAG{new}","hints":[{"title":"new hint","bodyMarkdown":"new hint body","cost":15}]}""")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.slug", equalTo("new-slug")))
            .andExpect(jsonPath("$.title", equalTo("New Title")))
            .andExpect(jsonPath("$.category", equalTo("crypto")))
            .andExpect(jsonPath("$.bodyMarkdown", equalTo("new body")))
            .andExpect(jsonPath("$.score", equalTo(200)))
            .andExpect(jsonPath("$.hints[0].title", equalTo("new hint")))
            .andExpect(jsonPath("$.hints[0].cost", equalTo(15)))
    }

    @Test
    fun `published challenge only allows content updates`() {
        val adminSession = login("admin", "admin123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"published-edit","title":"Published Edit","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val challengeId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/challenges")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"stable","title":"Stable","category":"misc","bodyMarkdown":"old body","score":30,"flag":"FLAG{stable}","hints":[{"title":"hint","bodyMarkdown":"hint body","cost":10}]}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]
        openChallenge(competitionId, challengeId, adminSession)

        mockMvc.perform(
            patch("/api/v1/competitions/$competitionId/challenges/$challengeId")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"slug":"stable","title":"Stable 2","category":"reversing","bodyMarkdown":"new body","score":30,"flag":"","hints":[{"title":"hint","bodyMarkdown":"hint body","cost":10}]}""")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.title", equalTo("Stable 2")))
            .andExpect(jsonPath("$.category", equalTo("reversing")))
            .andExpect(jsonPath("$.bodyMarkdown", equalTo("new body")))
            .andExpect(jsonPath("$.score", equalTo(30)))

        mockMvc.perform(
            patch("/api/v1/competitions/$competitionId/challenges/$challengeId")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"slug":"changed-slug","title":"Stable 2","category":"reversing","bodyMarkdown":"new body","score":30,"flag":"FLAG{stable}","hints":[{"title":"hint","bodyMarkdown":"hint body","cost":10}]}""")
        )
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.code", equalTo("CHALLENGE-003")))

        mockMvc.perform(
            patch("/api/v1/competitions/$competitionId/challenges/$challengeId")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"slug":"stable","title":"Stable 2","category":"reversing","bodyMarkdown":"new body","score":30,"flag":"FLAG{changed}","hints":[{"title":"hint","bodyMarkdown":"hint body","cost":10}]}""")
        )
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.code", equalTo("CHALLENGE-003")))

        mockMvc.perform(
            patch("/api/v1/competitions/$competitionId/challenges/$challengeId")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"slug":"stable","title":"Stable 2","category":"reversing","bodyMarkdown":"new body","score":30,"flag":"FLAG{stable}","hints":[{"title":"hint changed","bodyMarkdown":"hint body","cost":10}]}""")
        )
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.code", equalTo("CHALLENGE-003")))
    }

    @Test
    fun `challenge publish is rejected when attachment content is missing`() {
        val adminSession = login("admin", "admin123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"publish-guard","title":"Publish Guard","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val challengeId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/challenges")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"attachment-guard","title":"Attachment Guard","category":"misc","bodyMarkdown":"body","score":10,"flag":"FLAG{guard}"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$challengeId/attachments")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"fileName":"guide.pdf","storageKey":"attachments/$challengeId/guide.pdf","contentType":"application/pdf","sizeBytes":128}""")
        )
            .andExpect(status().isOk)

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$challengeId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"OPEN"}""")
        )
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.code", equalTo("CHALLENGE-005")))
    }

    @Test
    fun `participant cannot update challenge`() {
        val adminSession = login("admin", "admin123!")
        val playerSession = login("player", "player123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"forbidden-edit","title":"Forbidden Edit","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val challengeId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/challenges")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"sealed","title":"Sealed","category":"misc","bodyMarkdown":"body","score":10,"flag":"FLAG{sealed}"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(
            patch("/api/v1/competitions/$competitionId/challenges/$challengeId")
                .session(playerSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"slug":"sealed","title":"Nope","category":"misc","bodyMarkdown":"body","score":10,"flag":"FLAG{sealed}","hints":[]}""")
        )
            .andExpect(status().isForbidden)
            .andExpect(jsonPath("$.code", equalTo("AUTH-003")))
    }

    @Test
    fun `admin can add attachment metadata to draft challenge`() {
        val adminSession = login("admin", "admin123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"attachments","title":"Attachments","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val challengeId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/challenges")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"artifact","title":"Artifact","category":"misc","bodyMarkdown":"body","score":10,"flag":"FLAG{artifact}"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$challengeId/attachments")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"fileName":"artifact.zip","storageKey":"competitions/$competitionId/challenges/$challengeId/artifact.zip","contentType":"application/zip","sizeBytes":2048}""")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.attachments.length()", equalTo(1)))
            .andExpect(jsonPath("$.attachments[0].fileName", equalTo("artifact.zip")))
            .andExpect(jsonPath("$.attachments[0].contentType", equalTo("application/zip")))
            .andExpect(jsonPath("$.attachments[0].sizeBytes", equalTo(2048)))
    }

    @Test
    fun `admin can upload attachment content and fetch it with a download ticket`() {
        val adminSession = login("admin", "admin123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"attachment-bytes","title":"Attachment Bytes","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val challengeId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/challenges")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"pcap","title":"PCAP","category":"forensics","bodyMarkdown":"body","score":25,"flag":"FLAG{pcap}"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val uploadSessionResponse = mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$challengeId/attachment-upload-sessions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"fileName":"trace.bin","contentType":"application/octet-stream","sizeBytes":4}""")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.method", equalTo("PUT")))
            .andReturn()
            .response
            .contentAsString

        val uploadUrl = Regex("\"uploadUrl\":\"([^\"]+)\"").find(uploadSessionResponse)!!.groupValues[1]
        val completionUrl = Regex("\"completionUrl\":\"([^\"]+)\"").find(uploadSessionResponse)!!.groupValues[1]
        mockMvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(uploadUrl)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .content(byteArrayOf(1, 2, 3, 4))
        )
            .andExpect(status().isNoContent)

        val attachmentResponse = mockMvc.perform(
            post(completionUrl).session(adminSession)
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.fileName", equalTo("trace.bin")))
            .andExpect(jsonPath("$.sizeBytes", equalTo(4)))
            .andReturn()
            .response
            .contentAsString

        val attachmentId = Regex("\"id\":(\\d+)").find(attachmentResponse)!!.groupValues[1]
        openChallenge(competitionId, challengeId, adminSession)

        val downloadTicketResponse = mockMvc.perform(
            get("/api/v1/competitions/$competitionId/challenges/$challengeId/attachments/$attachmentId/download-ticket")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.fileName", equalTo("trace.bin")))
            .andReturn()
            .response
            .contentAsString

        val downloadUrl = Regex("\"downloadUrl\":\"([^\"]+)\"").find(downloadTicketResponse)!!.groupValues[1]
        mockMvc.perform(get(downloadUrl))
            .andExpect(status().isOk)
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().bytes(byteArrayOf(1, 2, 3, 4)))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Content-Type", "application/octet-stream"))
    }

    @Test
    fun `published challenge rejects attachment metadata changes`() {
        val adminSession = login("admin", "admin123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"published-attachments","title":"Published Attachments","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val challengeId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/challenges")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"published-artifact","title":"Published Artifact","category":"misc","bodyMarkdown":"body","score":10,"flag":"FLAG{published}"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]
        openChallenge(competitionId, challengeId, adminSession)

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$challengeId/attachments")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"fileName":"artifact.zip","storageKey":"competitions/$competitionId/challenges/$challengeId/artifact.zip","contentType":"application/zip","sizeBytes":2048}""")
        )
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.code", equalTo("CHALLENGE-004")))
    }

    @Test
    fun `draft challenge is hidden from public but visible to admin`() {
        val adminSession = login("admin", "admin123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"draft-visibility","title":"Draft Visibility","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val draftChallengeId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/challenges")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"hidden","title":"Hidden","category":"misc","bodyMarkdown":"body","score":10,"flag":"FLAG{hidden}"}""")
            ).andExpect(status().isCreated).andExpect(jsonPath("$.status", equalTo("DRAFT"))).andReturn().response.contentAsString
        )!!.groupValues[1]

        val openChallengeId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/challenges")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"visible","title":"Visible","category":"misc","bodyMarkdown":"body","score":20,"flag":"FLAG{visible}"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]
        openChallenge(competitionId, openChallengeId, adminSession)

        mockMvc.perform(get("/api/v1/competitions/$competitionId/challenges"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items.length()", equalTo(1)))
            .andExpect(jsonPath("$.items[0].id", equalTo(openChallengeId.toInt())))

        mockMvc.perform(get("/api/v1/competitions/$competitionId/challenges/$draftChallengeId"))
            .andExpect(status().isNotFound)
            .andExpect(jsonPath("$.code", equalTo("CHALLENGE-404")))

        mockMvc.perform(get("/api/v1/competitions/$competitionId/challenges").session(adminSession))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items.length()", equalTo(2)))

        mockMvc.perform(get("/api/v1/competitions/$competitionId/challenges/$draftChallengeId").session(adminSession))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status", equalTo("DRAFT")))
    }

    @Test
    fun `invalid challenge transition is rejected`() {
        val adminSession = login("admin", "admin123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"bad-challenge-state","title":"Bad Challenge State","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val challengeId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/challenges")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"bad-stateful","title":"Bad Stateful","category":"misc","bodyMarkdown":"body","score":10,"flag":"FLAG{bad}"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$challengeId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"CLOSED"}""")
        )
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.code", equalTo("CHALLENGE-001")))
    }

    @Test
    fun `invalid competition transition is rejected`() {
        val adminSession = login("admin", "admin123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"invalid-state-ctf","title":"Invalid State CTF","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"RUNNING"}""")
        )
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.code", equalTo("COMPETITION-001")))
    }

    @Test
    fun `unauthenticated write request is rejected`() {
        mockMvc.perform(
            post("/api/v1/competitions")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"slug":"blocked","title":"Blocked","mode":"JEOPARDY"}""")
        )
            .andExpect(status().isUnauthorized)
            .andExpect(jsonPath("$.code", equalTo("AUTH-002")))
    }

    @Test
    fun `player cannot create challenges`() {
        val adminSession = login("admin", "admin123!")
        val playerSession = login("player", "player123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"secure-ctf","title":"Secure CTF","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges")
                .session(playerSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"slug":"forbidden","title":"Forbidden","category":"misc","bodyMarkdown":"body","score":10,"flag":"FLAG{nope}"}""")
        )
            .andExpect(status().isForbidden)
            .andExpect(jsonPath("$.code", equalTo("AUTH-003")))
    }

    @Test
    fun `author can manage draft challenges but cannot operate competition`() {
        val adminSession = login("admin", "admin123!")
        val authorSession = login("author", "author123!")
        val playerSession = login("player", "player123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"author-scope","title":"Author Scope","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val challengeBody = mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges")
                .session(authorSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"slug":"author-draft","title":"Author Draft","category":"misc","bodyMarkdown":"draft body","score":30,"flag":"FLAG{author}"}""")
        )
            .andExpect(status().isCreated)
            .andExpect(jsonPath("$.status", equalTo("DRAFT")))
            .andReturn()
            .response
            .contentAsString

        val challengeId = Regex("\"id\":(\\d+)").find(challengeBody)!!.groupValues[1]

        mockMvc.perform(get("/api/v1/competitions/$competitionId/challenges").session(authorSession))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items[0].slug", equalTo("author-draft")))

        mockMvc.perform(get("/api/v1/competitions/$competitionId/challenges"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items").isEmpty)

        mockMvc.perform(get("/api/v1/competitions/$competitionId/challenges/$challengeId").session(authorSession))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.slug", equalTo("author-draft")))

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$challengeId/transitions")
                .session(authorSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"OPEN"}""")
        ).andExpect(status().isOk)

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/transitions")
                .session(authorSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"READY"}""")
        )
            .andExpect(status().isForbidden)
            .andExpect(jsonPath("$.code", equalTo("AUTH-003")))

        mockMvc.perform(
            post("/api/v1/admin/score-adjustments")
                .session(authorSession)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "3bf85fd1-1d5c-40fd-9dc6-439a70067e87")
                .content("""{"competitionId":$competitionId,"teamId":1,"points":5,"reason":"forbidden"}""")
        )
            .andExpect(status().isForbidden)
            .andExpect(jsonPath("$.code", equalTo("AUTH-003")))

        mockMvc.perform(get("/api/v1/competitions/$competitionId/challenges/$challengeId").session(playerSession))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.slug", equalTo("author-draft")))
    }

    @Test
    fun `operator can run competition operations but cannot use import export`() {
        val adminSession = login("admin", "admin123!")
        val operatorSession = login("operator", "operator123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"operator-scope","title":"Operator Scope","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/transitions")
                .session(operatorSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"READY"}""")
        ).andExpect(status().isOk)

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/announcements")
                .session(operatorSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"title":"Operator Notice","bodyMarkdown":"ops"}""")
        )
            .andExpect(status().isCreated)
            .andExpect(jsonPath("$.authorUsername", equalTo("operator")))

        mockMvc.perform(get("/api/v1/admin/competitions/$competitionId/overview").session(operatorSession))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.competition.slug", equalTo("operator-scope")))

        mockMvc.perform(get("/api/v1/admin/audit-logs").session(operatorSession))
            .andExpect(status().isOk)

        mockMvc.perform(get("/api/v1/admin/competitions/$competitionId/export").session(operatorSession))
            .andExpect(status().isForbidden)
            .andExpect(jsonPath("$.code", equalTo("AUTH-003")))

        mockMvc.perform(
            post("/api/v1/admin/import-jobs")
                .session(operatorSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"bundle":{"exportVersion":"v1","exportedAt":"2026-08-25T00:00:00Z","competition":{"slug":"x","title":"x","mode":"JEOPARDY","startsAt":null,"freezesAt":null,"endsAt":null},"challenges":[],"announcements":[]}}""")
        )
            .andExpect(status().isForbidden)
            .andExpect(jsonPath("$.code", equalTo("AUTH-003")))
    }

    @Test
    fun `player cannot transition competitions`() {
        val adminSession = login("admin", "admin123!")
        val playerSession = login("player", "player123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"admin-only-state","title":"Admin Only State","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/transitions")
                .session(playerSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"READY"}""")
        )
            .andExpect(status().isForbidden)
            .andExpect(jsonPath("$.code", equalTo("AUTH-003")))
    }

    @Test
    fun `admin write operations are recorded in audit logs`() {
        val adminSession = login("admin", "admin123!")

        val competitionResponse = mockMvc.perform(
            post("/api/v1/competitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"slug":"audit-ctf","title":"Audit CTF","mode":"JEOPARDY"}""")
        )
            .andExpect(status().isCreated)
            .andReturn()
            .response
            .contentAsString

        val competitionId = Regex("\"id\":(\\d+)").find(competitionResponse)!!.groupValues[1]

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"READY"}""")
        )
            .andExpect(status().isOk)

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"slug":"audit-challenge","title":"Audit Challenge","category":"misc","bodyMarkdown":"body","score":20,"flag":"FLAG{audit}"}""")
        )
            .andExpect(status().isCreated)
            .andExpect(jsonPath("$.status", equalTo("DRAFT")))

        mockMvc.perform(get("/api/v1/admin/audit-logs").session(adminSession))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items[0].actorUsername", equalTo("admin")))
            .andExpect(jsonPath("$.items[0].action", equalTo("challenge.create")))
            .andExpect(jsonPath("$.items[1].action", equalTo("competition.transition")))
            .andExpect(jsonPath("$.items[2].action", equalTo("competition.create")))
    }

    @Test
    fun `player cannot read audit logs`() {
        val playerSession = login("player", "player123!")

        mockMvc.perform(get("/api/v1/admin/audit-logs").session(playerSession))
            .andExpect(status().isForbidden)
            .andExpect(jsonPath("$.code", equalTo("AUTH-003")))
    }

    @Test
    fun `admin can read competition operations overview`() {
        val adminSession = login("admin", "admin123!")
        val playerSession = login("player", "player123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"ops-overview","title":"Ops Overview","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val teamId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/teams")
                    .session(playerSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"name":"delta"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val openChallengeId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/challenges")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"ops-open","title":"Ops Open","category":"misc","bodyMarkdown":"body","score":50,"flag":"FLAG{ops-open}"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val uploadSessionResponse = mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$openChallengeId/attachment-upload-sessions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"fileName":"open.bin","contentType":"application/octet-stream","sizeBytes":4}""")
        ).andExpect(status().isOk).andReturn().response.contentAsString
        val uploadSessionId = Regex("\"sessionId\":\"([^\"]+)\"").find(uploadSessionResponse)!!.groupValues[1]

        mockMvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/v1/attachment-upload-sessions/$uploadSessionId")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .content(byteArrayOf(1, 2, 3, 4))
        ).andExpect(status().isNoContent)

        mockMvc.perform(
            post("/api/v1/attachment-upload-sessions/$uploadSessionId/complete")
                .session(adminSession)
        ).andExpect(status().isOk)

        val draftChallengeId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/challenges")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"ops-draft","title":"Ops Draft","category":"misc","bodyMarkdown":"body","score":25,"flag":"FLAG{ops-draft}"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$draftChallengeId/attachments")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"fileName":"pending.bin","storageKey":"pending/$draftChallengeId.bin","contentType":"application/octet-stream","sizeBytes":8}""")
        ).andExpect(status().isOk)

        openChallenge(competitionId, openChallengeId, adminSession)

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"READY"}""")
        ).andExpect(status().isOk)

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"RUNNING"}""")
        ).andExpect(status().isOk)

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$openChallengeId/submissions")
                .session(playerSession)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "a7fe54f7-7d55-4ffd-ae31-62151aa9b9d8")
                .content("""{"teamId":$teamId,"flag":"FLAG{ops-open}"}""")
        ).andExpect(status().isOk)

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/announcements")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"title":"Ops Notice","bodyMarkdown":"summary"}""")
        ).andExpect(status().isCreated)

        mockMvc.perform(
            post("/api/v1/admin/score-adjustments")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "d98fe29f-708e-4ed9-b1bd-47aa4e87a379")
                .content("""{"competitionId":$competitionId,"teamId":$teamId,"points":15,"reason":"ops bonus"}""")
        ).andExpect(status().isOk)

        mockMvc.perform(get("/api/v1/admin/competitions/$competitionId/overview").session(adminSession))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.competition.slug", equalTo("ops-overview")))
            .andExpect(jsonPath("$.teams.total", equalTo(1)))
            .andExpect(jsonPath("$.teams.active", equalTo(1)))
            .andExpect(jsonPath("$.teams.topTeam.name", equalTo("delta")))
            .andExpect(jsonPath("$.teams.topTeam.totalScore", equalTo(65)))
            .andExpect(jsonPath("$.challenges.total", equalTo(2)))
            .andExpect(jsonPath("$.challenges.draft", equalTo(1)))
            .andExpect(jsonPath("$.challenges.open", equalTo(1)))
            .andExpect(jsonPath("$.attachments.total", equalTo(2)))
            .andExpect(jsonPath("$.attachments.uploaded", equalTo(1)))
            .andExpect(jsonPath("$.attachments.pending", equalTo(1)))
            .andExpect(jsonPath("$.activity.announcements", equalTo(1)))
            .andExpect(jsonPath("$.activity.submissions", equalTo(1)))
            .andExpect(jsonPath("$.activity.correctSubmissions", equalTo(1)))
            .andExpect(jsonPath("$.activity.incorrectSubmissions", equalTo(0)))
            .andExpect(jsonPath("$.activity.scoreEvents", equalTo(2)))
    }

    @Test
    fun `player cannot read competition operations overview`() {
        val playerSession = login("player", "player123!")

        mockMvc.perform(get("/api/v1/admin/competitions/1/overview").session(playerSession))
            .andExpect(status().isForbidden)
            .andExpect(jsonPath("$.code", equalTo("AUTH-003")))
    }

    @Test
    fun `admin can apply score adjustment idempotently`() {
        val adminSession = login("admin", "admin123!")
        val playerSession = login("player", "player123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"adjust-ctf","title":"Adjust CTF","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val teamId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/teams")
                    .session(playerSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"name":"omega"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(
            post("/api/v1/admin/score-adjustments")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "1b6dd0da-3f40-47cb-bc42-f7f16bc5ab43")
                .content("""{"competitionId":$competitionId,"teamId":$teamId,"points":25,"reason":"manual bonus"}""")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.points", equalTo(25)))
            .andExpect(jsonPath("$.totalScore", equalTo(25)))
            .andExpect(jsonPath("$.reason", equalTo("manual bonus")))

        mockMvc.perform(
            post("/api/v1/admin/score-adjustments")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "1b6dd0da-3f40-47cb-bc42-f7f16bc5ab43")
                .content("""{"competitionId":$competitionId,"teamId":$teamId,"points":25,"reason":"manual bonus"}""")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.totalScore", equalTo(25)))

        mockMvc.perform(get("/api/v1/competitions/$competitionId/leaderboard"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items[0].teamName", equalTo("omega")))
            .andExpect(jsonPath("$.items[0].totalScore", equalTo(25)))

        mockMvc.perform(get("/api/v1/admin/audit-logs").session(adminSession))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items[0].action", equalTo("score.adjust")))
    }

    @Test
    fun `player cannot apply score adjustment`() {
        val playerSession = login("player", "player123!")

        mockMvc.perform(
            post("/api/v1/admin/score-adjustments")
                .session(playerSession)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "ffba3700-2ec9-4de3-97ac-39dc233cb132")
                .content("""{"competitionId":1,"teamId":1,"points":10,"reason":"blocked"}""")
        )
            .andExpect(status().isForbidden)
            .andExpect(jsonPath("$.code", equalTo("AUTH-003")))
    }

    @Test
    fun `frozen leaderboard hides post-freeze score changes from participants`() {
        val adminSession = login("admin", "admin123!")
        val playerSession = login("player", "player123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"freeze-ctf","title":"Freeze CTF","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val teamId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/teams")
                    .session(playerSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"name":"freeze-team"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"READY"}""")
        ).andExpect(status().isOk)

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"RUNNING"}""")
        ).andExpect(status().isOk)

        val challengeId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/challenges")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"freeze-flag","title":"Freeze Flag","category":"misc","bodyMarkdown":"body","score":100,"flag":"FLAG{freeze}"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]
        openChallenge(competitionId, challengeId, adminSession)

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$challengeId/submissions")
                .session(playerSession)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "d3146653-6aef-4765-8f55-f22498abfdc8")
                .content("""{"teamId":$teamId,"flag":"FLAG{freeze}"}""")
        ).andExpect(status().isOk)

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"FROZEN"}""")
        ).andExpect(status().isOk)

        mockMvc.perform(
            post("/api/v1/admin/score-adjustments")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "d7725ebe-fd8a-4575-9b3d-51e5e698cb57")
                .content("""{"competitionId":$competitionId,"teamId":$teamId,"points":25,"reason":"post-freeze bonus"}""")
        ).andExpect(status().isOk)

        mockMvc.perform(get("/api/v1/competitions/$competitionId/leaderboard"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items[0].totalScore", equalTo(100)))

        mockMvc.perform(get("/api/v1/competitions/$competitionId/leaderboard?adminView=true").session(adminSession))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items[0].totalScore", equalTo(125)))
    }

    @Test
    fun `player cannot request admin leaderboard view`() {
        val playerSession = login("player", "player123!")

        mockMvc.perform(get("/api/v1/competitions/1/leaderboard?adminView=true").session(playerSession))
            .andExpect(status().isForbidden)
            .andExpect(jsonPath("$.code", equalTo("AUTH-003")))
    }

    @Test
    fun `admin can publish announcements and players can read them`() {
        val adminSession = login("admin", "admin123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"notice-ctf","title":"Notice CTF","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/announcements")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"title":"Welcome","bodyMarkdown":"Match starts soon"}""")
        )
            .andExpect(status().isCreated)
            .andExpect(jsonPath("$.title", equalTo("Welcome")))
            .andExpect(jsonPath("$.authorUsername", equalTo("admin")))

        mockMvc.perform(get("/api/v1/competitions/$competitionId/announcements"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items[0].title", equalTo("Welcome")))
            .andExpect(jsonPath("$.items[0].bodyMarkdown", equalTo("Match starts soon")))

        mockMvc.perform(get("/api/v1/admin/audit-logs").session(adminSession))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items[0].action", equalTo("announcement.create")))
    }

    @Test
    fun `competition event stream exposes outbox events in sse format`() {
        val adminSession = login("admin", "admin123!")
        val playerSession = login("player", "player123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"event-ctf","title":"Event CTF","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val teamId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/teams")
                    .session(playerSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"name":"events"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"READY"}""")
        ).andExpect(status().isOk)

        mockMvc.perform(
            post("/api/v1/admin/score-adjustments")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "a09c5f61-05d2-4d1c-8f77-2c8396cbca11")
                .content("""{"competitionId":$competitionId,"teamId":$teamId,"points":15,"reason":"event bonus"}""")
        ).andExpect(status().isOk)

        val eventStreamBody = mockMvc.perform(get("/api/v1/competitions/$competitionId/events"))
            .andExpect(status().isOk)
            .andExpect { result ->
                val contentType = result.response.contentType ?: ""
                check(contentType.startsWith(MediaType.TEXT_EVENT_STREAM_VALUE)) {
                    "expected text/event-stream content type but was $contentType"
                }
            }
            .andExpect { result ->
                val body = result.response.contentAsString
                check(body.contains("event: competition.created"))
                check(body.contains("event: competition.transitioned"))
                check(body.contains("event: score.adjusted"))
                check(body.contains(""""title":"Event CTF""""))
                check(body.contains(""""targetStatus":"READY""""))
                check(body.contains(""""teamName":"events""""))
            }
            .andReturn()
            .response
            .contentAsString

        val firstEventId = Regex("id: (\\d+)").find(eventStreamBody)!!.groupValues[1]

        mockMvc.perform(get("/api/v1/competitions/$competitionId/events").header("Last-Event-ID", firstEventId))
            .andExpect(status().isOk)
            .andExpect { result ->
                val body = result.response.contentAsString
                check(!body.contains("event: competition.created"))
                check(body.contains("event: score.adjusted"))
            }
    }

    @Test
    fun `competition events are broadcast after transaction commit`() {
        val adminSession = login("admin", "admin123!")
        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"broker-ctf","title":"Broker CTF","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1].toLong()

        val receivedEvents = CopyOnWriteArrayList<String>()
        val subscription = eventStreamService.subscribe(competitionId) { event ->
            receivedEvents += event.eventType
        }

        try {
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/transitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"targetStatus":"READY"}""")
            ).andExpect(status().isOk)

            check(receivedEvents.contains("competition.transitioned")) {
                "expected broker to receive competition.transitioned after commit, but got $receivedEvents"
            }
        } finally {
            subscription.close()
        }
    }

    @Test
    fun `event stream returns resync required when last event id is older than retained history`() {
        val adminSession = login("admin", "admin123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"resync-ctf","title":"Resync CTF","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/transitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetStatus":"READY"}""")
        ).andExpect(status().isOk)

        val initialStreamBody = mockMvc.perform(get("/api/v1/competitions/$competitionId/events"))
            .andExpect(status().isOk)
            .andReturn()
            .response
            .contentAsString

        val firstEventId = Regex("id: (\\d+)").find(initialStreamBody)!!.groupValues[1].toLong()
        outboxEventRepository.deleteById(firstEventId)

        mockMvc.perform(get("/api/v1/competitions/$competitionId/events").header("Last-Event-ID", firstEventId.toString()))
            .andExpect(status().isOk)
            .andExpect { result ->
                val body = result.response.contentAsString
                check(body.contains("event: resync-required"))
                check(body.contains(""""reason":"event-gap""""))
                check(body.contains(""""lastEventId":$firstEventId"""))
            }
    }

    @Test
    fun `malformed pending outbox event is retried and excluded from stream`() {
        val adminSession = login("admin", "admin123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"retry-ctf","title":"Retry CTF","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1].toLong()

        val badEvent = outboxEventRepository.save(
            OutboxEventEntity(
                eventId = UUID.randomUUID(),
                competitionId = competitionId,
                aggregateType = "announcement",
                aggregateId = "bad-1",
                eventType = "announcement.created",
                payload = "{bad json",
                status = "PENDING",
                attempts = 0,
                availableAt = Instant.now(),
                createdAt = Instant.now(),
            )
        )

        mockMvc.perform(get("/api/v1/competitions/$competitionId/events"))
            .andExpect(status().isOk)
            .andExpect { result ->
                val body = result.response.contentAsString
                check(!body.contains("id: ${badEvent.id}"))
            }

        val reloaded = outboxEventRepository.findById(badEvent.id ?: error("bad event id is required")).orElseThrow()
        check(reloaded.status == "PENDING")
        check(reloaded.attempts == 1)
        check(reloaded.availableAt.isAfter(badEvent.availableAt))
    }

    @Test
    fun `admin can export competition bundle and apply import job`() {
        val adminSession = login("admin", "admin123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"source-ctf","title":"Source CTF","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val challengeId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/challenges")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """{"slug":"bundle-flag","title":"Bundle Flag","category":"misc","bodyMarkdown":"body","score":50,"flag":"FLAG{bundle}","hints":[{"title":"peek","bodyMarkdown":"peek body","cost":10}]}"""
                    )
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$challengeId/attachments")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"fileName":"bundle.zip","storageKey":"bundles/source-ctf/bundle.zip","contentType":"application/zip","sizeBytes":1024}""")
        ).andExpect(status().isOk)

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/announcements")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"title":"Source Notice","bodyMarkdown":"import me"}""")
        ).andExpect(status().isCreated)

        val exportBody = mockMvc.perform(get("/api/v1/admin/competitions/$competitionId/export").session(adminSession))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.competition.slug", equalTo("source-ctf")))
            .andExpect(jsonPath("$.challenges[0].slug", equalTo("bundle-flag")))
            .andExpect(jsonPath("$.challenges[0].attachments[0].fileName", equalTo("bundle.zip")))
            .andExpect(jsonPath("$.announcements[0].title", equalTo("Source Notice")))
            .andReturn()
            .response
            .contentAsString

        val jobId = Regex("\"jobId\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/admin/import-jobs")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"bundle":$exportBody}""")
            )
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.status", equalTo("STAGED")))
                .andExpect(jsonPath("$.challengeCount", equalTo(1)))
                .andReturn().response.contentAsString
        )!!.groupValues[1]

        val importedCompetitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/admin/import-jobs/$jobId/apply")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"targetSlug":"imported-ctf","targetTitle":"Imported CTF"}""")
            )
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.importedCompetition.slug", equalTo("imported-ctf")))
                .andExpect(jsonPath("$.challengeCount", equalTo(1)))
                .andExpect(jsonPath("$.announcementCount", equalTo(1)))
                .andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(get("/api/v1/competitions/$importedCompetitionId/challenges").session(adminSession))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items[0].slug", equalTo("bundle-flag")))
            .andExpect(jsonPath("$.items[0].attachments[0].fileName", equalTo("bundle.zip")))

        mockMvc.perform(get("/api/v1/competitions/$importedCompetitionId/announcements"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items[0].title", equalTo("Source Notice")))
    }

    @Test
    fun `invalid import job exposes validation errors and cannot be applied`() {
        val adminSession = login("admin", "admin123!")

        val stagedResponse = mockMvc.perform(
            post("/api/v1/admin/import-jobs")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """{
                      "bundle":{
                        "exportVersion":"v1",
                        "exportedAt":"2026-08-25T00:00:00Z",
                        "competition":{"slug":"dup-source","title":"Duplicate Source","mode":"JEOPARDY","startsAt":null,"freezesAt":null,"endsAt":null},
                        "challenges":[
                          {"slug":"dup","title":"One","category":"misc","bodyMarkdown":"body","score":10,"flag":"FLAG{one}","hints":[],"attachments":[]},
                          {"slug":"dup","title":"Two","category":"misc","bodyMarkdown":"body","score":20,"flag":"FLAG{two}","hints":[],"attachments":[]}
                        ],
                        "announcements":[]
                      }
                    }"""
                )
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status", equalTo("INVALID")))
            .andExpect(jsonPath("$.canApply", equalTo(false)))
            .andExpect(jsonPath("$.validationErrors[0].code", equalTo("IMPORT-VAL-002")))
            .andReturn()
            .response
            .contentAsString

        val jobId = Regex("\"jobId\":(\\d+)").find(stagedResponse)!!.groupValues[1]

        mockMvc.perform(get("/api/v1/admin/import-jobs/$jobId").session(adminSession))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status", equalTo("INVALID")))
            .andExpect(jsonPath("$.validationErrors[0].code", equalTo("IMPORT-VAL-002")))

        mockMvc.perform(
            post("/api/v1/admin/import-jobs/$jobId/apply")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"targetSlug":"dup-target","targetTitle":"Duplicate Target"}""")
        )
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.code", equalTo("IMPORT-001")))
    }

    @Test
    fun `player cannot publish announcements`() {
        val adminSession = login("admin", "admin123!")
        val playerSession = login("player", "player123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"blocked-notice","title":"Blocked Notice","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/announcements")
                .session(playerSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"title":"Nope","bodyMarkdown":"forbidden"}""")
        )
            .andExpect(status().isForbidden)
            .andExpect(jsonPath("$.code", equalTo("AUTH-003")))
    }

    @Test
    fun `player cannot export competition bundle`() {
        val playerSession = login("player", "player123!")

        mockMvc.perform(get("/api/v1/admin/competitions/1/export").session(playerSession))
            .andExpect(status().isForbidden)
            .andExpect(jsonPath("$.code", equalTo("AUTH-003")))
    }
}
