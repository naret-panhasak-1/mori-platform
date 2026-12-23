package com.mori.media;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Image storage settings (prefix mori.media). Images are kept in an S3-compatible bucket (AWS S3, Cloudflare R2 or
 * MinIO); only the public URL is stored in PostgreSQL. Uploads are off until {@code enabled} is true.
 *
 * @param enabled       turns uploads on; the backend refuses to start if it is on and a setting below is missing
 * @param endpoint      S3 API endpoint of R2 or MinIO; leave empty for AWS S3
 * @param region        AWS region, or "auto" for Cloudflare R2
 * @param bucket        bucket name
 * @param accessKey     access key id
 * @param secretKey     secret access key
 * @param publicBaseUrl where the bucket is publicly readable (CDN or public bucket URL), without a trailing slash;
 *                      an object stored under key K is shown to customers at publicBaseUrl/K
 * @param pathStyle     path-style addressing (needed for MinIO and most self-hosted S3); R2 and AWS accept either
 * @param maxBytes      largest image accepted
 */
@ConfigurationProperties(prefix = "mori.media")
public record MediaProperties(
        @DefaultValue("false") boolean enabled,
        String endpoint,
        @DefaultValue("auto") String region,
        String bucket,
        String accessKey,
        String secretKey,
        String publicBaseUrl,
        @DefaultValue("true") boolean pathStyle,
        @DefaultValue("4194304") long maxBytes) {
}
