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
import software.amazon.awssdk.core.ResponseBytes
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model.GetObjectRequest
import software.amazon.awssdk.services.s3.model.HeadObjectRequest
import software.amazon.awssdk.services.s3.model.NoSuchKeyException
import software.amazon.awssdk.services.s3.model.PutObjectRequest
import software.amazon.awssdk.services.s3.model.S3Exception
import software.amazon.awssdk.services.s3.presigner.S3Presigner
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

@Component
@ConditionalOnProperty(prefix = "flaggrid.attachments", name = ["provider"], havingValue = "s3")
class S3AttachmentStorage(
    private val properties: AttachmentStorageProperties,
    private val s3Client: S3Client,
    private val s3Presigner: S3Presigner,
) : AttachmentStoragePort {
    private val uploadSessions = ConcurrentHashMap<UUID, AttachmentUploadSessionDraft>()
    private val attachmentObjects = ConcurrentHashMap<Long, S3StoredAttachment>()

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
        val storageKey = buildStorageKey(competitionId, challengeId, sessionId, fileName)
        val uploadUrl = s3Presigner.presignPutObject(
            PutObjectPresignRequest.builder()
                .signatureDuration(signatureDuration(properties.uploadSessionTtlSeconds))
                .putObjectRequest(
                    PutObjectRequest.builder()
                        .bucket(properties.s3.bucket)
                        .key(storageKey)
                        .contentType(contentType)
                        .build()
                )
                .build()
        ).url().toString()
        val session = AttachmentUploadSessionDraft(
            sessionId = sessionId,
            competitionId = competitionId,
            challengeId = challengeId,
            actorUsername = actorUsername,
            fileName = fileName,
            contentType = contentType,
            sizeBytes = sizeBytes,
            storageKey = storageKey,
            uploadUrl = uploadUrl,
            requiredHeaders = mapOf("Content-Type" to contentType),
            expiresAt = expiresAt,
        )
        uploadSessions[sessionId] = session
        return session
    }

    override fun stageUploadContent(sessionId: UUID, body: ByteArray, contentType: String?) {
        if (body.isNotEmpty()) {
            throw BadRequestException(
                code = "ATTACHMENT-902",
                title = "S3 direct upload does not accept proxy bytes",
                message = "S3 attachment storage expects clients to upload directly to the presigned URL for session $sessionId",
            )
        }
        if (contentType != null) {
            throw BadRequestException(
                code = "ATTACHMENT-902",
                title = "S3 direct upload does not accept proxy bytes",
                message = "S3 attachment storage expects clients to upload directly to the presigned URL for session $sessionId",
            )
        }
    }

    override fun consumePendingUpload(sessionId: UUID): PendingAttachmentUpload? {
        val session = uploadSessions.remove(sessionId) ?: return null
        if (session.expiresAt.isBefore(Instant.now())) {
            return PendingAttachmentUpload(session = session, bytes = null)
        }
        val head = try {
            s3Client.headObject(
                HeadObjectRequest.builder()
                    .bucket(properties.s3.bucket)
                    .key(session.storageKey)
                    .build()
            )
        } catch (_: NoSuchKeyException) {
            throw ConflictException(
                code = "ATTACHMENT-005",
                title = "Attachment content unavailable",
                message = "Attachment upload session $sessionId has not uploaded content yet",
            )
        } catch (error: S3Exception) {
            if (error.statusCode() == 404) {
                throw ConflictException(
                    code = "ATTACHMENT-005",
                    title = "Attachment content unavailable",
                    message = "Attachment upload session $sessionId has not uploaded content yet",
                )
            }
            throw error
        }
        if (head.contentLength() != session.sizeBytes) {
            throw ConflictException(
                code = "ATTACHMENT-001",
                title = "Attachment size mismatch",
                message = "Expected ${session.sizeBytes} bytes in object storage but found ${head.contentLength()}",
            )
        }
        val normalizedContentType = head.contentType()?.substringBefore(";")?.trim()
        if (normalizedContentType != null && normalizedContentType != session.contentType) {
            throw ConflictException(
                code = "ATTACHMENT-003",
                title = "Attachment content type mismatch",
                message = "Expected content type ${session.contentType} but object storage reports ${head.contentType()}",
            )
        }
        return PendingAttachmentUpload(session = session, bytes = null)
    }

    override fun persistCompletedUpload(attachmentId: Long, upload: PendingAttachmentUpload) {
        attachmentObjects[attachmentId] = S3StoredAttachment(
            storageKey = upload.session.storageKey,
            fileName = upload.session.fileName,
            contentType = upload.session.contentType,
            sizeBytes = upload.session.sizeBytes,
        )
    }

    override fun hasAttachmentContent(attachmentId: Long): Boolean {
        val stored = attachmentObjects[attachmentId] ?: return false
        return try {
            s3Client.headObject(
                HeadObjectRequest.builder()
                    .bucket(properties.s3.bucket)
                    .key(stored.storageKey)
                    .build()
            )
            true
        } catch (_: NoSuchKeyException) {
            false
        } catch (error: S3Exception) {
            if (error.statusCode() == 404) {
                false
            } else {
                throw error
            }
        }
    }

    override fun createDownloadTicket(attachmentId: Long): AttachmentDownloadTicketDraft {
        val stored = attachmentObjects[attachmentId]
            ?: throw ConflictException(
                code = "ATTACHMENT-005",
                title = "Attachment content unavailable",
                message = "Attachment $attachmentId has no registered object storage metadata",
            )
        val ticketId = UUID.randomUUID()
        val expiresAt = Instant.now().plus(properties.downloadTicketTtlSeconds, ChronoUnit.SECONDS)
        val downloadUrl = s3Presigner.presignGetObject(
            GetObjectPresignRequest.builder()
                .signatureDuration(signatureDuration(properties.downloadTicketTtlSeconds))
                .getObjectRequest(
                    GetObjectRequest.builder()
                        .bucket(properties.s3.bucket)
                        .key(stored.storageKey)
                        .responseContentDisposition("attachment; filename=\"${stored.fileName}\"")
                        .responseContentType(stored.contentType)
                        .build()
                )
                .build()
        ).url().toString()
        return AttachmentDownloadTicketDraft(
            ticketId = ticketId,
            attachmentId = attachmentId,
            downloadUrl = downloadUrl,
            expiresAt = expiresAt,
        )
    }

    override fun consumeDownloadTicket(ticketId: UUID): AttachmentDownloadTicketDraft? = null

    override fun readAttachmentContent(attachmentId: Long): StoredAttachmentContent? {
        val stored = attachmentObjects[attachmentId] ?: return null
        val response = try {
            s3Client.getObjectAsBytes(
                GetObjectRequest.builder()
                    .bucket(properties.s3.bucket)
                    .key(stored.storageKey)
                    .build()
            )
        } catch (_: NoSuchKeyException) {
            return null
        } catch (error: S3Exception) {
            if (error.statusCode() == 404) {
                return null
            }
            throw error
        }
        return response.toStoredAttachmentContent(stored)
    }

    private fun buildStorageKey(
        competitionId: Long,
        challengeId: Long,
        sessionId: UUID,
        fileName: String,
    ): String =
        "${properties.s3.keyPrefix.trimEnd('/')}/$competitionId/$challengeId/$sessionId-${sanitizeFileName(fileName)}"

    private fun sanitizeFileName(fileName: String): String =
        fileName.replace(Regex("[^a-zA-Z0-9._-]"), "-")

    private fun signatureDuration(ttlSeconds: Long): Duration =
        Duration.ofSeconds(ttlSeconds.coerceAtMost(604800))

    private fun ResponseBytes<*>.toStoredAttachmentContent(stored: S3StoredAttachment) =
        StoredAttachmentContent(
            fileName = stored.fileName,
            contentType = stored.contentType,
            sizeBytes = stored.sizeBytes,
            bytes = asByteArray(),
        )

    private data class S3StoredAttachment(
        val storageKey: String,
        val fileName: String,
        val contentType: String,
        val sizeBytes: Long,
    )
}
