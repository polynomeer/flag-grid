package io.flaggrid.challenge.infrastructure

import org.springframework.data.jpa.repository.JpaRepository

interface AttachmentRepository : JpaRepository<AttachmentEntity, Long> {
    fun findAllByChallengeIdOrderByIdAsc(challengeId: Long): List<AttachmentEntity>
}
