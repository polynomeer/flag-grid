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
    var s3: S3Properties = S3Properties()

    class S3Properties {
        var bucket: String = "flaggrid-attachments"
        var region: String = "ap-northeast-2"
        var endpoint: String? = null
        var accessKey: String? = null
        var secretKey: String? = null
        var pathStyleAccess: Boolean = true
        var keyPrefix: String = "attachments"
    }
}
