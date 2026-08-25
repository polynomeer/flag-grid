package io.flaggrid.challenge.infrastructure

import io.flaggrid.challenge.application.AttachmentDownloadTicketDraft
import io.flaggrid.challenge.application.AttachmentStoragePort
import io.flaggrid.challenge.application.AttachmentUploadSessionDraft
import io.flaggrid.challenge.application.PendingAttachmentUpload
import io.flaggrid.challenge.application.StoredAttachmentContent
import io.flaggrid.shared.domain.BadRequestException
import io.flaggrid.shared.domain.ConflictException
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

@Component
@ConditionalOnProperty(prefix = "flaggrid.attachments", name = ["provider"], havingValue = "local", matchIfMissing = true)
class LocalAttachmentStorage(
    private val properties: AttachmentStorageProperties,
) : AttachmentStoragePort {
    private val uploadSessions = ConcurrentHashMap<UUID, AttachmentUploadSessionDraft>()
    private val stagedUploads = ConcurrentHashMap<UUID, PendingAttachmentUpload>()
    private val downloadTickets = ConcurrentHashMap<UUID, AttachmentDownloadTicketDraft>()
    private val attachmentMetadata = ConcurrentHashMap<Long, AttachmentContentMetadata>()
    private val attachmentRoot: Path = Path.of(properties.localRoot).also { Files.createDirectories(it) }

    override fun createUploadSession(
        competitionId: Long,
        challengeId: Long,
        actorUsername: String,
        fileName: String,
        contentType: String,
        sizeBytes: Long,
    ): AttachmentUploadSessionDraft {
        val sessionId = UUID.randomUUID()
        val expiresAt = Instant.now().plus(properties.uploadSessionTtlSeconds, ChronoUnit.SECONDS)
        val session = AttachmentUploadSessionDraft(
            sessionId = sessionId,
            competitionId = competitionId,
            challengeId = challengeId,
            actorUsername = actorUsername,
            fileName = fileName,
            contentType = contentType,
            sizeBytes = sizeBytes,
            storageKey = "local-draft/$competitionId/$challengeId/$sessionId-${sanitizeFileName(fileName)}",
            uploadUrl = "/api/v1/attachment-upload-sessions/$sessionId",
            requiredHeaders = mapOf("Content-Type" to contentType),
            expiresAt = expiresAt,
        )
        uploadSessions[sessionId] = session
        return session
    }

    override fun stageUploadContent(sessionId: UUID, body: ByteArray, contentType: String?) {
        val session = uploadSessions[sessionId]
            ?: throw BadRequestException(
                code = "ATTACHMENT-404",
                title = "Attachment upload session not found",
                message = "Attachment upload session $sessionId does not exist",
            )
        if (session.expiresAt.isBefore(Instant.now())) {
            throw ConflictException(
                code = "ATTACHMENT-002",
                title = "Attachment upload session expired",
                message = "Attachment upload session $sessionId has expired",
            )
        }
        if (body.size.toLong() != session.sizeBytes) {
            throw BadRequestException(
                code = "ATTACHMENT-001",
                title = "Attachment size mismatch",
                message = "Expected ${session.sizeBytes} bytes but received ${body.size}",
            )
        }
        val normalizedContentType = contentType?.substringBefore(";")?.trim()
        if (normalizedContentType != null && normalizedContentType != session.contentType) {
            throw BadRequestException(
                code = "ATTACHMENT-003",
                title = "Attachment content type mismatch",
                message = "Expected content type ${session.contentType} but received $contentType",
            )
        }
        stagedUploads[sessionId] = PendingAttachmentUpload(session = session, bytes = body)
    }

    override fun consumePendingUpload(sessionId: UUID): PendingAttachmentUpload? {
        val session = uploadSessions.remove(sessionId) ?: return null
        return stagedUploads.remove(sessionId) ?: PendingAttachmentUpload(session = session, bytes = null)
    }

    override fun persistCompletedUpload(attachmentId: Long, upload: PendingAttachmentUpload) {
        val bytes = upload.bytes ?: return
        val localPath = attachmentRoot.resolve("$attachmentId.bin")
        Files.write(localPath, bytes)
        attachmentMetadata[attachmentId] = AttachmentContentMetadata(
            fileName = upload.session.fileName,
            contentType = upload.session.contentType,
            sizeBytes = upload.session.sizeBytes,
        )
    }

    override fun hasAttachmentContent(attachmentId: Long): Boolean =
        Files.exists(attachmentRoot.resolve("$attachmentId.bin"))

    override fun createDownloadTicket(attachmentId: Long): AttachmentDownloadTicketDraft {
        val ticketId = UUID.randomUUID()
        val ticket = AttachmentDownloadTicketDraft(
            ticketId = ticketId,
            attachmentId = attachmentId,
            downloadUrl = "/api/v1/attachment-downloads/$ticketId",
            expiresAt = Instant.now().plus(properties.downloadTicketTtlSeconds, ChronoUnit.SECONDS),
        )
        downloadTickets[ticketId] = ticket
        return ticket
    }

    override fun consumeDownloadTicket(ticketId: UUID): AttachmentDownloadTicketDraft? =
        downloadTickets.remove(ticketId)

    override fun readAttachmentContent(attachmentId: Long): StoredAttachmentContent? {
        val localPath = attachmentRoot.resolve("$attachmentId.bin")
        if (!Files.exists(localPath)) return null
        val metadata = attachmentMetadata[attachmentId] ?: return null
        return StoredAttachmentContent(
            fileName = metadata.fileName,
            contentType = metadata.contentType,
            sizeBytes = metadata.sizeBytes,
            bytes = Files.readAllBytes(localPath),
        )
    }

    private fun sanitizeFileName(fileName: String): String =
        fileName.replace(Regex("[^a-zA-Z0-9._-]"), "-")

    private data class AttachmentContentMetadata(
        val fileName: String,
        val contentType: String,
        val sizeBytes: Long,
    )
}
