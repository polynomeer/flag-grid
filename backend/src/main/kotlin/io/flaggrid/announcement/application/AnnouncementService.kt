package io.flaggrid.announcement.application

import io.flaggrid.audit.application.AuditService
import io.flaggrid.announcement.infrastructure.AnnouncementEntity
import io.flaggrid.announcement.infrastructure.AnnouncementRepository
import io.flaggrid.competition.application.CompetitionService
import io.flaggrid.integration.application.EventStreamService
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

@Service
class AnnouncementService(
    private val competitionService: CompetitionService,
    private val announcementRepository: AnnouncementRepository,
    private val auditService: AuditService,
    private val eventStreamService: EventStreamService,
) {
    fun list(competitionId: Long): List<AnnouncementResponse> {
        competitionService.getEntity(competitionId)
        return announcementRepository.findAllByCompetitionIdOrderByCreatedAtDescIdDesc(competitionId)
            .map { it.toResponse() }
    }

    @Transactional
    fun create(
        competitionId: Long,
        request: CreateAnnouncementRequest,
        actorUsername: String,
    ): AnnouncementResponse {
        val competition = competitionService.getEntity(competitionId)
        val announcement = announcementRepository.save(
            AnnouncementEntity(
                competition = competition,
                title = request.title,
                bodyMarkdown = request.bodyMarkdown,
                authorUsername = actorUsername,
                createdAt = Instant.now(),
            )
        )
        auditService.record(
            actorUsername = actorUsername,
            action = "announcement.create",
            targetType = "announcement",
            targetId = (announcement.id ?: error("announcement id is required")).toString(),
            detail = "competitionId=$competitionId, title=${announcement.title}",
        )
        eventStreamService.appendCompetitionEvent(
            competitionId = competitionId,
            aggregateType = "announcement",
            aggregateId = (announcement.id ?: error("announcement id is required")).toString(),
            eventType = "announcement.created",
            payload = mapOf(
                "announcementId" to announcement.id,
                "competitionId" to competitionId,
                "title" to announcement.title,
            ),
        )
        return announcement.toResponse()
    }

    private fun AnnouncementEntity.toResponse(): AnnouncementResponse =
        AnnouncementResponse(
            id = id ?: error("announcement id is required"),
            competitionId = competition?.id ?: error("competition id is required"),
            title = title,
            bodyMarkdown = bodyMarkdown,
            authorUsername = authorUsername,
            createdAt = createdAt,
        )
}
