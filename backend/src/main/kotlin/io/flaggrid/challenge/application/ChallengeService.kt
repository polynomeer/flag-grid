package io.flaggrid.challenge.application

import io.flaggrid.challenge.domain.ChallengeStatus
import io.flaggrid.challenge.infrastructure.ChallengeEntity
import io.flaggrid.challenge.infrastructure.ChallengeRepository
import io.flaggrid.competition.application.CompetitionService
import io.flaggrid.shared.domain.NotFoundException
import org.springframework.stereotype.Service

@Service
class ChallengeService(
    private val competitionService: CompetitionService,
    private val challengeRepository: ChallengeRepository,
) {
    fun list(competitionId: Long): List<ChallengeResponse> {
        competitionService.getEntity(competitionId)
        return challengeRepository.findAllByCompetitionIdOrderByIdAsc(competitionId)
            .map { it.toResponse() }
    }

    fun create(competitionId: Long, request: CreateChallengeRequest): ChallengeResponse {
        val competition = competitionService.getEntity(competitionId)
        return challengeRepository.save(
            ChallengeEntity(
                competition = competition,
                slug = request.slug,
                title = request.title,
                category = request.category,
                bodyMarkdown = request.bodyMarkdown,
                status = ChallengeStatus.OPEN,
                score = request.score,
                flagSecret = request.flag,
            )
        ).toResponse()
    }

    fun get(competitionId: Long, challengeId: Long): ChallengeResponse =
        findEntity(competitionId, challengeId).toResponse()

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

    private fun ChallengeEntity.toResponse(): ChallengeResponse =
        ChallengeResponse(
            id = id ?: error("challenge id is required"),
            competitionId = competition?.id ?: error("competition id is required"),
            slug = slug,
            title = title,
            category = category,
            bodyMarkdown = bodyMarkdown,
            status = status.name,
            score = score,
        )
}
