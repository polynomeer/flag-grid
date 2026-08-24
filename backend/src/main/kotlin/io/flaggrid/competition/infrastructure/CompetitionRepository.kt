package io.flaggrid.competition.infrastructure

import org.springframework.data.jpa.repository.JpaRepository

interface CompetitionRepository : JpaRepository<CompetitionEntity, Long>
