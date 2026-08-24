package io.flaggrid.competition.application

import io.flaggrid.competition.domain.CompetitionStatus
import io.flaggrid.competition.infrastructure.CompetitionEntity
import io.flaggrid.competition.infrastructure.CompetitionRepository
import io.flaggrid.shared.domain.ConflictException
import io.flaggrid.shared.domain.NotFoundException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class CompetitionService(
    private val competitionRepository: CompetitionRepository,
) {
    fun list(): List<CompetitionResponse> =
        competitionRepository.findAll()
            .sortedBy { it.id }
            .map { it.toResponse() }

    fun create(request: CreateCompetitionRequest): CompetitionResponse =
        competitionRepository.save(
            CompetitionEntity(
                slug = request.slug,
                title = request.title,
                mode = request.mode,
                status = CompetitionStatus.DRAFT,
                startsAt = request.startsAt,
                freezesAt = request.freezesAt,
                endsAt = request.endsAt,
            )
        ).toResponse()

    fun getEntity(id: Long): CompetitionEntity =
        competitionRepository.findById(id).orElseThrow {
            NotFoundException(
                code = "COMPETITION-404",
                title = "Competition not found",
                message = "Competition $id does not exist",
            )
        }

    fun get(id: Long): CompetitionResponse = getEntity(id).toResponse()

    @Transactional
    fun transition(id: Long, request: TransitionCompetitionRequest): CompetitionResponse {
        val competition = getEntity(id)
        val targetStatus = runCatching { CompetitionStatus.valueOf(request.targetStatus) }
            .getOrElse {
                throw ConflictException(
                    code = "COMPETITION-002",
                    title = "Invalid target status",
                    message = "Competition status '${request.targetStatus}' is not supported",
                )
            }

        if (competition.status == targetStatus) {
            return competition.toResponse()
        }
        if (!isAllowedTransition(competition.status, targetStatus)) {
            throw ConflictException(
                code = "COMPETITION-001",
                title = "Invalid competition transition",
                message = "Competition ${competition.id} cannot transition from ${competition.status} to $targetStatus",
            )
        }

        competition.status = targetStatus
        return competition.toResponse()
    }

    private fun isAllowedTransition(current: CompetitionStatus, target: CompetitionStatus): Boolean =
        when (current) {
            CompetitionStatus.DRAFT -> target == CompetitionStatus.READY
            CompetitionStatus.READY -> target == CompetitionStatus.RUNNING
            CompetitionStatus.RUNNING -> target == CompetitionStatus.FROZEN || target == CompetitionStatus.FINISHED
            CompetitionStatus.FROZEN -> target == CompetitionStatus.FINISHED
            CompetitionStatus.FINISHED -> false
        }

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
