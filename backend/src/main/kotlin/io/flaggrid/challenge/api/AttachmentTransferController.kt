package io.flaggrid.challenge.api

import io.flaggrid.challenge.application.AttachmentResponse
import io.flaggrid.challenge.application.ChallengeService
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/v1")
class AttachmentTransferController(
    private val challengeService: ChallengeService,
) {
    @PutMapping("/attachment-upload-sessions/{sessionId}")
    fun uploadAttachmentContent(
        @PathVariable sessionId: UUID,
        @RequestBody body: ByteArray,
        @RequestHeader(HttpHeaders.CONTENT_TYPE, required = false) contentType: String?,
    ): ResponseEntity<Void> {
        challengeService.uploadAttachmentContent(sessionId, body, contentType)
        return ResponseEntity.noContent().build()
    }

    @PostMapping("/attachment-upload-sessions/{sessionId}/complete")
    fun completeAttachmentUpload(
        @PathVariable sessionId: UUID,
    ): AttachmentResponse =
        challengeService.completeAttachmentUpload(sessionId)

    @GetMapping("/attachment-downloads/{ticketId}")
    fun downloadAttachment(
        @PathVariable ticketId: UUID,
    ): ResponseEntity<ByteArray> {
        val payload = challengeService.downloadAttachment(ticketId)
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, payload.contentDisposition)
            .contentType(MediaType.parseMediaType(payload.contentType))
            .contentLength(payload.sizeBytes)
            .body(payload.bytes)
    }
}
