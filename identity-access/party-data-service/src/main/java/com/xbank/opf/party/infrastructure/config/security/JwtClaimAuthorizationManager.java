package com.xbank.opf.party.infrastructure.config.security;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

final class JwtClaimAuthorizationManager implements AuthorizationManager<RequestAuthorizationContext> {
    private final OpenFinanceSecurityProperties properties;
    private final String requiredAudience;
    private final Set<String> allowedIdentityTypes;
    private final Set<String> requiredAuthorities;
    private final Clock clock;
    private final DpopProofValidator dpopProofValidator;

    JwtClaimAuthorizationManager(
            OpenFinanceSecurityProperties properties,
            String requiredAudience,
            Set<String> allowedIdentityTypes,
            Set<String> requiredAuthorities
    ) {
        this(properties, requiredAudience, allowedIdentityTypes, requiredAuthorities, Clock.systemUTC(), new DpopProofValidator());
    }

    JwtClaimAuthorizationManager(
            OpenFinanceSecurityProperties properties,
            String requiredAudience,
            Set<String> allowedIdentityTypes,
            Set<String> requiredAuthorities,
            DpopProofValidator dpopProofValidator
    ) {
        this(properties, requiredAudience, allowedIdentityTypes, requiredAuthorities, Clock.systemUTC(), dpopProofValidator);
    }

    JwtClaimAuthorizationManager(
            OpenFinanceSecurityProperties properties,
            String requiredAudience,
            Set<String> allowedIdentityTypes,
            Set<String> requiredAuthorities,
            Clock clock
    ) {
        this(properties, requiredAudience, allowedIdentityTypes, requiredAuthorities, clock, new DpopProofValidator());
    }

    JwtClaimAuthorizationManager(
            OpenFinanceSecurityProperties properties,
            String requiredAudience,
            Set<String> allowedIdentityTypes,
            Set<String> requiredAuthorities,
            Clock clock,
            DpopProofValidator dpopProofValidator
    ) {
        this.properties = properties;
        this.requiredAudience = requiredAudience;
        this.allowedIdentityTypes = normalizeSet(allowedIdentityTypes);
        this.requiredAuthorities = Set.copyOf(requiredAuthorities);
        this.clock = clock;
        this.dpopProofValidator = dpopProofValidator;
    }

    @Override
    public AuthorizationDecision check(
            Supplier<Authentication> authenticationSupplier,
            RequestAuthorizationContext context
    ) {
        Authentication authentication = authenticationSupplier.get();
        if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication) || !authentication.isAuthenticated()) {
            return new AuthorizationDecision(false);
        }
        Jwt jwt = jwtAuthentication.getToken();
        boolean granted = hasExpectedIssuer(jwt)
                && hasUnexpiredToken(jwt)
                && hasExpectedAudience(jwt)
                && hasRequiredAuthorities(authentication)
                && hasAllowedIdentityType(jwt, authentication)
                && hasClientBinding(jwt)
                && hasValidDpopProofIfRequired(jwt, context);
        return new AuthorizationDecision(granted);
    }

    private boolean hasExpectedIssuer(Jwt jwt) {
        String expectedIssuer = properties.getIssuer();
        if (expectedIssuer == null || expectedIssuer.isBlank()) {
            return true;
        }
        return jwt.getIssuer() != null && expectedIssuer.equals(jwt.getIssuer().toString());
    }

    private boolean hasUnexpiredToken(Jwt jwt) {
        Instant expiresAt = jwt.getExpiresAt();
        return expiresAt != null && expiresAt.isAfter(clock.instant());
    }

    private boolean hasExpectedAudience(Jwt jwt) {
        if (requiredAudience == null || requiredAudience.isBlank()) {
            return true;
        }
        return jwt.getAudience().contains(requiredAudience);
    }

    private boolean hasRequiredAuthorities(Authentication authentication) {
        Set<String> actualAuthorities = new LinkedHashSet<>();
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            actualAuthorities.add(authority.getAuthority());
        }
        return actualAuthorities.containsAll(requiredAuthorities);
    }

    private boolean hasAllowedIdentityType(Jwt jwt, Authentication authentication) {
        if (allowedIdentityTypes.isEmpty()) {
            return true;
        }
        Set<String> actualIdentityTypes = identityTypesFromClaims(jwt);
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            if (authority.getAuthority().startsWith("IDENTITY_")) {
                actualIdentityTypes.add(authority.getAuthority().substring("IDENTITY_".length()));
            }
        }
        actualIdentityTypes.retainAll(allowedIdentityTypes);
        return !actualIdentityTypes.isEmpty();
    }

    private Set<String> identityTypesFromClaims(Jwt jwt) {
        Set<String> identityTypes = new LinkedHashSet<>();
        for (String claimName : properties.getIdentityTypeClaimNames()) {
            Object claim = jwt.getClaim(claimName);
            if (claim instanceof Collection<?> values) {
                values.stream()
                        .map(Object::toString)
                        .map(OpenFinanceJwtAuthenticationConverter::normalize)
                        .filter(value -> !value.isBlank())
                        .forEach(identityTypes::add);
            } else if (claim instanceof String value && !value.isBlank()) {
                identityTypes.add(OpenFinanceJwtAuthenticationConverter.normalize(value));
            }
        }
        return identityTypes;
    }

    private boolean hasClientBinding(Jwt jwt) {
        if (!properties.isRequireClientBinding()) {
            return true;
        }
        return hasClientIdentifier(jwt) && hasConfirmationBinding(jwt);
    }

    private boolean hasClientIdentifier(Jwt jwt) {
        return isPresent(jwt.getClaimAsString("client_id")) || isPresent(jwt.getClaimAsString("azp"));
    }

    private boolean hasConfirmationBinding(Jwt jwt) {
        Object confirmation = jwt.getClaim("cnf");
        if (confirmation instanceof Map<?, ?> confirmationMap) {
            return isPresent(valueAsString(confirmationMap.get("x5t#S256")))
                    || isPresent(valueAsString(confirmationMap.get("jkt")));
        }
        String binding = jwt.getClaimAsString("opf_client_binding");
        return "MTLS".equalsIgnoreCase(binding)
                || "DPOP".equalsIgnoreCase(binding)
                || "PRIVATE_KEY_JWT".equalsIgnoreCase(binding);
    }

    private boolean hasValidDpopProofIfRequired(Jwt jwt, RequestAuthorizationContext context) {
        if (context == null || context.getRequest() == null) {
            return true;
        }
        HttpServletRequest request = context.getRequest();
        String dpopHeader = request.getHeader("DPoP");
        String expectedJkt = extractJktThumbprint(jwt);
        boolean dpopHeaderPresent = isPresent(dpopHeader);
        boolean jktBoundToken = isPresent(expectedJkt);
        if (!dpopHeaderPresent && !jktBoundToken) {
            return true;
        }
        if (!dpopHeaderPresent) {
            return false;
        }
        try {
            dpopProofValidator.validate(
                    dpopHeader,
                    request.getMethod(),
                    request.getRequestURL().toString(),
                    jwt.getTokenValue(),
                    expectedJkt
            );
            return true;
        } catch (DpopProofValidator.DpopValidationException ex) {
            return false;
        }
    }

    private String extractJktThumbprint(Jwt jwt) {
        Object confirmation = jwt.getClaim("cnf");
        if (confirmation instanceof Map<?, ?> confirmationMap) {
            return valueAsString(confirmationMap.get("jkt"));
        }
        return null;
    }

    private String valueAsString(Object value) {
        return value == null ? null : value.toString();
    }

    private boolean isPresent(String value) {
        return value != null && !value.isBlank();
    }

    private static Set<String> normalizeSet(Set<String> values) {
        Set<String> normalized = new LinkedHashSet<>();
        for (String value : values) {
            String normalizedValue = OpenFinanceJwtAuthenticationConverter.normalize(value);
            if (!normalizedValue.isBlank()) {
                normalized.add(normalizedValue);
            }
        }
        return normalized;
    }
}
