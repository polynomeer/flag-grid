package io.flaggrid.challenge.infrastructure

import io.flaggrid.challenge.application.AttachmentDownloadTicketDraft
import io.flaggrid.challenge.application.AttachmentStoragePort
import io.flaggrid.challenge.application.AttachmentUploadSessionDraft
import io.flaggrid.challenge.application.StoredAttachmentContent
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
            expiresAt = expiresAt,
        )
        uploadSessions[sessionId] = session
        return session
    }

    override fun consumeUploadSession(sessionId: UUID): AttachmentUploadSessionDraft? =
        uploadSessions.remove(sessionId)

    override fun storeAttachmentContent(
        attachmentId: Long,
        fileName: String,
        contentType: String,
        sizeBytes: Long,
        bytes: ByteArray,
    ) {
        val localPath = attachmentRoot.resolve("$attachmentId.bin")
        Files.write(localPath, bytes)
        attachmentMetadata[attachmentId] = AttachmentContentMetadata(
            fileName = fileName,
            contentType = contentType,
            sizeBytes = sizeBytes,
        )
    }

    override fun hasAttachmentContent(attachmentId: Long): Boolean =
        Files.exists(attachmentRoot.resolve("$attachmentId.bin"))

    override fun createDownloadTicket(attachmentId: Long): AttachmentDownloadTicketDraft {
        val ticketId = UUID.randomUUID()
        val ticket = AttachmentDownloadTicketDraft(
            ticketId = ticketId,
            attachmentId = attachmentId,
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
