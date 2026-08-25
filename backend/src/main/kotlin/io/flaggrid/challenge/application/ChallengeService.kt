package io.flaggrid.challenge.application

import io.flaggrid.challenge.domain.ChallengeStatus
import io.flaggrid.challenge.infrastructure.AttachmentEntity
import io.flaggrid.challenge.infrastructure.AttachmentRepository
import io.flaggrid.challenge.infrastructure.ChallengeEntity
import io.flaggrid.challenge.infrastructure.ChallengeRepository
import io.flaggrid.challenge.infrastructure.HintEntity
import io.flaggrid.challenge.infrastructure.HintRepository
import io.flaggrid.challenge.infrastructure.HintUnlockEntity
import io.flaggrid.challenge.infrastructure.HintUnlockRepository
import io.flaggrid.competition.application.CompetitionService
import io.flaggrid.audit.application.AuditService
import io.flaggrid.scoring.domain.ScoreEventType
import io.flaggrid.scoring.infrastructure.ScoreEventEntity
import io.flaggrid.scoring.infrastructure.ScoreEventRepository
import io.flaggrid.shared.domain.BadRequestException
import io.flaggrid.shared.domain.ConflictException
import io.flaggrid.shared.domain.NotFoundException
import io.flaggrid.team.application.TeamService
import org.springframework.http.ContentDisposition
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

@Service
class ChallengeService(
    private val competitionService: CompetitionService,
    private val challengeRepository: ChallengeRepository,
    private val attachmentRepository: AttachmentRepository,
    private val hintRepository: HintRepository,
    private val hintUnlockRepository: HintUnlockRepository,
    private val teamService: TeamService,
    private val scoreEventRepository: ScoreEventRepository,
    private val auditService: AuditService,
    private val attachmentStorage: AttachmentStoragePort,
) {
    fun list(
        competitionId: Long,
        includeDrafts: Boolean = false,
        viewerUsername: String? = null,
    ): List<ChallengeResponse> {
        competitionService.getEntity(competitionId)
        val unlockedHintIds = resolveUnlockedHintIds(competitionId, viewerUsername)
        return challengeRepository.findAllByCompetitionIdOrderByIdAsc(competitionId)
            .filter { includeDrafts || it.status != ChallengeStatus.DRAFT }
            .map { it.toResponse(unlockedHintIds) }
    }

    @Transactional
    fun create(competitionId: Long, request: CreateChallengeRequest, actorUsername: String): ChallengeResponse {
        val competition = competitionService.getEntity(competitionId)
        val savedChallenge = challengeRepository.save(
            ChallengeEntity(
                competition = competition,
                slug = request.slug,
                title = request.title,
                category = request.category,
                bodyMarkdown = request.bodyMarkdown,
                status = ChallengeStatus.DRAFT,
                score = request.score,
                flagSecret = request.flag,
            )
        )
        request.hints.forEachIndexed { index, hint ->
            hintRepository.save(
                HintEntity(
                    challenge = savedChallenge,
                    title = hint.title,
                    bodyMarkdown = hint.bodyMarkdown,
                    cost = hint.cost,
                    displayOrder = index,
                )
            )
        }
        auditService.record(
            actorUsername = actorUsername,
            action = "challenge.create",
            targetType = "challenge",
            targetId = (savedChallenge.id ?: error("challenge id is required")).toString(),
            detail = "competitionId=$competitionId, slug=${savedChallenge.slug}, hints=${request.hints.size}",
        )
        return savedChallenge.toResponse(emptySet())
    }

    @Transactional
    fun update(
        competitionId: Long,
        challengeId: Long,
        request: UpdateChallengeRequest,
        actorUsername: String,
    ): ChallengeResponse {
        val challenge = findEntity(competitionId, challengeId)
        enforceUpdatePolicy(challenge, request)

        challenge.title = request.title
        challenge.category = request.category
        challenge.bodyMarkdown = request.bodyMarkdown

        if (challenge.status == ChallengeStatus.DRAFT) {
            challenge.slug = request.slug
            challenge.score = request.score
            challenge.flagSecret = request.flag

            hintRepository.deleteAll(hintRepository.findAllByChallengeIdOrderByDisplayOrderAscIdAsc(challengeId))
            request.hints.forEachIndexed { index, hint ->
                hintRepository.save(
                    HintEntity(
                        challenge = challenge,
                        title = hint.title,
                        bodyMarkdown = hint.bodyMarkdown,
                        cost = hint.cost,
                        displayOrder = index,
                    )
                )
            }
        }

        auditService.record(
            actorUsername = actorUsername,
            action = "challenge.update",
            targetType = "challenge",
            targetId = challengeId.toString(),
            detail = "competitionId=$competitionId, status=${challenge.status.name}, hints=${request.hints.size}",
        )
        return challenge.toResponse(emptySet())
    }

    @Transactional
    fun addAttachment(
        competitionId: Long,
        challengeId: Long,
        request: CreateAttachmentRequest,
        actorUsername: String,
    ): ChallengeResponse {
        val challenge = findEntity(competitionId, challengeId)
        registerAttachment(
            challenge = challenge,
            request = request,
            actorUsername = actorUsername,
            auditAction = "challenge.attachment.create",
            auditDetail = "competitionId=$competitionId, fileName=${request.fileName}, storageKey=${request.storageKey}",
        )
        return challenge.toResponse(emptySet())
    }

    @Transactional
    fun createAttachmentUploadSession(
        competitionId: Long,
        challengeId: Long,
        request: CreateAttachmentUploadSessionRequest,
        actorUsername: String,
    ): AttachmentUploadSessionResponse {
        val challenge = findEntity(competitionId, challengeId)
        assertAttachmentDraft(challenge, challengeId)
        val session = attachmentStorage.createUploadSession(
            competitionId = competitionId,
            challengeId = challengeId,
            actorUsername = actorUsername,
            fileName = request.fileName,
            contentType = request.contentType,
            sizeBytes = request.sizeBytes,
        )
        auditService.record(
            actorUsername = actorUsername,
            action = "challenge.attachment.upload-session.create",
            targetType = "challenge",
            targetId = challengeId.toString(),
            detail = "competitionId=$competitionId, fileName=${request.fileName}, sizeBytes=${request.sizeBytes}",
        )
        return AttachmentUploadSessionResponse(
            sessionId = session.sessionId,
            storageKey = session.storageKey,
            uploadUrl = "/api/v1/attachment-upload-sessions/${session.sessionId}",
            completionUrl = "/api/v1/attachment-upload-sessions/${session.sessionId}/complete",
            method = "PUT",
            expiresAt = session.expiresAt,
            requiredHeaders = mapOf("Content-Type" to request.contentType),
        )
    }

    fun uploadAttachmentContent(
        sessionId: UUID,
        body: ByteArray,
        contentType: String?,
    ) {
        attachmentStorage.stageUploadContent(sessionId, body, contentType)
    }

    @Transactional
    fun completeAttachmentUpload(sessionId: UUID): AttachmentResponse {
        val pendingUpload = attachmentStorage.consumePendingUpload(sessionId)
            ?: throw NotFoundException(
                code = "ATTACHMENT-404",
                title = "Attachment upload session not found",
                message = "Attachment upload session $sessionId does not exist",
            )
        val session = pendingUpload.session
        if (session.expiresAt.isBefore(Instant.now())) {
            throw ConflictException(
                code = "ATTACHMENT-002",
                title = "Attachment upload session expired",
                message = "Attachment upload session $sessionId has expired",
            )
        }

        val challenge = findEntity(session.competitionId, session.challengeId)
        val savedAttachment = registerAttachment(
            challenge = challenge,
            request = CreateAttachmentRequest(
                fileName = session.fileName,
                storageKey = session.storageKey,
                contentType = session.contentType,
                sizeBytes = session.sizeBytes,
            ),
            actorUsername = session.actorUsername,
            auditAction = "challenge.attachment.upload.complete",
            auditDetail = "competitionId=${session.competitionId}, fileName=${session.fileName}, storageKey=${session.storageKey}",
        )
        val attachmentId = savedAttachment.id ?: error("attachment id is required")
        attachmentStorage.persistCompletedUpload(attachmentId, pendingUpload)
        return savedAttachment.toResponse()
    }

    fun createAttachmentDownloadTicket(
        competitionId: Long,
        challengeId: Long,
        attachmentId: Long,
        includeDrafts: Boolean = false,
    ): AttachmentDownloadTicketResponse {
        val challenge = findEntity(competitionId, challengeId)
        if (!includeDrafts && challenge.status == ChallengeStatus.DRAFT) {
            throw NotFoundException(
                code = "CHALLENGE-404",
                title = "Challenge not found",
                message = "Challenge $challengeId does not exist in competition $competitionId",
            )
        }
        val attachment = attachmentRepository.findById(attachmentId)
            .filter { it.challenge?.id == challenge.id }
            .orElseThrow {
                NotFoundException(
                    code = "ATTACHMENT-404",
                    title = "Attachment not found",
                    message = "Attachment $attachmentId does not exist in challenge $challengeId",
                )
            }
        if (!attachmentStorage.hasAttachmentContent(attachmentId)) {
            throw ConflictException(
                code = "ATTACHMENT-005",
                title = "Attachment content unavailable",
                message = "Attachment $attachmentId has metadata only and no local uploaded content",
            )
        }
        val ticket = attachmentStorage.createDownloadTicket(attachmentId)
        return AttachmentDownloadTicketResponse(
            attachmentId = attachmentId,
            fileName = attachment.fileName,
            contentType = attachment.contentType,
            sizeBytes = attachment.sizeBytes,
            downloadUrl = "/api/v1/attachment-downloads/${ticket.ticketId}",
            expiresAt = ticket.expiresAt,
        )
    }

    fun downloadAttachment(ticketId: UUID): AttachmentDownloadPayload {
        val ticket = attachmentStorage.consumeDownloadTicket(ticketId)
            ?: throw NotFoundException(
                code = "ATTACHMENT-404",
                title = "Attachment download ticket not found",
                message = "Attachment download ticket $ticketId does not exist",
            )
        if (ticket.expiresAt.isBefore(Instant.now())) {
            throw ConflictException(
                code = "ATTACHMENT-006",
                title = "Attachment download ticket expired",
                message = "Attachment download ticket $ticketId has expired",
            )
        }
        val stored = attachmentStorage.readAttachmentContent(ticket.attachmentId)
            ?: throw ConflictException(
                code = "ATTACHMENT-005",
                title = "Attachment content unavailable",
                message = "Attachment ${ticket.attachmentId} has metadata only and no local uploaded content",
            )
        return AttachmentDownloadPayload(
            fileName = stored.fileName,
            contentType = stored.contentType,
            bytes = stored.bytes,
            sizeBytes = stored.sizeBytes,
        )
    }

    @Transactional
    fun transition(
        competitionId: Long,
        challengeId: Long,
        request: TransitionChallengeRequest,
        actorUsername: String,
    ): ChallengeResponse {
        val challenge = findEntity(competitionId, challengeId)
        val previousStatus = challenge.status
        val targetStatus = runCatching { ChallengeStatus.valueOf(request.targetStatus) }
            .getOrElse {
                throw ConflictException(
                    code = "CHALLENGE-002",
                    title = "Invalid target status",
                    message = "Challenge status '${request.targetStatus}' is not supported",
                )
            }

        if (previousStatus == targetStatus) {
            return challenge.toResponse(emptySet())
        }
        if (!isAllowedTransition(previousStatus, targetStatus)) {
            throw ConflictException(
                code = "CHALLENGE-001",
                title = "Invalid challenge transition",
                message = "Challenge $challengeId cannot transition from $previousStatus to $targetStatus",
            )
        }
        if (previousStatus == ChallengeStatus.DRAFT && targetStatus == ChallengeStatus.OPEN) {
            enforcePublishReadiness(challenge)
        }

        challenge.status = targetStatus
        auditService.record(
            actorUsername = actorUsername,
            action = "challenge.transition",
            targetType = "challenge",
            targetId = (challenge.id ?: error("challenge id is required")).toString(),
            detail = "competitionId=$competitionId, from=${previousStatus.name}, to=${targetStatus.name}",
        )
        return challenge.toResponse(emptySet())
    }

    fun get(
        competitionId: Long,
        challengeId: Long,
        includeDrafts: Boolean = false,
        viewerUsername: String? = null,
    ): ChallengeResponse {
        val challenge = findEntity(competitionId, challengeId)
        if (!includeDrafts && challenge.status == ChallengeStatus.DRAFT) {
            throw NotFoundException(
                code = "CHALLENGE-404",
                title = "Challenge not found",
                message = "Challenge $challengeId does not exist in competition $competitionId",
            )
        }
        return challenge.toResponse(resolveUnlockedHintIds(competitionId, viewerUsername))
    }

    @Transactional
    fun unlockHint(
        competitionId: Long,
        challengeId: Long,
        hintId: Long,
        request: UnlockHintRequest,
    ): UnlockHintResponse {
        val challenge = findEntity(competitionId, challengeId)
        val hint = hintRepository.findById(hintId)
            .filter { it.challenge?.id == challenge.id }
            .orElseThrow {
                NotFoundException(
                    code = "HINT-404",
                    title = "Hint not found",
                    message = "Hint $hintId does not exist in challenge $challengeId",
                )
            }

        val teamId = request.teamId ?: throw BadRequestException(
            code = "HINT-400",
            title = "Team id is required",
            message = "Hint unlock requires a team id",
        )
        val team = teamService.getEntity(competitionId, teamId)
        val existingUnlock = hintUnlockRepository.findByCompetitionIdAndTeamIdAndHintId(competitionId, teamId, hintId)
        if (existingUnlock != null) {
            return hint.toUnlockResponse(team)
        }
        if (team.totalScore < hint.cost) {
            throw ConflictException(
                code = "HINT-001",
                title = "Insufficient score",
                message = "Team $teamId needs at least ${hint.cost} points to unlock hint $hintId",
            )
        }

        hintUnlockRepository.save(
            HintUnlockEntity(
                competition = challenge.competition,
                team = team,
                hint = hint,
                cost = hint.cost,
                unlockedAt = Instant.now(),
            )
        )
        scoreEventRepository.save(
            ScoreEventEntity(
                competition = challenge.competition,
                team = team,
                type = ScoreEventType.HINT_UNLOCKED,
                points = -hint.cost,
                referenceType = "HINT_UNLOCK",
                referenceId = (hint.id ?: error("hint id is required")).toString(),
                actorType = "TEAM",
                actorId = (team.id ?: error("team id is required")).toString(),
                occurredAt = Instant.now(),
            )
        )
        team.totalScore -= hint.cost
        return hint.toUnlockResponse(team)
    }

    fun findEntity(competitionId: Long, challengeId: Long): ChallengeEntity =
        challengeRepository.findById(challengeId)
            .filter { it.competition?.id == competitionId }
            .orElseThrow {
                NotFoundException(
                    code = "CHALLENGE-404",
                    title = "Challenge not found",
                    message = "Challenge $challengeId does not exist in competition $competitionId",
                )
            }

    private fun resolveUnlockedHintIds(competitionId: Long, viewerUsername: String?): Set<Long> {
        if (viewerUsername == null) {
            return emptySet()
        }
        val viewerTeamId = teamService.findTeamIdByUsername(competitionId, viewerUsername) ?: return emptySet()
        return hintUnlockRepository.findAllByCompetitionIdAndTeamId(competitionId, viewerTeamId)
            .mapNotNull { it.hint?.id }
            .toSet()
    }

    private fun ChallengeEntity.toResponse(unlockedHintIds: Set<Long>): ChallengeResponse =
        ChallengeResponse(
            id = id ?: error("challenge id is required"),
            competitionId = competition?.id ?: error("competition id is required"),
            slug = slug,
            title = title,
            category = category,
            bodyMarkdown = bodyMarkdown,
            status = status.name,
            score = score,
            hints = hintRepository.findAllByChallengeIdOrderByDisplayOrderAscIdAsc(
                id ?: error("challenge id is required")
            ).map { hint ->
                val unlocked = unlockedHintIds.contains(hint.id)
                HintResponse(
                    id = hint.id ?: error("hint id is required"),
                    title = hint.title,
                    cost = hint.cost,
                    unlocked = unlocked,
                    bodyMarkdown = if (unlocked) hint.bodyMarkdown else null,
                )
            },
            attachments = attachmentRepository.findAllByChallengeIdOrderByIdAsc(
                id ?: error("challenge id is required")
            ).map { attachment ->
                AttachmentResponse(
                    id = attachment.id ?: error("attachment id is required"),
                    fileName = attachment.fileName,
                    storageKey = attachment.storageKey,
                    contentType = attachment.contentType,
                    sizeBytes = attachment.sizeBytes,
                    createdAt = attachment.createdAt,
                )
            },
        )

    private fun AttachmentEntity.toResponse(): AttachmentResponse =
        AttachmentResponse(
            id = id ?: error("attachment id is required"),
            fileName = fileName,
            storageKey = storageKey,
            contentType = contentType,
            sizeBytes = sizeBytes,
            createdAt = createdAt,
        )

    private fun enforceUpdatePolicy(challenge: ChallengeEntity, request: UpdateChallengeRequest) {
        if (challenge.status == ChallengeStatus.DRAFT) {
            if (request.flag.isBlank()) {
                throw BadRequestException(
                    code = "CHALLENGE-400",
                    title = "Flag is required",
                    message = "Challenge ${challenge.id} requires a flag while draft",
                )
            }
            return
        }
        val existingHints = hintRepository.findAllByChallengeIdOrderByDisplayOrderAscIdAsc(
            challenge.id ?: error("challenge id is required")
        )
        val immutableFieldsChanged = challenge.slug != request.slug ||
            challenge.score != request.score ||
            (request.flag.isNotBlank() && challenge.flagSecret != request.flag) ||
            existingHints.size != request.hints.size ||
            existingHints.zip(request.hints).any { (existingHint, requestedHint) ->
                existingHint.title != requestedHint.title ||
                    existingHint.bodyMarkdown != requestedHint.bodyMarkdown ||
                    existingHint.cost != requestedHint.cost
            }
        if (immutableFieldsChanged) {
            throw ConflictException(
                code = "CHALLENGE-003",
                title = "Immutable fields after publish",
                message = "Challenge ${challenge.id} can only modify title, category, and body after publish",
            )
        }
    }

    private fun enforcePublishReadiness(challenge: ChallengeEntity) {
        val challengeId = challenge.id ?: error("challenge id is required")
        if (challenge.slug.isBlank() || challenge.title.isBlank() || challenge.category.isBlank() || challenge.bodyMarkdown.isBlank() || challenge.flagSecret.isBlank()) {
            throw ConflictException(
                code = "CHALLENGE-005",
                title = "Challenge is not ready to publish",
                message = "Challenge $challengeId is missing required content for publish",
            )
        }
        val attachments = attachmentRepository.findAllByChallengeIdOrderByIdAsc(challengeId)
        val missingContentAttachment = attachments.firstOrNull { attachment ->
            val attachmentId = attachment.id ?: error("attachment id is required")
            !attachmentStorage.hasAttachmentContent(attachmentId)
        }
        if (missingContentAttachment != null) {
            throw ConflictException(
                code = "CHALLENGE-005",
                title = "Challenge is not ready to publish",
                message = "Challenge $challengeId has attachment metadata without uploaded content",
            )
        }
    }

    private fun isAllowedTransition(current: ChallengeStatus, target: ChallengeStatus): Boolean =
        when (current) {
            ChallengeStatus.DRAFT -> target == ChallengeStatus.OPEN
            ChallengeStatus.OPEN -> target == ChallengeStatus.CLOSED
            ChallengeStatus.CLOSED -> false
        }

    private fun registerAttachment(
        challenge: ChallengeEntity,
        request: CreateAttachmentRequest,
        actorUsername: String,
        auditAction: String,
        auditDetail: String,
    ): AttachmentEntity {
        assertAttachmentDraft(challenge, challenge.id ?: "unknown")
        val savedAttachment = attachmentRepository.save(
            AttachmentEntity(
                challenge = challenge,
                fileName = request.fileName,
                storageKey = request.storageKey,
                contentType = request.contentType,
                sizeBytes = request.sizeBytes,
                createdAt = Instant.now(),
            )
        )
        auditService.record(
            actorUsername = actorUsername,
            action = auditAction,
            targetType = "challenge",
            targetId = (challenge.id ?: error("challenge id is required")).toString(),
            detail = auditDetail,
        )
        return savedAttachment
    }

    private fun assertAttachmentDraft(challenge: ChallengeEntity, challengeId: Any) {
        if (challenge.status != ChallengeStatus.DRAFT) {
            throw ConflictException(
                code = "CHALLENGE-004",
                title = "Attachments locked after publish",
                message = "Challenge $challengeId attachments can only be added while draft",
            )
        }
    }

    private fun HintEntity.toUnlockResponse(team: io.flaggrid.team.infrastructure.TeamEntity): UnlockHintResponse =
        UnlockHintResponse(
            hintId = id ?: error("hint id is required"),
            teamId = team.id ?: error("team id is required"),
            cost = cost,
            unlocked = true,
            totalScore = team.totalScore,
            bodyMarkdown = bodyMarkdown,
        )

    data class AttachmentDownloadPayload(
        val fileName: String,
        val contentType: String,
        val bytes: ByteArray,
        val sizeBytes: Long,
    ) {
        val contentDisposition: String =
            ContentDisposition.attachment().filename(fileName).build().toString()
    }

}
