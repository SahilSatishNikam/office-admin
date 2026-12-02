package com.company.office_admin;

import com.company.office_admin.entity.SocialPost;
import com.company.office_admin.security.LoginAttemptService;
import com.company.office_admin.security.TokenEncryptorConverter;
import com.company.office_admin.service.NotificationDeliveryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
}
