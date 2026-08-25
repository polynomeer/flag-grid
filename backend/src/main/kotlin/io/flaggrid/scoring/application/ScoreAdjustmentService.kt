package io.flaggrid.scoring.application

import io.flaggrid.audit.application.AuditService
import io.flaggrid.competition.application.CompetitionService
import io.flaggrid.integration.application.EventStreamService
import io.flaggrid.scoring.domain.ScoreEventType
import io.flaggrid.scoring.infrastructure.ScoreEventEntity
import io.flaggrid.scoring.infrastructure.ScoreEventRepository
import io.flaggrid.shared.domain.BadRequestException
import io.flaggrid.team.application.TeamService
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

@Service
class ScoreAdjustmentService(
    private val competitionService: CompetitionService,
    private val teamService: TeamService,
    private val scoreEventRepository: ScoreEventRepository,
    private val auditService: AuditService,
    private val eventStreamService: EventStreamService,
) {
    @Transactional
    fun adjust(
        idempotencyKey: String,
        request: CreateScoreAdjustmentRequest,
        actorUsername: String,
        actorRole: String,
    ): ScoreAdjustmentResponse {
        val competitionId = request.competitionId ?: throw validationError("competitionId")
        val teamId = request.teamId ?: throw validationError("teamId")
        val points = request.points ?: throw validationError("points")
        if (points == 0) {
            throw BadRequestException(
                code = "SCORE-001",
                title = "Invalid score adjustment",
                message = "Score adjustment points must not be zero",
            )
        }

        val existingEvent = scoreEventRepository.findByCompetitionIdAndTypeAndReferenceTypeAndReferenceId(
            competitionId = competitionId,
            type = ScoreEventType.MANUAL_ADJUSTMENT,
            referenceType = "SCORE_ADJUSTMENT",
            referenceId = idempotencyKey,
        )
        if (existingEvent != null) {
            val existingTeamId = existingEvent.team?.id ?: error("team id is required")
            if (existingTeamId != teamId || existingEvent.points != points) {
                throw BadRequestException(
                    code = "SCORE-003",
                    title = "Idempotency key conflict",
                    message = "Idempotency key $idempotencyKey is already bound to a different score adjustment",
                )
            }
            val existingTeam = teamService.getEntity(competitionId, teamId)
            return existingEvent.toResponse(existingTeam.totalScore, request.reason)
        }

        val competition = competitionService.getEntity(competitionId)
        val team = teamService.getEntity(competitionId, teamId)
        team.totalScore += points

        val savedEvent = scoreEventRepository.save(
            ScoreEventEntity(
                competition = competition,
                team = team,
                type = ScoreEventType.MANUAL_ADJUSTMENT,
                points = points,
                referenceType = "SCORE_ADJUSTMENT",
                referenceId = idempotencyKey,
                actorType = actorRole,
                actorId = actorUsername,
                occurredAt = Instant.now(),
            )
        )
        auditService.record(
            actorUsername = actorUsername,
            action = "score.adjust",
            targetType = "team",
            targetId = teamId.toString(),
            detail = "competitionId=$competitionId, points=$points, reason=${request.reason}",
        )
        eventStreamService.appendCompetitionEvent(
            competitionId = competitionId,
            aggregateType = "team",
            aggregateId = teamId.toString(),
            eventType = "score.adjusted",
            payload = mapOf(
                "competitionId" to competitionId,
                "teamId" to teamId,
                "teamName" to team.name,
                "points" to points,
                "reason" to request.reason,
                "totalScore" to team.totalScore,
            ),
        )
        return savedEvent.toResponse(team.totalScore, request.reason)
    }

    private fun validationError(fieldName: String) =
        BadRequestException(
            code = "SCORE-002",
            title = "Missing score adjustment field",
            message = "Score adjustment requires $fieldName",
        )

    private fun ScoreEventEntity.toResponse(totalScore: Int, reason: String): ScoreAdjustmentResponse =
        ScoreAdjustmentResponse(
            scoreEventId = id ?: error("score event id is required"),
            competitionId = competition?.id ?: error("competition id is required"),
            teamId = team?.id ?: error("team id is required"),
            points = points,
            totalScore = totalScore,
            reason = reason,
        )
}
