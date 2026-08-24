package io.flaggrid.team.infrastructure

import io.flaggrid.competition.infrastructure.CompetitionEntity
import io.flaggrid.team.domain.ScoreVisibility
import io.flaggrid.team.domain.TeamStatus
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import java.time.Instant

@Entity
@Table(name = "teams")
class TeamEntity(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "competition_id", nullable = false)
    var competition: CompetitionEntity? = null,
    @Column(nullable = false, length = 100)
    var name: String = "",
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    var status: TeamStatus = TeamStatus.ACTIVE,
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    var scoreVisibility: ScoreVisibility = ScoreVisibility.PUBLIC,
    @Column(nullable = false)
    var totalScore: Int = 0,
    @Column(nullable = false)
    var createdAt: Instant = Instant.now(),
)
