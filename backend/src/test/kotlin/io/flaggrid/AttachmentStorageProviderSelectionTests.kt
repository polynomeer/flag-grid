package io.flaggrid

import org.hamcrest.Matchers.equalTo
import org.hamcrest.Matchers.containsString
import org.junit.jupiter.api.Test
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.mock.mockito.MockBean
import org.springframework.http.MediaType
import org.springframework.mock.web.MockHttpSession
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model.HeadObjectRequest
import software.amazon.awssdk.services.s3.model.HeadObjectResponse
import software.amazon.awssdk.services.s3.presigner.S3Presigner
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest
import java.net.URL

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

    @MockBean
    private lateinit var s3Client: S3Client

    @MockBean
    private lateinit var s3Presigner: S3Presigner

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
    fun `s3 provider selection returns presigned attachment flow`() {
        val presignedPut = org.mockito.Mockito.mock(PresignedPutObjectRequest::class.java)
        val presignedGet = org.mockito.Mockito.mock(PresignedGetObjectRequest::class.java)
        `when`(presignedPut.url()).thenReturn(URL("https://s3.example.test/upload/object"))
        `when`(presignedGet.url()).thenReturn(URL("https://s3.example.test/download/object"))
        `when`(s3Presigner.presignPutObject(org.mockito.ArgumentMatchers.any(PutObjectPresignRequest::class.java))).thenReturn(presignedPut)
        `when`(s3Presigner.presignGetObject(org.mockito.ArgumentMatchers.any(GetObjectPresignRequest::class.java))).thenReturn(presignedGet)
        `when`(s3Client.headObject(org.mockito.ArgumentMatchers.any(HeadObjectRequest::class.java))).thenReturn(
            HeadObjectResponse.builder()
                .contentLength(16)
                .contentType("application/octet-stream")
                .build()
        )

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

        val uploadSessionResponse = mockMvc.perform(
            post("/api/v1/competitions/$competitionId/challenges/$challengeId/attachment-upload-sessions")
                .session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"fileName":"artifact.bin","contentType":"application/octet-stream","sizeBytes":16}""")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.uploadUrl", equalTo("https://s3.example.test/upload/object")))
            .andExpect(jsonPath("$.completionUrl", containsString("/api/v1/attachment-upload-sessions/")))
            .andReturn()
            .response
            .contentAsString

        val sessionId = Regex("\"sessionId\":\"([^\"]+)\"").find(uploadSessionResponse)!!.groupValues[1]

        val completionResponse = mockMvc.perform(
            post("/api/v1/attachment-upload-sessions/$sessionId/complete")
                .session(adminSession)
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.fileName", equalTo("artifact.bin")))
            .andReturn()
            .response
            .contentAsString

        val attachmentId = Regex("\"id\":(\\d+)").find(completionResponse)!!.groupValues[1]

        mockMvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                "/api/v1/competitions/$competitionId/challenges/$challengeId/attachments/$attachmentId/download-ticket"
            ).session(adminSession)
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.downloadUrl", equalTo("https://s3.example.test/download/object")))
    }
}
