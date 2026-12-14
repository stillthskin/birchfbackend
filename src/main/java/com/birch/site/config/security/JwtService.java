package com.birch.site.config.security;




import com.birch.site.user.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import java.security.Key;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Slf4j
public class JwtService {

    @Value("${application.security.jwt.secret-key}")
    private String secretKey;
    @Value("${application.security.jwt.expiration}")
    private long jwtExpiration;
    @Value("${application.security.jwt.refresh-token.expiration}")
    private long refreshExpiration;

    public static String getTokenFromRequest(HttpServletRequest request) {
        final String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith("Bearer ")) return null;
        return authHeader.substring(7);
    }

    private static Map<String, Object> generateExtraClaims(User user) {
        Map<String, Object> extraClaims = new HashMap<>();

        try {
//            // Profile names (formerly roles)
//            var profileNames = user.getProfiles().stream()
//                    .map(AppProfile::getName)
//                    .collect(Collectors.toList());
//
//            // All permissions - from both profiles AND direct permissions
//            var allPermissions = user.getAllPermissions().stream()
//                    .map(AppPermission::getName)
//                    .distinct()
//                    .collect(Collectors.toList());
//
//            // Direct permissions only (for auditing/display purposes)
//            var directPermissions = user.getDirectPermissions().stream()
//                    .map(AppPermission::getName)
//                    .collect(Collectors.toList());

//            extraClaims.put("profiles", profileNames); // Changed from "roles" to "profiles"
//            extraClaims.put("permissions", allPermissions);
//            extraClaims.put("directPermissions", directPermissions); // Added for clarity
            // Role as a one-element list: "profiles" is what extractRolesFromToken reads, "roles" is for the frontend.
            var roleNames = user.getRole() == null ? java.util.List.<String>of() : java.util.List.of(user.getRole().name());
            extraClaims.put("profiles", roleNames);
            extraClaims.put("roles", roleNames);
            extraClaims.put("userId", user.getUsrId());
            extraClaims.put("memberNo", user.getMemberNo());
            extraClaims.put("changePassword", user.getChangePassword() != null ? user.getChangePassword() : false);
            extraClaims.put("isFirstTimeLogin", user.isFirstTimeLogin());
            extraClaims.put("userStatus", user.getUsrStatus() != null ? user.getUsrStatus().name() : null);

            // Additional user info that might be useful
            if (user.getFirstname() != null && user.getLastname() != null) {
                extraClaims.put("fullName", user.getFirstname() + " " + user.getLastname());
            }

        } catch (Exception e) {
            log.error("Error generating JWT extra claims for user {}: {}", user.getUsrId(), e.getMessage());
            // Still include basic claims even if there's an error with extended claims
            extraClaims.put("userId", user.getUsrId());
        }

        return extraClaims;
    }



    public String extractUsername(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    public <T> T extractClaim(String token, Function<Claims, T> claimsResolver) {
        final Claims claims = extractAllClaims(token);
        return claimsResolver.apply(claims);
    }

    public String generateToken(User user) {
        Map<String, Object> extraClaims = generateExtraClaims(user);
        return buildToken(extraClaims, user, jwtExpiration);
    }

    public String generateRefreshToken(User user) {
        Map<String, Object> extraClaims = generateExtraClaims(user);
        return buildToken(extraClaims, user, refreshExpiration);
    }

    private String buildToken(Map<String, Object> extraClaims, User user, long expiration) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime expirationTime = now.plusSeconds(expiration);

        Date issuedAt = Date.from(now.atZone(ZoneId.systemDefault()).toInstant());
        Date expirationDate = Date.from(expirationTime.atZone(ZoneId.systemDefault()).toInstant());

        return Jwts.builder()
                .setClaims(extraClaims)
                .setId(String.valueOf(user.getUsrId()))
                .setSubject(user.getUsername())
                .setIssuedAt(issuedAt)
                .setExpiration(expirationDate)
                .signWith(getSignInKey(), SignatureAlgorithm.HS256)
                .compact();
    }

    public boolean isTokenValid(String token, UserDetails userDetails) {
        try {
            final String username = extractUsername(token);
            return (username.equals(userDetails.getUsername())) && !isTokenExpired(token);
        } catch (Exception e) {
            log.error("Token validation error: {}", e.getMessage());
            return false;
        }
    }

    private boolean isTokenExpired(String token) {
        try {
            Date expiration = extractExpiration(token);
            return expiration.before(new Date());
        } catch (Exception e) {
            log.error("Error checking token expiration: {}", e.getMessage());
            return true; // Considered expired if we can't read the expiration
        }
    }

    private Date extractExpiration(String token) {
        return extractClaim(token, Claims::getExpiration);
    }

    private Claims extractAllClaims(String token) {
        try {
            return Jwts.parserBuilder()
                    .setSigningKey(getSignInKey())
                    .build()
                    .parseClaimsJws(token)
                    .getBody();
        } catch (Exception e) {
            log.error("Error extracting claims from token: {}", e.getMessage());
            throw new IllegalArgumentException("Invalid JWT token", e);
        }
    }

    private Key getSignInKey() {
        try {
            byte[] keyBytes = Decoders.BASE64.decode(secretKey);
            return Keys.hmacShaKeyFor(keyBytes);
        } catch (Exception e) {
            log.error("Error creating signing key: {}", e.getMessage());
            throw new IllegalArgumentException("Invalid secret key", e);
        }
    }

    // Additional helper methods for claim extraction
    public Long extractUserId(String token) {
        return extractClaim(token, claims -> claims.get("userId", Long.class));
    }

    public Long extractOrganizationId(String token) {
        return extractClaim(token, claims -> claims.get("organizationId", Long.class));
    }

    public Boolean extractChangePassword(String token) {
        return extractClaim(token, claims -> claims.get("changePassword", Boolean.class));
    }

    public Boolean extractIsFirstTimeLogin(String token) {
        return extractClaim(token, claims -> claims.get("isFirstTimeLogin", Boolean.class));
    }


}
