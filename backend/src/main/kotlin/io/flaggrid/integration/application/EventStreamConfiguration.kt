package io.flaggrid.integration.application

import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.data.redis.connection.Message
import org.springframework.data.redis.connection.RedisConnectionFactory
import org.springframework.data.redis.listener.PatternTopic
import org.springframework.data.redis.listener.RedisMessageListenerContainer
import org.springframework.data.redis.listener.adapter.MessageListenerAdapter
import org.springframework.data.redis.core.StringRedisTemplate
import java.nio.charset.StandardCharsets
import java.util.UUID

@Configuration
@EnableConfigurationProperties(EventStreamRedisProperties::class)
class EventStreamConfiguration {
    @Bean
    @ConditionalOnProperty(prefix = "flaggrid.realtime.redis", name = ["enabled"], havingValue = "false", matchIfMissing = true)
    fun inMemoryCompetitionEventBroker(): CompetitionEventBroker = InMemoryCompetitionEventBroker()

    @Bean
    @ConditionalOnProperty(prefix = "flaggrid.realtime.redis", name = ["enabled"], havingValue = "true")
    fun redisCompetitionEventBroker(
        objectMapper: ObjectMapper,
        stringRedisTemplate: StringRedisTemplate,
        properties: EventStreamRedisProperties,
    ): RedisCompetitionEventBroker = RedisCompetitionEventBroker(
        objectMapper = objectMapper,
        channelPrefix = properties.channelPrefix,
        instanceId = UUID.randomUUID().toString(),
    ) { channel, payload ->
        stringRedisTemplate.convertAndSend(channel, payload)
    }

    @Bean
    @ConditionalOnProperty(prefix = "flaggrid.realtime.redis", name = ["enabled"], havingValue = "true")
    fun competitionEventBroker(redisCompetitionEventBroker: RedisCompetitionEventBroker): CompetitionEventBroker =
        redisCompetitionEventBroker

    @Bean
    @ConditionalOnProperty(prefix = "flaggrid.realtime.redis", name = ["enabled"], havingValue = "true")
    fun redisCompetitionEventListenerContainer(
        connectionFactory: RedisConnectionFactory,
        redisCompetitionEventBroker: RedisCompetitionEventBroker,
    ): RedisMessageListenerContainer =
        RedisMessageListenerContainer().apply {
            setConnectionFactory(connectionFactory)
            addMessageListener(
                MessageListenerAdapter(
                    RedisCompetitionEventMessageListener(redisCompetitionEventBroker)
                ),
                PatternTopic(redisCompetitionEventBroker.topicPattern())
            )
        }
}

class RedisCompetitionEventMessageListener(
    private val redisCompetitionEventBroker: RedisCompetitionEventBroker,
) {
    fun handleMessage(message: Message, pattern: ByteArray?) {
        redisCompetitionEventBroker.onRedisMessage(
            channel = String(message.channel, StandardCharsets.UTF_8),
            payload = String(message.body, StandardCharsets.UTF_8),
        )
    }
}
