package io.flaggrid

import org.hamcrest.Matchers.equalTo
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@SpringBootTest
@AutoConfigureMockMvc
class FlagGridApplicationTests {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Test
    fun `health endpoint returns service status`() {
        mockMvc.perform(get("/api/v1/health"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status", equalTo("UP")))
            .andExpect(jsonPath("$.service", equalTo("flaggrid-api")))
    }

    @Test
    fun `competition challenge and submission flow works`() {
        val competitionResponse = mockMvc.perform(
            post("/api/v1/competitions")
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
        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"autumn-ctf","title":"Autumn CTF","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val teamId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/teams")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"name":"blue-team"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val challengeId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/challenges")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"warmup","title":"Warmup","category":"misc","bodyMarkdown":"body","score":50,"flag":"FLAG{warmup}"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$challengeId/submissions")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "3b4a741f-0ba1-4020-a36d-c87fdb676ef1")
                .content("""{"teamId":$teamId,"flag":"FLAG{warmup}"}""")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.result", equalTo("CORRECT")))

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$challengeId/submissions")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "7c0e1bf0-b9b0-4d31-a065-248f3abf4d2b")
                .content("""{"teamId":$teamId,"flag":"FLAG{warmup}"}""")
        )
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.code", equalTo("SUBMISSION-003")))
    }
}
