package io.flaggrid.integration.application

import io.flaggrid.announcement.infrastructure.AnnouncementEntity
import io.flaggrid.announcement.infrastructure.AnnouncementRepository
import io.flaggrid.audit.application.AuditService
import io.flaggrid.challenge.domain.ChallengeStatus
import io.flaggrid.challenge.infrastructure.AttachmentEntity
import io.flaggrid.challenge.infrastructure.AttachmentRepository
import io.flaggrid.challenge.infrastructure.ChallengeEntity
import io.flaggrid.challenge.infrastructure.ChallengeRepository
import io.flaggrid.challenge.infrastructure.HintEntity
import io.flaggrid.challenge.infrastructure.HintRepository
import io.flaggrid.competition.application.CompetitionResponse
import io.flaggrid.competition.domain.CompetitionStatus
import io.flaggrid.competition.infrastructure.CompetitionEntity
import io.flaggrid.competition.infrastructure.CompetitionRepository
import io.flaggrid.shared.domain.ConflictException
import io.flaggrid.shared.domain.NotFoundException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

@Service
class ImportExportService(
    private val competitionRepository: CompetitionRepository,
    private val challengeRepository: ChallengeRepository,
    private val hintRepository: HintRepository,
    private val attachmentRepository: AttachmentRepository,
    private val announcementRepository: AnnouncementRepository,
    private val auditService: AuditService,
) {
    private val nextJobId = AtomicLong(1)
    private val stagedJobs = ConcurrentHashMap<Long, StagedImportJob>()

    fun exportCompetition(competitionId: Long, actorUsername: String): CompetitionExportBundle {
        val competition = competitionRepository.findById(competitionId).orElseThrow {
            NotFoundException(
                code = "COMPETITION-404",
                title = "Competition not found",
                message = "Competition $competitionId does not exist",
            )
        }
        val challenges = challengeRepository.findAllByCompetitionIdOrderByIdAsc(competitionId)
        val announcements = announcementRepository.findAllByCompetitionIdOrderByCreatedAtDescIdDesc(competitionId)
        val bundle = CompetitionExportBundle(
            exportVersion = "v1",
            exportedAt = Instant.now(),
            competition = ExportCompetition(
                slug = competition.slug,
                title = competition.title,
                mode = competition.mode,
                startsAt = competition.startsAt,
                freezesAt = competition.freezesAt,
                endsAt = competition.endsAt,
            ),
            challenges = challenges.map { challenge ->
                ExportChallenge(
                    slug = challenge.slug,
                    title = challenge.title,
                    category = challenge.category,
                    bodyMarkdown = challenge.bodyMarkdown,
                    score = challenge.score,
                    flag = challenge.flagSecret,
                    hints = hintRepository.findAllByChallengeIdOrderByDisplayOrderAscIdAsc(
                        challenge.id ?: error("challenge id is required")
                    ).map { hint ->
                        ExportHint(
                            title = hint.title,
                            bodyMarkdown = hint.bodyMarkdown,
                            cost = hint.cost,
                        )
                    },
                    attachments = attachmentRepository.findAllByChallengeIdOrderByIdAsc(
                        challenge.id ?: error("challenge id is required")
                    ).map { attachment ->
                        ExportAttachment(
                            fileName = attachment.fileName,
                            storageKey = attachment.storageKey,
                            contentType = attachment.contentType,
                            sizeBytes = attachment.sizeBytes,
                        )
                    },
                )
            },
            announcements = announcements.map { announcement ->
                ExportAnnouncement(
                    title = announcement.title,
                    bodyMarkdown = announcement.bodyMarkdown,
                    authorUsername = announcement.authorUsername,
                    createdAt = announcement.createdAt,
                )
            },
        )
        auditService.record(
            actorUsername = actorUsername,
            action = "competition.export",
            targetType = "competition",
            targetId = competitionId.toString(),
            detail = "challenges=${bundle.challenges.size}, announcements=${bundle.announcements.size}",
        )
        return bundle
    }

    fun createImportJob(request: CreateImportJobRequest, actorUsername: String): ImportJobResponse {
        val bundle = request.bundle ?: error("bundle is required")
        val jobId = nextJobId.getAndIncrement()
        val stagedJob = validateBundle(jobId, bundle)
        stagedJobs[jobId] = stagedJob
        val response = stagedJob.toResponse()
        auditService.record(
            actorUsername = actorUsername,
            action = "import-job.create",
            targetType = "import-job",
            targetId = jobId.toString(),
            detail = "sourceSlug=${bundle.competition.slug}, challenges=${response.challengeCount}",
        )
        return response
    }

    fun getImportJob(jobId: Long): ImportJobResponse =
        stagedJobs[jobId]?.toResponse()
            ?: throw NotFoundException(
                code = "IMPORT-404",
                title = "Import job not found",
                message = "Import job $jobId does not exist",
            )

    @Transactional
    fun applyImportJob(jobId: Long, request: ApplyImportJobRequest, actorUsername: String): ApplyImportJobResponse {
        val stagedJob = stagedJobs[jobId] ?: throw NotFoundException(
            code = "IMPORT-404",
            title = "Import job not found",
            message = "Import job $jobId does not exist",
        )
        if (!stagedJob.canApply) {
            throw ConflictException(
                code = "IMPORT-001",
                title = "Import job is not applicable",
                message = "Import job $jobId has validation errors and cannot be applied",
            )
        }
        val bundle = stagedJob.bundle
        val competition = competitionRepository.save(
            CompetitionEntity(
                slug = request.targetSlug,
                title = request.targetTitle,
                mode = bundle.competition.mode,
                status = CompetitionStatus.DRAFT,
                startsAt = bundle.competition.startsAt,
                freezesAt = bundle.competition.freezesAt,
                endsAt = bundle.competition.endsAt,
            )
        )
        bundle.challenges.forEach { exported ->
            val savedChallenge = challengeRepository.save(
                ChallengeEntity(
                    competition = competition,
                    slug = exported.slug,
                    title = exported.title,
                    category = exported.category,
                    bodyMarkdown = exported.bodyMarkdown,
                    status = ChallengeStatus.DRAFT,
                    score = exported.score,
                    flagSecret = exported.flag,
                )
            )
            exported.hints.forEachIndexed { index, hint ->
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
            exported.attachments.forEach { attachment ->
                attachmentRepository.save(
                    AttachmentEntity(
                        challenge = savedChallenge,
                        fileName = attachment.fileName,
                        storageKey = attachment.storageKey,
                        contentType = attachment.contentType,
                        sizeBytes = attachment.sizeBytes,
                        createdAt = Instant.now(),
                    )
                )
            }
        }
        bundle.announcements.forEach { announcement ->
            announcementRepository.save(
                AnnouncementEntity(
                    competition = competition,
                    title = announcement.title,
                    bodyMarkdown = announcement.bodyMarkdown,
                    authorUsername = announcement.authorUsername,
                    createdAt = announcement.createdAt,
                )
            )
        }
        stagedJobs.remove(jobId)
        auditService.record(
            actorUsername = actorUsername,
            action = "import-job.apply",
            targetType = "competition",
            targetId = (competition.id ?: error("competition id is required")).toString(),
            detail = "jobId=$jobId, sourceSlug=${bundle.competition.slug}, importedChallenges=${bundle.challenges.size}",
        )
        return ApplyImportJobResponse(
            jobId = jobId,
            importedCompetition = competition.toResponse(),
            challengeCount = bundle.challenges.size,
            announcementCount = bundle.announcements.size,
            attachmentCount = bundle.challenges.sumOf { it.attachments.size },
        )
    }

    private fun validateBundle(jobId: Long, bundle: CompetitionExportBundle): StagedImportJob {
        val errors = mutableListOf<ImportValidationIssue>()
        val warnings = mutableListOf<ImportValidationIssue>()

        if (bundle.exportVersion != "v1") {
            errors += ImportValidationIssue(
                code = "IMPORT-VAL-001",
                message = "Only exportVersion=v1 bundles are supported",
            )
        }

        val duplicateChallengeSlugs = bundle.challenges.groupingBy { it.slug }.eachCount()
            .filterValues { it > 1 }
            .keys
        duplicateChallengeSlugs.forEach { slug ->
            errors += ImportValidationIssue(
                code = "IMPORT-VAL-002",
                message = "Challenge slug '$slug' appears more than once in the bundle",
            )
        }

        val duplicateAttachmentKeys = bundle.challenges.flatMap { it.attachments }.groupingBy { it.storageKey }.eachCount()
            .filterValues { it > 1 }
            .keys
        duplicateAttachmentKeys.forEach { storageKey ->
            warnings += ImportValidationIssue(
                code = "IMPORT-VAL-101",
                message = "Attachment storageKey '$storageKey' appears more than once in the bundle",
            )
        }

        if (bundle.challenges.isEmpty()) {
            warnings += ImportValidationIssue(
                code = "IMPORT-VAL-102",
                message = "Bundle does not contain any challenges",
            )
        }

        return StagedImportJob(
            jobId = jobId,
            bundle = bundle,
            validationErrors = errors,
            validationWarnings = warnings,
        )
    }

    private fun StagedImportJob.toResponse(): ImportJobResponse =
        ImportJobResponse(
            jobId = jobId,
            status = if (validationErrors.isEmpty()) "STAGED" else "INVALID",
            sourceSlug = bundle.competition.slug,
            sourceTitle = bundle.competition.title,
            challengeCount = bundle.challenges.size,
            announcementCount = bundle.announcements.size,
            attachmentCount = bundle.challenges.sumOf { it.attachments.size },
            validationErrors = validationErrors,
            validationWarnings = validationWarnings,
            canApply = validationErrors.isEmpty(),
        )

    private fun CompetitionEntity.toResponse(): CompetitionResponse =
        CompetitionResponse(
            id = id ?: error("competition id is required"),
            slug = slug,
            title = title,
            mode = mode,
            status = status.name,
            startsAt = startsAt,
            freezesAt = freezesAt,
            endsAt = endsAt,
        )

    private data class StagedImportJob(
        val jobId: Long,
        val bundle: CompetitionExportBundle,
        val validationErrors: List<ImportValidationIssue>,
        val validationWarnings: List<ImportValidationIssue>,
    ) {
        val canApply: Boolean = validationErrors.isEmpty()
    }
}
