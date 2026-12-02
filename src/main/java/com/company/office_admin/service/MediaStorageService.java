package com.company.office_admin.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Handles media uploads to either S3-compatible object storage (AWS S3, Cloudflare R2, GCS S3-interop)
 * or local disk storage, avoiding base64 bloat in the relational database.
 */
@Service
public class MediaStorageService {

    private static final Logger log = LoggerFactory.getLogger(MediaStorageService.class);

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            "png", "jpg", "jpeg", "webp", "gif", "mp4", "webm", "mov"
    );

    private static final Map<String, String> CONTENT_TYPES = Map.of(
            "png", "image/png",
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "webp", "image/webp",
            "gif", "image/gif",
            "mp4", "video/mp4",
            "webm", "video/webm",
            "mov", "video/quicktime"
    );

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @Value("${app.storage.type:local}")
    private String storageType;

    @Value("${app.storage.local-dir:uploads}")
    private String localDir;

    @Value("${app.storage.s3.bucket:}")
    private String s3Bucket;

    @Value("${app.storage.s3.region:us-east-1}")
    private String s3Region;

    @Value("${app.storage.s3.access-key:}")
    private String s3AccessKey;

    @Value("${app.storage.s3.secret-key:}")
    private String s3SecretKey;

    @Value("${app.storage.s3.endpoint:}")
    private String s3Endpoint;

    @Value("${app.storage.s3.public-base-url:}")
    private String s3PublicBaseUrl;

    public record StoredMedia(String url, String mediaType, String fileName, long sizeBytes, String provider) {}

    public StoredMedia store(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Uploaded file is empty.");
        }

        String originalName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "upload.bin";
        String ext = extractSafeExtension(originalName, file.getContentType());
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new IllegalArgumentException("Unsupported media format '." + ext + "'. Allowed: " + ALLOWED_EXTENSIONS);
        }

        String mediaType = Set.of("mp4", "webm", "mov").contains(ext) ? "Video" : "Image";
        String contentType = CONTENT_TYPES.getOrDefault(ext, "application/octet-stream");
        byte[] bytes = file.getBytes();

        LocalDate today = LocalDate.now();
        String key = String.format("%d/%02d/%s.%s", today.getYear(), today.getMonthValue(), UUID.randomUUID(), ext);

        if (isS3Configured()) {
            String url = uploadToS3(key, bytes, contentType);
            return new StoredMedia(url, mediaType, originalName, bytes.length, "s3");
        }

        String url = saveToLocalDisk(key, bytes);
        return new StoredMedia(url, mediaType, originalName, bytes.length, "local");
    }

    public boolean isS3Configured() {
        return "s3".equalsIgnoreCase(storageType)
                && isNotBlank(s3Bucket)
                && isNotBlank(s3AccessKey)
                && isNotBlank(s3SecretKey);
    }

    private String saveToLocalDisk(String key, byte[] bytes) throws IOException {
        Path basePath = Paths.get(localDir).toAbsolutePath().normalize();
        Path target = basePath.resolve(key).normalize();
        if (!target.startsWith(basePath)) {
            throw new SecurityException("Invalid upload path.");
        }
        Files.createDirectories(target.getParent());
        Files.write(target, bytes);
        log.info("Stored uploaded media locally at {}", target);
        return "/uploads/" + key.replace("\\", "/");
    }

    private String uploadToS3(String objectKey, byte[] payload, String contentType) {
        try {
            String host = resolveS3Host();
            String scheme = (s3Endpoint != null && s3Endpoint.startsWith("http://")) ? "http" : "https";
            String pathPrefix = (s3Endpoint != null && !s3Endpoint.isBlank()) ? "/" + s3Bucket : "";
            String canonicalUri = pathPrefix + "/" + objectKey;
            String targetUrl = scheme + "://" + host + canonicalUri;

            ZonedDateTime now = ZonedDateTime.now(ZoneOffset.UTC);
            String amzDate = now.format(DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'"));
            String dateStamp = now.format(DateTimeFormatter.ofPattern("yyyyMMdd"));
            String payloadHash = sha256Hex(payload);

            String canonicalHeaders = "content-type:" + contentType + "\n"
                    + "host:" + host + "\n"
                    + "x-amz-content-sha256:" + payloadHash + "\n"
                    + "x-amz-date:" + amzDate + "\n";
            String signedHeaders = "content-type;host;x-amz-content-sha256;x-amz-date";

            String canonicalRequest = "PUT\n" + canonicalUri + "\n\n" + canonicalHeaders + "\n" + signedHeaders + "\n" + payloadHash;
            String credentialScope = dateStamp + "/" + s3Region + "/s3/aws4_request";
            String stringToSign = "AWS4-HMAC-SHA256\n" + amzDate + "\n" + credentialScope + "\n" + sha256Hex(canonicalRequest.getBytes(StandardCharsets.UTF_8));

            byte[] signingKey = getSignatureKey(s3SecretKey, dateStamp, s3Region, "s3");
            String signature = bytesToHex(hmacSha256(signingKey, stringToSign));
            String authorization = "AWS4-HMAC-SHA256 Credential=" + s3AccessKey + "/" + credentialScope
                    + ", SignedHeaders=" + signedHeaders + ", Signature=" + signature;

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(targetUrl))
                    .header("Content-Type", contentType)
                    .header("x-amz-content-sha256", payloadHash)
                    .header("x-amz-date", amzDate)
                    .header("Authorization", authorization)
                    .PUT(HttpRequest.BodyPublishers.ofByteArray(payload))
                    .timeout(Duration.ofSeconds(30))
                    .build();

            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw new IllegalStateException("S3 upload failed with HTTP " + resp.statusCode() + ": " + resp.body());
            }

            if (isNotBlank(s3PublicBaseUrl)) {
                String base = s3PublicBaseUrl.replaceAll("/+$", "");
                return base + "/" + objectKey;
            }
            return targetUrl;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to upload media to S3 object storage: " + e.getMessage(), e);
        }
    }

    private String resolveS3Host() {
        if (isNotBlank(s3Endpoint)) {
            return URI.create(s3Endpoint.trim()).getAuthority();
        }
        return s3Bucket + ".s3." + s3Region + ".amazonaws.com";
    }

    private String extractSafeExtension(String filename, String contentType) {
        int dot = filename.lastIndexOf('.');
        if (dot >= 0 && dot < filename.length() - 1) {
            String ext = filename.substring(dot + 1).toLowerCase().replaceAll("[^a-z0-9]", "");
            if (ALLOWED_EXTENSIONS.contains(ext)) {
                return ext;
            }
        }
        if (contentType != null) {
            for (Map.Entry<String, String> entry : CONTENT_TYPES.entrySet()) {
                if (entry.getValue().equalsIgnoreCase(contentType)) {
                    return entry.getKey();
                }
            }
        }
        return "invalid";
    }

    private static byte[] hmacSha256(byte[] key, String data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] getSignatureKey(String key, String dateStamp, String regionName, String serviceName) throws Exception {
        byte[] kSecret = ("AWS4" + key).getBytes(StandardCharsets.UTF_8);
        byte[] kDate = hmacSha256(kSecret, dateStamp);
        byte[] kRegion = hmacSha256(kDate, regionName);
        byte[] kService = hmacSha256(kRegion, serviceName);
        return hmacSha256(kService, "aws4_request");
    }

    private static String sha256Hex(byte[] input) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        return bytesToHex(md.digest(input));
    }

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    private boolean isNotBlank(String s) {
        return s != null && !s.isBlank();
    }
}
