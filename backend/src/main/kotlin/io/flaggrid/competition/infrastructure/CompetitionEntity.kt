package io.flaggrid.competition.infrastructure

import io.flaggrid.competition.domain.CompetitionStatus
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant

@Entity
@Table(name = "competitions")
class CompetitionEntity(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,
    @Column(nullable = false, unique = true, length = 100)
    var slug: String = "",
    @Column(nullable = false, length = 200)
    var title: String = "",
    @Column(nullable = false, length = 32)
    var mode: String = "",
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    var status: CompetitionStatus = CompetitionStatus.DRAFT,
    var startsAt: Instant? = null,
    var freezesAt: Instant? = null,
    var endsAt: Instant? = null,
)
