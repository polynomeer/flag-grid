package io.flaggrid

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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@SpringBootTest
@AutoConfigureMockMvc
class FlagGridApplicationTests {

    @Autowired
    private lateinit var mockMvc: MockMvc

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
    fun `leaderboard is sorted by total score descending`() {
        val adminSession = login("admin", "admin123!")
        val playerSession = login("player", "player123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"winter-ctf","title":"Winter CTF","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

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
                    .session(playerSession)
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

        val hardId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/challenges")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"hard","title":"Hard","category":"misc","bodyMarkdown":"body","score":150,"flag":"FLAG{hard}"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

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
}
