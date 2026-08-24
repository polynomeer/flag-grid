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
    private val stagedJobs = ConcurrentHashMap<Long, CompetitionExportBundle>()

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
        stagedJobs[jobId] = bundle
        val response = bundle.toJobResponse(jobId)
        auditService.record(
            actorUsername = actorUsername,
            action = "import-job.create",
            targetType = "import-job",
            targetId = jobId.toString(),
            detail = "sourceSlug=${bundle.competition.slug}, challenges=${response.challengeCount}",
        )
        return response
    }

    @Transactional
    fun applyImportJob(jobId: Long, request: ApplyImportJobRequest, actorUsername: String): ApplyImportJobResponse {
        val bundle = stagedJobs[jobId] ?: throw NotFoundException(
            code = "IMPORT-404",
            title = "Import job not found",
            message = "Import job $jobId does not exist",
        )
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

    private fun CompetitionExportBundle.toJobResponse(jobId: Long): ImportJobResponse =
        ImportJobResponse(
            jobId = jobId,
            status = "STAGED",
            sourceSlug = competition.slug,
            sourceTitle = competition.title,
            challengeCount = challenges.size,
            announcementCount = announcements.size,
            attachmentCount = challenges.sumOf { it.attachments.size },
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
}
