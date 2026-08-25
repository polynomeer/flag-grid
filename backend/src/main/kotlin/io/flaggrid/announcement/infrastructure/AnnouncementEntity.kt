package io.flaggrid.announcement.infrastructure

import io.flaggrid.competition.infrastructure.CompetitionEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.Lob
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import java.time.Instant

@Entity
@Table(name = "announcements")
class AnnouncementEntity(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "competition_id", nullable = false)
    var competition: CompetitionEntity? = null,
    @Column(nullable = false, length = 200)
    var title: String = "",
    @Lob
    @Column(nullable = false)
    var bodyMarkdown: String = "",
    @Column(nullable = false, length = 100)
    var authorUsername: String = "",
    @Column(nullable = false)
    var createdAt: Instant = Instant.now(),
)
