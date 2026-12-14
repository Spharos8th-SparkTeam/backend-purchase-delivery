package com.spark.backend_purchase_delivery.common.auth;

import com.spark.backend_purchase_delivery.common.error.BusinessException;
import com.spark.backend_purchase_delivery.common.error.ErrorCode;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LoginMemberTest {

	private static final UUID MEMBER_ID = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
	private static final byte[] SECRET = Base64.getDecoder().decode(
			"ZmVkY2JhOTg3NjU0MzIxMGZlZGNiYTk4NzY1NDMyMTA=");

	@AfterEach
	void clearRequest() {
		RequestContextHolder.resetRequestAttributes();
	}

	@Test
	void prodFailsWhenInternalSecretIsMissing() {
		MockEnvironment environment = new MockEnvironment();
		environment.setActiveProfiles("prod");

		assertThatThrownBy(() -> new LoginMember(environment))
				.isInstanceOf(IllegalStateException.class);
	}

	@Test
	void devFailsWhenInternalSecretIsMissing() {
		MockEnvironment environment = new MockEnvironment();
		environment.setActiveProfiles("dev");

		assertThatThrownBy(() -> new LoginMember(environment))
				.isInstanceOf(IllegalStateException.class);
	}

	@Test
	void acceptsRequestedUuidWhenItMatchesTheGatewayToken() {
		bind(token(MEMBER_ID));

		assertThat(new LoginMember(new MockEnvironment()).requireMatching(MEMBER_ID)).isEqualTo(MEMBER_ID);
	}

	@Test
	void rejectsRequestedUuidThatDiffersFromTheGatewayToken() {
		bind(token(MEMBER_ID));

		assertThatThrownBy(() -> new LoginMember(new MockEnvironment()).requireMatching(UUID.randomUUID()))
				.isInstanceOf(BusinessException.class)
				.extracting(exception -> ((BusinessException) exception).getErrorCode())
				.isEqualTo(ErrorCode.NOT_AUTHORIZED_OTHER);
	}

	@Test
	void issueInternalTokenIncludesExpiration() {
		LoginMember loginMember = new LoginMember(new MockEnvironment());
		String issued = loginMember.issueInternalToken(MEMBER_ID);

		var claims = Jwts.parser()
				.verifyWith(Keys.hmacShaKeyFor(SECRET))
				.build()
				.parseSignedClaims(issued)
				.getPayload();

		assertThat(claims.getSubject()).isEqualTo(MEMBER_ID.toString());
		assertThat(claims.getExpiration()).isNotNull();
		assertThat(claims.getExpiration().toInstant()).isAfter(Instant.now());
		assertThat(claims.getIssuedAt()).isNotNull();
	}

	@Test
	void rejectsTokenWithoutExpiration() {
		String token = Jwts.builder()
				.subject(MEMBER_ID.toString())
				.signWith(Keys.hmacShaKeyFor(SECRET))
				.compact();
		bind(token);

		assertThatThrownBy(() -> new LoginMember(new MockEnvironment()).requireMatching(MEMBER_ID))
				.isInstanceOf(BusinessException.class)
				.extracting(exception -> ((BusinessException) exception).getErrorCode())
				.isEqualTo(ErrorCode.NOT_AUTHORIZED_OTHER);
	}

	@Test
	void rejectsExpiredToken() {
		String token = Jwts.builder()
				.subject(MEMBER_ID.toString())
				.expiration(Date.from(Instant.now().minus(1, ChronoUnit.MINUTES)))
				.signWith(Keys.hmacShaKeyFor(SECRET))
				.compact();
		bind(token);

		assertThatThrownBy(() -> new LoginMember(new MockEnvironment()).requireMatching(MEMBER_ID))
				.isInstanceOf(BusinessException.class)
				.extracting(exception -> ((BusinessException) exception).getErrorCode())
				.isEqualTo(ErrorCode.NOT_AUTHORIZED_OTHER);
	}

	@Test
	void rejectsInvalidSignature() {
		byte[] otherSecret = Base64.getDecoder().decode(
				"MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=");
		String token = Jwts.builder()
				.subject(MEMBER_ID.toString())
				.expiration(Date.from(Instant.now().plus(1, ChronoUnit.MINUTES)))
				.signWith(Keys.hmacShaKeyFor(otherSecret))
				.compact();
		bind(token);

		assertThatThrownBy(() -> new LoginMember(new MockEnvironment()).requireMatching(MEMBER_ID))
				.isInstanceOf(BusinessException.class)
				.extracting(exception -> ((BusinessException) exception).getErrorCode())
				.isEqualTo(ErrorCode.NOT_AUTHORIZED_OTHER);
	}

	private static void bind(String internalToken) {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.addHeader(LoginMember.INTERNAL_TOKEN_HEADER, internalToken);
		RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
	}

	private static String token(UUID memberId) {
		return Jwts.builder()
				.subject(memberId.toString())
				.expiration(Date.from(Instant.now().plus(1, ChronoUnit.MINUTES)))
				.signWith(Keys.hmacShaKeyFor(SECRET))
				.compact();
	}
}
