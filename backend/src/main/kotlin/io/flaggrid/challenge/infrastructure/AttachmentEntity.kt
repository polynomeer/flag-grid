package io.flaggrid.challenge.infrastructure

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import java.time.Instant

@Entity
@Table(name = "attachments")
class AttachmentEntity(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "challenge_id", nullable = false)
    var challenge: ChallengeEntity? = null,
    @Column(nullable = false, length = 255)
    var fileName: String = "",
    @Column(nullable = false, length = 500)
    var storageKey: String = "",
    @Column(nullable = false, length = 150)
    var contentType: String = "",
    @Column(nullable = false)
    var sizeBytes: Long = 0,
    @Column(nullable = false)
    var createdAt: Instant = Instant.now(),
)
