package io.flaggrid.competition.application

import io.flaggrid.competition.domain.CompetitionStatus
import io.flaggrid.competition.infrastructure.CompetitionEntity
import io.flaggrid.competition.infrastructure.CompetitionRepository
import io.flaggrid.shared.domain.NotFoundException
import org.springframework.stereotype.Service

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
