package my.cvmanager.web.security;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.security.enterprise.credential.Credential;
import jakarta.security.enterprise.credential.UsernamePasswordCredential;
import jakarta.security.enterprise.identitystore.CredentialValidationResult;
import jakarta.security.enterprise.identitystore.IdentityStore;
import my.cvmanager.service.IUserService;
import my.cvmanager.service.dto.AuthenticatedIdentity;
import my.cvmanager.service.exception.AuthenticationException;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * Adapts the application authentication service to Jakarta Security.
 */
@ApplicationScoped
public class DatabaseIdentityStore implements IdentityStore {
    @Inject
    private IUserService userService;

    @Override
    public CredentialValidationResult validate(Credential credential) {
        if (!(credential instanceof UsernamePasswordCredential login)) {
            return CredentialValidationResult.NOT_VALIDATED_RESULT;
        }

        try {
            AuthenticatedIdentity identity = userService.authenticate(
                    login.getCaller(), login.getPasswordAsString());

            Set<String> groups = identity.roles().stream()
                    .map(Enum::name)
                    .collect(Collectors.toUnmodifiableSet());

            return new CredentialValidationResult(identity.username(), groups);
        } catch (AuthenticationException ex) {
            return CredentialValidationResult.INVALID_RESULT;
        }
    }
}
