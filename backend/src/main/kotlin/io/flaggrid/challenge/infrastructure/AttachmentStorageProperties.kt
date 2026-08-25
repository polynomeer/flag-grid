package io.flaggrid.challenge.infrastructure

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.stereotype.Component

@Component
@ConfigurationProperties(prefix = "flaggrid.attachments")
class AttachmentStorageProperties {
    var provider: String = "local"
    var localRoot: String = "./backend-data/attachments"
    var uploadSessionTtlSeconds: Long = 900
    var downloadTicketTtlSeconds: Long = 600
}
