package com.company.office_admin;

import com.company.office_admin.entity.SocialPost;
import com.company.office_admin.security.LoginAttemptService;
import com.company.office_admin.security.TokenEncryptorConverter;
import com.company.office_admin.service.NotificationDeliveryService;
import com.company.office_admin.service.SocialPublishingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("dev")
class OfficeAdminApplicationTests {

	@Autowired
	private WebApplicationContext context;

	@Autowired
	private TokenEncryptorConverter tokenEncryptorConverter;

	@Autowired
	private LoginAttemptService loginAttemptService;

	@Autowired
	private NotificationDeliveryService notificationDeliveryService;

	@Autowired
	private SocialPublishingService socialPublishingService;

	private MockMvc mockMvc;

	@BeforeEach
	void setup() {
		mockMvc = MockMvcBuilders.webAppContextSetup(context)
				.apply(springSecurity())
				.build();
	}

	@Test
	void contextLoads() {
	}

	@Test
	void tokenEncryptorEncryptsAndDecryptsAtRest() {
		String rawToken = "ya29.real_secret_oauth_token_12345";
		String encrypted = tokenEncryptorConverter.convertToDatabaseColumn(rawToken);
		assertNotNull(encrypted);
		assertTrue(encrypted.startsWith("ENC:v1:"));
		assertNotEquals(rawToken, encrypted);
		assertEquals(rawToken, tokenEncryptorConverter.convertToEntityAttribute(encrypted));
	}

	@Test
	void loginAttemptServiceLocksAfterFiveFailures() {
		String user = "rate_limit_test_user";
		assertFalse(loginAttemptService.isBlocked(user));
		for (int i = 0; i < 5; i++) {
			loginAttemptService.loginFailed(user);
		}
		assertTrue(loginAttemptService.isBlocked(user));
		loginAttemptService.loginSucceeded(user);
		assertFalse(loginAttemptService.isBlocked(user));
	}

	@Test
	void loginAndForgotPasswordPagesDoNotExposeHardcodedPasswords() throws Exception {
		mockMvc.perform(get("/login"))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("admin123"))))
				.andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("designer123"))));

		mockMvc.perform(get("/forgot-password"))
				.andExpect(status().isOk());
	}

	@Test
	@WithMockUser(username = "admin", roles = {"ADMIN"})
	void apiRejectsMissingCsrfAndAcceptsValidCsrf() throws Exception {
		// Missing CSRF token should be forbidden (403)
		mockMvc.perform(post("/api/dashboard/sync-live"))
				.andExpect(status().isForbidden());

		// Valid CSRF token succeeds (200)
		mockMvc.perform(post("/api/dashboard/sync-live").with(csrf()))
				.andExpect(status().isOk());
	}

	@Test
	@WithMockUser(username = "designer", roles = {"GRAPHIC_DESIGNER"})
	void graphicDesignerCannotAccessAdminOnlySections() throws Exception {
		mockMvc.perform(get("/accounts"))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/settings"))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/folders/graphics"))
				.andExpect(status().isOk());
	}

	@Test
	void notificationRoutingSendsAllToPrimaryAndOnlyGraphicSpecificToDesigner() {
		String allEmail = notificationDeliveryService.getDefaultEmail();
		String graphicEmail = notificationDeliveryService.getGraphicEmail();
		assertNotNull(allEmail);
		assertFalse(allEmail.isBlank());

		SocialPost carouselPost = new SocialPost();
		carouselPost.setMediaType("Carousel");
		List<String> graphicRecipients = notificationDeliveryService.resolveEmailRecipients(carouselPost, false);
		assertTrue(graphicRecipients.contains(allEmail));
		if (graphicEmail != null && !graphicEmail.isBlank()) {
			assertTrue(graphicRecipients.contains(graphicEmail));
		}

		SocialPost videoPost = new SocialPost();
		videoPost.setMediaType("Video");
		List<String> videoRecipients = notificationDeliveryService.resolveEmailRecipients(videoPost, false);
		assertTrue(videoRecipients.contains(allEmail));
		if (graphicEmail != null && !graphicEmail.isBlank()) {
			assertFalse(videoRecipients.contains(graphicEmail));
		}

		SocialPost threadPost = new SocialPost();
		threadPost.setMediaType("Thread");
		List<String> threadRecipients = notificationDeliveryService.resolveEmailRecipients(threadPost, false);
		assertTrue(threadRecipients.contains(allEmail));
		if (graphicEmail != null && !graphicEmail.isBlank()) {
			assertFalse(threadRecipients.contains(graphicEmail));
		}
	}

	@Test
	void actuatorHealthEndpointIsPublicAndUp() throws Exception {
		mockMvc.perform(get("/actuator/health"))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("UP")));
	}

	@Test
	@WithMockUser(username = "designer", roles = {"GRAPHIC_DESIGNER"})
	void actuatorMetricsRestrictedToAdminOnly() throws Exception {
		mockMvc.perform(get("/actuator/metrics"))
				.andExpect(status().isForbidden());
	}

	@Test
	@WithMockUser(username = "admin", roles = {"ADMIN"})
	void mediaUploadValidatesExtensionsAndStoresSafeLocalFiles() throws Exception {
		MockMultipartFile badFile = new MockMultipartFile("file", "payload.exe", "application/octet-stream", new byte[]{1, 2, 3});
		mockMvc.perform(multipart("/api/media/upload").file(badFile).with(csrf()))
				.andExpect(status().isBadRequest());

		MockMultipartFile goodFile = new MockMultipartFile("file", "banner.png", "image/png", new byte[]{(byte) 137, 80, 78, 71});
		MvcResult result = mockMvc.perform(multipart("/api/media/upload").file(goodFile).with(csrf()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.mediaType").value("Image"))
				.andReturn();

		String body = result.getResponse().getContentAsString();
		String url = body.replaceAll(".*\"url\":\"([^\"]+)\".*", "$1");
		if (url.startsWith("/uploads/")) {
			Path saved = Paths.get("uploads", url.substring("/uploads/".length())).toAbsolutePath().normalize();
			assertTrue(Files.exists(saved));
			Files.deleteIfExists(saved);
		}
	}

	@Test
	void socialPublishingFallsBackCleanlyWhenNoOAuthTokenConnected() {
		SocialPost post = new SocialPost();
		post.setPlatform("LinkedIn");
		post.setPlatformClass("linkedin");
		post.setCaption("Production verification post");

		SocialPublishingService.PublishOutcome outcome = socialPublishingService.publishPost(post);
		assertFalse(outcome.failed());
		assertFalse(outcome.publishedRemotely());
	}
}
