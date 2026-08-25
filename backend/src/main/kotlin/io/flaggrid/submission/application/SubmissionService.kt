package io.flaggrid.submission.application

import io.flaggrid.challenge.application.ChallengeService
import io.flaggrid.challenge.domain.ChallengeStatus
import io.flaggrid.competition.application.CompetitionService
import io.flaggrid.competition.domain.CompetitionStatus
import io.flaggrid.integration.application.EventStreamService
import io.flaggrid.shared.domain.BadRequestException
import io.flaggrid.shared.domain.ConflictException
import io.flaggrid.submission.domain.SubmissionResult
import io.flaggrid.submission.infrastructure.ChallengeSolveEntity
import io.flaggrid.submission.infrastructure.ChallengeSolveRepository
import io.flaggrid.submission.infrastructure.SubmissionEntity
import io.flaggrid.submission.infrastructure.SubmissionRepository
import io.flaggrid.scoring.domain.ScoreEventType
import io.flaggrid.scoring.infrastructure.ScoreEventEntity
import io.flaggrid.scoring.infrastructure.ScoreEventRepository
import io.flaggrid.team.application.TeamService
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

@Service
class SubmissionService(
    private val competitionService: CompetitionService,
    private val challengeService: ChallengeService,
    private val teamService: TeamService,
    private val submissionRepository: SubmissionRepository,
    private val challengeSolveRepository: ChallengeSolveRepository,
    private val scoreEventRepository: ScoreEventRepository,
    private val eventStreamService: EventStreamService,
) {
    @Transactional
    fun submit(
        competitionId: Long,
        challengeId: Long,
        idempotencyKey: String,
        request: SubmitFlagRequest,
    ): SubmissionResponse {
        val competition = competitionService.getEntity(competitionId)
        val challenge = challengeService.findEntity(competitionId, challengeId)
        val teamId = request.teamId ?: error("validated team id is required")
        val team = teamService.getEntity(competitionId, teamId)
        val requestId = try {
            UUID.fromString(idempotencyKey)
        } catch (_: IllegalArgumentException) {
            throw BadRequestException(
                code = "SUBMISSION-400",
                title = "Invalid idempotency key",
                message = "Idempotency-Key must be a valid UUID",
            )
        }

        if (competition.status != CompetitionStatus.RUNNING) {
            throw ConflictException(
                code = "SUBMISSION-001",
                title = "Competition is not accepting submissions",
                message = "Competition $competitionId must be RUNNING to accept submissions",
            )
        }
        if (challenge.status != ChallengeStatus.OPEN) {
            throw ConflictException(
                code = "SUBMISSION-002",
                title = "Challenge is not open",
                message = "Challenge $challengeId must be OPEN to accept submissions",
            )
        }

        val existingSubmission = submissionRepository.findByCompetitionIdAndRequestId(competitionId, requestId)
        if (existingSubmission.isPresent) {
            return existingSubmission.get().toResponse()
        }

        if (challengeSolveRepository.existsByCompetitionIdAndTeamIdAndChallengeId(competitionId, teamId, challengeId)) {
            throw ConflictException(
                code = "SUBMISSION-003",
                title = "Already solved",
                message = "Team $teamId already solved challenge $challengeId",
            )
        }

        val result = if (request.flag == challenge.flagSecret) SubmissionResult.CORRECT else SubmissionResult.INCORRECT
        val awardedScore = if (result == SubmissionResult.CORRECT) challenge.score else 0

        val submission = submissionRepository.save(
            SubmissionEntity(
                competition = competition,
                requestId = requestId,
                team = team,
                challenge = challenge,
                result = result,
                awardedScore = awardedScore,
                submittedAt = Instant.now(),
            )
        )

        if (result == SubmissionResult.CORRECT) {
            try {
                challengeSolveRepository.saveAndFlush(
                    ChallengeSolveEntity(
                        competition = competition,
                        team = team,
                        challenge = challenge,
                        score = challenge.score,
                        solvedAt = submission.submittedAt,
                    )
                )
            } catch (_: DataIntegrityViolationException) {
                throw ConflictException(
                    code = "SUBMISSION-003",
                    title = "Already solved",
                    message = "Team $teamId already solved challenge $challengeId",
                )
            }
            scoreEventRepository.save(
                ScoreEventEntity(
                    competition = competition,
                    team = team,
                    type = ScoreEventType.CHALLENGE_SOLVED,
                    points = challenge.score,
                    referenceType = "SUBMISSION",
                    referenceId = (submission.id ?: error("submission id is required")).toString(),
                    actorType = "TEAM",
                    actorId = (team.id ?: error("team id is required")).toString(),
                    occurredAt = submission.submittedAt,
                )
            )
            team.totalScore += challenge.score
            eventStreamService.appendCompetitionEvent(
                competitionId = competitionId,
                aggregateType = "submission",
                aggregateId = (submission.id ?: error("submission id is required")).toString(),
                eventType = "submission.correct",
                payload = mapOf(
                    "competitionId" to competitionId,
                    "submissionId" to submission.id,
                    "teamId" to teamId,
                    "teamName" to team.name,
                    "challengeId" to challengeId,
                    "awardedScore" to challenge.score,
                ),
            )
        }

        return submission.toResponse()
    }

    private fun SubmissionEntity.toResponse(): SubmissionResponse =
        SubmissionResponse(
            submissionId = id ?: error("submission id is required"),
            result = result.name,
            awardedScore = awardedScore,
        )
}
