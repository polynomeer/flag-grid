package io.flaggrid

import org.hamcrest.Matchers.equalTo
import org.hamcrest.Matchers.hasSize
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.mock.web.MockHttpSession
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@SpringBootTest
@AutoConfigureMockMvc
class PublicRegistrationTests {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Test
    fun `public registration creates a logged-in team owner and roster`() {
        val adminSession = mockMvc.perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"username":"admin","password":"admin123!"}""")
        )
            .andExpect(status().isOk)
            .andReturn()
            .request
            .session as MockHttpSession

        val competitionResponse = mockMvc.perform(
            post("/api/v1/competitions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"slug":"register-flow","title":"Register Flow","mode":"JEOPARDY"}""")
        )
            .andExpect(status().isCreated)
            .andReturn()
            .response
            .contentAsString

        val competitionId = Regex("\"id\":(\\d+)").find(competitionResponse)!!.groupValues[1]

        val registrationSession = mockMvc.perform(
            post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "competitionId": $competitionId,
                      "teamName": "Red Squadron",
                      "password": "StrongPass1!",
                      "members": [
                        { "name": "Han Solo", "email": "han@example.test" },
                        { "name": "Leia Organa", "email": "leia@example.test" }
                      ]
                    }
                    """.trimIndent()
                )
        )
            .andExpect(status().isCreated)
            .andExpect(jsonPath("$.username", equalTo("Red Squadron")))
            .andExpect(jsonPath("$.team.name", equalTo("Red Squadron")))
            .andReturn()
            .request
            .session as MockHttpSession

        mockMvc.perform(
            get("/api/v1/auth/me").session(registrationSession)
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.username", equalTo("Red Squadron")))

        mockMvc.perform(
            get("/api/v1/competitions/$competitionId/teams/me").session(registrationSession)
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.teamId", equalTo(1)))

        mockMvc.perform(
            get("/api/v1/competitions/$competitionId/teams")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items", hasSize<Any>(1)))
            .andExpect(jsonPath("$.items[0].name", equalTo("Red Squadron")))

        mockMvc.perform(
            get("/api/v1/competitions/$competitionId/teams/1/members")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items", hasSize<Any>(3)))
            .andExpect(jsonPath("$.items[0].username", equalTo("Red Squadron")))
            .andExpect(jsonPath("$.items[1].username", equalTo("Han Solo")))
            .andExpect(jsonPath("$.items[2].username", equalTo("Leia Organa")))
    }
}
