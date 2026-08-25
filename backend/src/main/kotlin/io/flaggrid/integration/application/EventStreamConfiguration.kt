package io.flaggrid.integration.application

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class EventStreamConfiguration {
    @Bean
    fun competitionEventBroker(): CompetitionEventBroker = InMemoryCompetitionEventBroker()
}
