package io.flaggrid.challenge.application

import java.time.Instant
import java.util.UUID

interface AttachmentStoragePort {
    fun createUploadSession(
        competitionId: Long,
        challengeId: Long,
        actorUsername: String,
        fileName: String,
        contentType: String,
        sizeBytes: Long,
    ): AttachmentUploadSessionDraft

    fun stageUploadContent(sessionId: UUID, body: ByteArray, contentType: String?)

    fun consumePendingUpload(sessionId: UUID): PendingAttachmentUpload?

    fun persistCompletedUpload(attachmentId: Long, upload: PendingAttachmentUpload)

    fun hasAttachmentContent(attachmentId: Long): Boolean

    fun createDownloadTicket(attachmentId: Long): AttachmentDownloadTicketDraft

    fun consumeDownloadTicket(ticketId: UUID): AttachmentDownloadTicketDraft?

    fun readAttachmentContent(attachmentId: Long): StoredAttachmentContent?
}

data class AttachmentUploadSessionDraft(
    val sessionId: UUID,
    val competitionId: Long,
    val challengeId: Long,
    val actorUsername: String,
    val fileName: String,
    val contentType: String,
    val sizeBytes: Long,
    val storageKey: String,
    val uploadUrl: String,
    val requiredHeaders: Map<String, String> = emptyMap(),
    val expiresAt: Instant,
)

data class AttachmentDownloadTicketDraft(
    val ticketId: UUID,
    val attachmentId: Long,
    val downloadUrl: String,
    val expiresAt: Instant,
)

data class StoredAttachmentContent(
    val fileName: String,
    val contentType: String,
    val sizeBytes: Long,
    val bytes: ByteArray,
)

data class PendingAttachmentUpload(
    val session: AttachmentUploadSessionDraft,
    val bytes: ByteArray?,
)
