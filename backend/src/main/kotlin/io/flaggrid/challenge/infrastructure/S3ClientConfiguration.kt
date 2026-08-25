package io.flaggrid.challenge.infrastructure

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.S3Configuration
import software.amazon.awssdk.services.s3.presigner.S3Presigner
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.net.URI

@Configuration
@ConditionalOnProperty(prefix = "flaggrid.attachments", name = ["provider"], havingValue = "s3")
class S3ClientConfiguration(
    private val properties: AttachmentStorageProperties,
) {
    @Bean
    fun s3Client(): S3Client {
        val credentialsProvider = credentialsProvider()
        val builder = S3Client.builder()
            .region(Region.of(properties.s3.region))
            .credentialsProvider(credentialsProvider)
            .serviceConfiguration(
                S3Configuration.builder()
                    .pathStyleAccessEnabled(properties.s3.pathStyleAccess)
                    .build()
            )
        val endpoint = properties.s3.endpoint
        if (endpoint != null) {
            builder.endpointOverride(URI.create(endpoint))
        }
        return builder.build()
    }

    @Bean
    fun s3Presigner(): S3Presigner {
        val credentialsProvider = credentialsProvider()
        val builder = S3Presigner.builder()
            .region(Region.of(properties.s3.region))
            .credentialsProvider(credentialsProvider)
            .serviceConfiguration(
                S3Configuration.builder()
                    .pathStyleAccessEnabled(properties.s3.pathStyleAccess)
                    .build()
            )
        val endpoint = properties.s3.endpoint
        if (endpoint != null) {
            builder.endpointOverride(URI.create(endpoint))
        }
        return builder.build()
    }

    private fun credentialsProvider() =
        if (!properties.s3.accessKey.isNullOrBlank() && !properties.s3.secretKey.isNullOrBlank()) {
            StaticCredentialsProvider.create(
                AwsBasicCredentials.create(properties.s3.accessKey, properties.s3.secretKey)
            )
        } else {
            DefaultCredentialsProvider.create()
        }
}
