package io.flaggrid

import org.hamcrest.Matchers.equalTo
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.mock.web.MockHttpSession
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@SpringBootTest(
    properties = [
        "flaggrid.attachments.provider=s3",
        "flaggrid.attachments.s3.bucket=flaggrid-test-bucket",
        "flaggrid.attachments.s3.region=ap-northeast-2",
        "flaggrid.attachments.s3.endpoint=https://s3.example.test",
    ]
)
@AutoConfigureMockMvc
class AttachmentStorageProviderSelectionTests {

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
    fun `s3 provider selection exposes explicit stub error`() {
        val adminSession = login("admin", "admin123!")

        val competitionId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"s3-provider","title":"S3 Provider","mode":"JEOPARDY"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        val challengeId = Regex("\"id\":(\\d+)").find(
            mockMvc.perform(
                post("/api/v1/competitions/$competitionId/challenges")
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"slug":"s3-attachment","title":"S3 Attachment","category":"misc","bodyMarkdown":"body","score":10,"flag":"FLAG{s3}"}""")
            ).andExpect(status().isCreated).andReturn().response.contentAsString
        )!!.groupValues[1]

        mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$challengeId/attachment-upload-sessions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"fileName":"artifact.bin","contentType":"application/octet-stream","sizeBytes":16}""")
        )
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.code", equalTo("ATTACHMENT-901")))
            .andExpect(jsonPath("$.detail", equalTo("flaggrid.attachments.provider=s3 is configured, but the S3 adapter is still a stub. bucket=flaggrid-test-bucket, region=ap-northeast-2, endpoint=https://s3.example.test")))
    }
}
