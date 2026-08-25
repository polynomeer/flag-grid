package io.flaggrid.integration.application

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "flaggrid.realtime.redis")
data class EventStreamRedisProperties(
    val enabled: Boolean = false,
    val channelPrefix: String = "flaggrid:competition-events",
)
