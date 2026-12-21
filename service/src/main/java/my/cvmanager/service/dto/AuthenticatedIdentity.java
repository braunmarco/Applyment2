package my.cvmanager.service.dto;

import my.cvmanager.domain.Role;

import java.util.Set;

/**
 * An authenticated user's identity and currently valid roles, without credentials.
 */
public record AuthenticatedIdentity(Long userId, String username, Set<Role> roles) {
    public AuthenticatedIdentity {
        roles = Set.copyOf(roles);
    }
}
