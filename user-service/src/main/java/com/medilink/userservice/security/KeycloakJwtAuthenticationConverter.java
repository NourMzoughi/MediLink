package com.medilink.userservice.security;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;

import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Extrait les rôles Keycloak (realm_access.roles et resource_access.*.roles)
 * et les convertit en GrantedAuthority Spring Security préfixés par "ROLE_".
 */
public class KeycloakJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final JwtGrantedAuthoritiesConverter scopeConverter = new JwtGrantedAuthoritiesConverter();

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        Set<GrantedAuthority> authorities = new HashSet<>(scopeConverter.convert(jwt));
        extractRealmRoles(jwt, authorities);
        extractResourceRoles(jwt, authorities);

        String principal = jwt.getClaimAsString("preferred_username");
        if (principal == null || principal.isBlank()) {
            principal = jwt.getSubject();
        }
        return new JwtAuthenticationToken(jwt, authorities, principal);
    }

    private static void extractRealmRoles(Jwt jwt, Set<GrantedAuthority> authorities) {
        Object realmAccessObj = jwt.getClaim("realm_access");
        if (realmAccessObj instanceof Map<?, ?> realmAccess) {
            addRoles(realmAccess.get("roles"), authorities);
        }
    }

    private static void extractResourceRoles(Jwt jwt, Set<GrantedAuthority> authorities) {
        Object resourceAccessObj = jwt.getClaim("resource_access");
        if (resourceAccessObj instanceof Map<?, ?> resourceAccess) {
            for (Object clientObj : resourceAccess.values()) {
                if (clientObj instanceof Map<?, ?> clientMap) {
                    addRoles(clientMap.get("roles"), authorities);
                }
            }
        }
    }

    private static void addRoles(Object rolesObj, Set<GrantedAuthority> authorities) {
        if (rolesObj instanceof Collection<?> roles) {
            for (Object roleObj : roles) {
                if (roleObj != null) {
                    String role = roleObj.toString().trim().toUpperCase();
                    if (!role.isEmpty()) {
                        String authority = role.startsWith("ROLE_") ? role : "ROLE_" + role;
                        authorities.add(new SimpleGrantedAuthority(authority));
                    }
                }
            }
        }
    }
}
