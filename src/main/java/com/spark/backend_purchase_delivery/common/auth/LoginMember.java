package com.spark.backend_purchase_delivery.common.auth;

import com.spark.backend_purchase_delivery.common.error.BusinessException;
import com.spark.backend_purchase_delivery.common.error.ErrorCode;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

@Component
public class LoginMember {

	public static final String MEMBER_UUID_HEADER = "X-Member-UUID";
	public static final String INTERNAL_TOKEN_HEADER = "X-Internal-Token";
	private static final String LOCAL_INTERNAL_SECRET = "ZmVkY2JhOTg3NjU0MzIxMGZlZGNiYTk4NzY1NDMyMTA=";
	private static final long INTERNAL_TOKEN_TTL_MINUTES = 1L;

	private final SecretKey internalKey;

	public LoginMember(Environment environment) {
		String secret = environment.getProperty("GATEWAY_INTERNAL_TOKEN_SECRET");
		if (secret == null || secret.isBlank()) {
			if (requiresDeployedSecret(environment.getActiveProfiles())) {
				throw new IllegalStateException("GATEWAY_INTERNAL_TOKEN_SECRET is required");
			}
			secret = LOCAL_INTERNAL_SECRET;
		}
		this.internalKey = Keys.hmacShaKeyFor(Base64.getDecoder().decode(secret.trim()));
	}

	public String issueInternalToken(UUID memberId) {
		Instant now = Instant.now();
		return Jwts.builder()
				.subject(memberId.toString())
				.issuedAt(Date.from(now))
				.expiration(Date.from(now.plus(INTERNAL_TOKEN_TTL_MINUTES, ChronoUnit.MINUTES)))
				.signWith(internalKey)
				.compact();
	}

	private static boolean requiresDeployedSecret(String[] profiles) {
		return Arrays.stream(profiles).anyMatch(profile -> "prod".equals(profile) || "dev".equals(profile));
	}

	public UUID requireMatching(UUID requestedMemberId) {
		if (requestedMemberId == null) {
			throw new BusinessException(ErrorCode.MISSING_MEMBER_UUID);
		}
		if (!requestedMemberId.equals(loggedInMemberId())) {
			throw new BusinessException(ErrorCode.NOT_AUTHORIZED_OTHER);
		}
		return requestedMemberId;
	}

	private UUID loggedInMemberId() {
		ServletRequestAttributes attributes =
				(ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
		if (attributes == null) {
			throw new BusinessException(ErrorCode.NOT_AUTHORIZED_OTHER);
		}
		String token = attributes.getRequest().getHeader(INTERNAL_TOKEN_HEADER);
		if (token == null || token.isBlank()) {
			throw new BusinessException(ErrorCode.NOT_AUTHORIZED_OTHER);
		}
		try {
			var claims = Jwts.parser()
					.verifyWith(internalKey)
					.build()
					.parseSignedClaims(token)
					.getPayload();
			// payment-bound 등 상태 변경 API는 exp 없는 토큰을 허용하지 않는다.
			if (claims.getExpiration() == null) {
				throw new BusinessException(ErrorCode.NOT_AUTHORIZED_OTHER);
			}
			return UUID.fromString(claims.getSubject());
		} catch (BusinessException exception) {
			throw exception;
		} catch (RuntimeException exception) {
			throw new BusinessException(ErrorCode.NOT_AUTHORIZED_OTHER);
		}
	}
}
