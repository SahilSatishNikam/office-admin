package com.company.office_admin.service;

import com.company.office_admin.entity.SocialAccount;
import com.company.office_admin.entity.SocialPost;
import com.company.office_admin.repository.SocialAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Publishes posts to connected social platforms via OAuth 2.0 APIs when an OAuth access token is linked.
 * If an account was linked manually without OAuth tokens, gracefully records local publication.
 */
@Service
public class SocialPublishingService {

    private static final Logger log = LoggerFactory.getLogger(SocialPublishingService.class);

    private final SocialAccountRepository accountRepository;
    private final SocialOAuthService oauthService;
    private final RestTemplate restTemplate;

    public record PublishOutcome(boolean publishedRemotely, boolean failed, String externalPostId, String externalPostUrl, String errorMessage) {
        public static PublishOutcome localOnly() {
            return new PublishOutcome(false, false, null, null, null);
        }
        public static PublishOutcome success(String id, String url) {
            return new PublishOutcome(true, false, id, url, null);
        }
        public static PublishOutcome failure(String error) {
            return new PublishOutcome(false, true, null, null, error);
        }
    }

    public SocialPublishingService(SocialAccountRepository accountRepository,
                                   SocialOAuthService oauthService) {
        this.accountRepository = accountRepository;
        this.oauthService = oauthService;
        this.restTemplate = new RestTemplate();
    }

    public PublishOutcome publishPost(SocialPost post) {
        if (post == null || post.getPlatformClass() == null) {
            return PublishOutcome.localOnly();
        }

        Optional<SocialAccount> accountOpt = accountRepository.findByConnectedTrue().stream()
                .filter(a -> post.getPlatformClass().equalsIgnoreCase(a.getBadgeClass())
                        && a.isOauthConnected()
                        && a.getAccessToken() != null && !a.getAccessToken().isBlank())
                .findFirst();

        if (accountOpt.isEmpty()) {
            log.info("No live OAuth token connected for {} — recording local publication for post ID {}.", post.getPlatform(), post.getId());
            return PublishOutcome.localOnly();
        }

        SocialAccount account = oauthService.refreshAccessTokenIfNeeded(accountOpt.get());
        String badge = account.getBadgeClass().toLowerCase();

        try {
            return switch (badge) {
                case "linkedin" -> publishToLinkedIn(account, post);
                case "twitter" -> publishToTwitter(account, post);
                case "facebook" -> publishToFacebook(account, post);
                case "instagram" -> publishToInstagram(account, post);
                default -> PublishOutcome.localOnly();
            };
        } catch (Exception e) {
            log.error("Remote publish failed for post ID {} on {}: {}", post.getId(), post.getPlatform(), e.getMessage());
            return PublishOutcome.failure(e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    private PublishOutcome publishToLinkedIn(SocialAccount account, SocialPost post) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(account.getAccessToken());
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Restli-Protocol-Version", "2.0.0");

        String authorUrn = account.getExternalId() != null && account.getExternalId().startsWith("urn:")
                ? account.getExternalId()
                : "urn:li:person:" + account.getExternalId();

        Map<String, Object> payload = Map.of(
                "author", authorUrn,
                "lifecycleState", "PUBLISHED",
                "specificContent", Map.of(
                        "com.linkedin.ugc.ShareContent", Map.of(
                                "shareCommentary", Map.of("text", post.getCaption()),
                                "shareMediaCategory", "NONE"
                        )
                ),
                "visibility", Map.of("com.linkedin.ugc.MemberNetworkVisibility", "PUBLIC")
        );

        ResponseEntity<Map> resp = restTemplate.postForEntity("https://api.linkedin.com/v2/ugcPosts", new HttpEntity<>(payload, headers), Map.class);
        String id = resp.getBody() != null && resp.getBody().get("id") != null ? String.valueOf(resp.getBody().get("id")) : resp.getHeaders().getFirst("x-restli-id");
        String url = id != null ? "https://www.linkedin.com/feed/update/" + id : null;
        return PublishOutcome.success(id, url);
    }

    @SuppressWarnings("unchecked")
    private PublishOutcome publishToTwitter(SocialAccount account, SocialPost post) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(account.getAccessToken());
        headers.setContentType(MediaType.APPLICATION_JSON);

        String text = post.getCaption();
        if (text != null && text.length() > 280) {
            text = text.substring(0, 277) + "...";
        }
        ResponseEntity<Map> resp = restTemplate.postForEntity("https://api.twitter.com/2/tweets", new HttpEntity<>(Map.of("text", text != null ? text : ""), headers), Map.class);
        Map<String, Object> data = resp.getBody() != null ? (Map<String, Object>) resp.getBody().get("data") : null;
        String id = data != null ? String.valueOf(data.get("id")) : null;
        String url = id != null ? "https://x.com/i/web/status/" + id : null;
        return PublishOutcome.success(id, url);
    }

    @SuppressWarnings("unchecked")
    private PublishOutcome publishToFacebook(SocialAccount account, SocialPost post) {
        String pageId = account.getExternalId() != null ? account.getExternalId() : "me";
        StringBuilder urlBuilder = new StringBuilder("https://graph.facebook.com/v19.0/")
                .append(pageId)
                .append("/feed?message=")
                .append(enc(post.getCaption()))
                .append("&access_token=")
                .append(enc(account.getAccessToken()));
        if (post.getMediaUrl() != null && post.getMediaUrl().startsWith("https://")) {
            urlBuilder.append("&link=").append(enc(post.getMediaUrl()));
        }

        Map<String, Object> resp = restTemplate.postForObject(urlBuilder.toString(), null, Map.class);
        String id = resp != null && resp.get("id") != null ? String.valueOf(resp.get("id")) : null;
        return PublishOutcome.success(id, id != null ? "https://www.facebook.com/" + id : null);
    }

    @SuppressWarnings("unchecked")
    private PublishOutcome publishToInstagram(SocialAccount account, SocialPost post) {
        if (post.getMediaUrl() == null || !post.getMediaUrl().startsWith("http")) {
            return PublishOutcome.failure("Instagram Graph API requires a publicly reachable HTTPS image or video URL.");
        }
        String igUserId = account.getExternalId();
        boolean isVideo = post.isVideo();
        String mediaParam = isVideo ? "video_url" : "image_url";
        String createContainerUrl = "https://graph.facebook.com/v19.0/" + igUserId + "/media?"
                + mediaParam + "=" + enc(post.getMediaUrl())
                + (isVideo ? "&media_type=REELS" : "")
                + "&caption=" + enc(post.getCaption())
                + "&access_token=" + enc(account.getAccessToken());

        Map<String, Object> containerResp = restTemplate.postForObject(createContainerUrl, null, Map.class);
        String creationId = containerResp != null ? String.valueOf(containerResp.get("id")) : null;
        if (creationId == null || "null".equals(creationId)) {
            return PublishOutcome.failure("Instagram failed to create media container.");
        }

        String publishUrl = "https://graph.facebook.com/v19.0/" + igUserId + "/media_publish?creation_id="
                + enc(creationId) + "&access_token=" + enc(account.getAccessToken());
        Map<String, Object> publishResp = restTemplate.postForObject(publishUrl, null, Map.class);
        String postId = publishResp != null ? String.valueOf(publishResp.get("id")) : creationId;
        return PublishOutcome.success(postId, "https://www.instagram.com/");
    }

    private String enc(String val) {
        return URLEncoder.encode(val != null ? val : "", StandardCharsets.UTF_8);
    }
}
