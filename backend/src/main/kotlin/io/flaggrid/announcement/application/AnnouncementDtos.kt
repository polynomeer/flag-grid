package io.flaggrid.announcement.application

import jakarta.validation.constraints.NotBlank
import java.time.Instant

data class CreateAnnouncementRequest(
    @field:NotBlank val title: String,
    @field:NotBlank val bodyMarkdown: String,
)

data class AnnouncementResponse(
    val id: Long,
    val competitionId: Long,
    val title: String,
    val bodyMarkdown: String,
    val authorUsername: String,
    val createdAt: Instant,
)
