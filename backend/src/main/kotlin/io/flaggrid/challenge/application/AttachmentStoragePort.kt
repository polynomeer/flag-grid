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

    fun consumeUploadSession(sessionId: UUID): AttachmentUploadSessionDraft?

    fun storeAttachmentContent(
        attachmentId: Long,
        fileName: String,
        contentType: String,
        sizeBytes: Long,
        bytes: ByteArray,
    )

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
    val expiresAt: Instant,
)

data class AttachmentDownloadTicketDraft(
    val ticketId: UUID,
    val attachmentId: Long,
    val expiresAt: Instant,
)

data class StoredAttachmentContent(
    val fileName: String,
    val contentType: String,
    val sizeBytes: Long,
    val bytes: ByteArray,
)
