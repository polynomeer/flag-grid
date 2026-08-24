package io.flaggrid.announcement.infrastructure

import org.springframework.data.jpa.repository.JpaRepository

interface AnnouncementRepository : JpaRepository<AnnouncementEntity, Long> {
    fun findAllByCompetitionIdOrderByCreatedAtDescIdDesc(competitionId: Long): List<AnnouncementEntity>
}
