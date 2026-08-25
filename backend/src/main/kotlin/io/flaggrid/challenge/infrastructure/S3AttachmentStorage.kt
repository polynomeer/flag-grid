package io.flaggrid.challenge.infrastructure

import io.flaggrid.challenge.application.AttachmentDownloadTicketDraft
import io.flaggrid.challenge.application.AttachmentStoragePort
import io.flaggrid.challenge.application.AttachmentUploadSessionDraft
import io.flaggrid.challenge.application.PendingAttachmentUpload
import io.flaggrid.challenge.application.StoredAttachmentContent
import io.flaggrid.shared.domain.ConflictException
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component
import java.util.UUID

@Component
@ConditionalOnProperty(prefix = "flaggrid.attachments", name = ["provider"], havingValue = "s3")
class S3AttachmentStorage(
    private val properties: AttachmentStorageProperties,
) : AttachmentStoragePort {
    override fun createUploadSession(
        competitionId: Long,
        challengeId: Long,
        actorUsername: String,
        fileName: String,
        contentType: String,
        sizeBytes: Long,
    ): AttachmentUploadSessionDraft = notImplemented()

    override fun stageUploadContent(sessionId: UUID, body: ByteArray, contentType: String?) {
        notImplemented<Unit>()
    }

    override fun consumePendingUpload(sessionId: UUID): PendingAttachmentUpload? = notImplemented()

    override fun persistCompletedUpload(attachmentId: Long, upload: PendingAttachmentUpload) {
        notImplemented<Unit>()
    }

    override fun hasAttachmentContent(attachmentId: Long): Boolean = notImplemented()

    override fun createDownloadTicket(attachmentId: Long): AttachmentDownloadTicketDraft = notImplemented()

    override fun consumeDownloadTicket(ticketId: UUID): AttachmentDownloadTicketDraft? = notImplemented()

    override fun readAttachmentContent(attachmentId: Long): StoredAttachmentContent? = notImplemented()

    private fun <T> notImplemented(): T {
        val endpoint = properties.s3.endpoint ?: "AWS default endpoint"
        throw ConflictException(
            code = "ATTACHMENT-901",
            title = "S3 attachment storage is not wired yet",
            message = "flaggrid.attachments.provider=s3 is configured, but the S3 adapter is still a stub. bucket=${properties.s3.bucket}, region=${properties.s3.region}, endpoint=$endpoint",
        )
    }
}
