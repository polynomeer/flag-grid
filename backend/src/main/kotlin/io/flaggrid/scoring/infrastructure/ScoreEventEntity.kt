package io.flaggrid.scoring.infrastructure

import io.flaggrid.competition.infrastructure.CompetitionEntity
import io.flaggrid.scoring.domain.ScoreEventType
import io.flaggrid.team.infrastructure.TeamEntity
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
@Table(name = "score_events")
class ScoreEventEntity(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "competition_id", nullable = false)
    var competition: CompetitionEntity? = null,
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "team_id", nullable = false)
    var team: TeamEntity? = null,
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    var type: ScoreEventType = ScoreEventType.CHALLENGE_SOLVED,
    @Column(nullable = false)
    var points: Int = 0,
    @Column(nullable = false, length = 32)
    var referenceType: String = "",
    @Column(nullable = false, length = 100)
    var referenceId: String = "",
    @Column(nullable = false, length = 32)
    var actorType: String = "",
    @Column(nullable = false, length = 100)
    var actorId: String = "",
    @Column(nullable = false)
    var occurredAt: Instant = Instant.now(),
)
