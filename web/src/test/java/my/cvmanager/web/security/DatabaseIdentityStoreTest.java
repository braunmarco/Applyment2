package my.cvmanager.web.security;

import jakarta.security.enterprise.credential.Credential;
import jakarta.security.enterprise.credential.UsernamePasswordCredential;
import jakarta.security.enterprise.identitystore.CredentialValidationResult;
import my.cvmanager.domain.Role;
import my.cvmanager.service.IUserService;
import my.cvmanager.service.dto.AuthenticatedIdentity;
import my.cvmanager.service.exception.AuthenticationException;
import my.cvmanager.service.exception.AuthenticationServiceException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DatabaseIdentityStoreTest {
    @Mock
    private IUserService userService;

    @InjectMocks
    private DatabaseIdentityStore identityStore;

    @Test
    void returnsPrincipalAndGroupsForValidCredentials() {
        when(userService.authenticate("admin", "testPassword"))
                .thenReturn(new AuthenticatedIdentity(1L, "admin", Set.of(Role.USER, Role.ADMIN)));

        CredentialValidationResult result = identityStore.validate(
                new UsernamePasswordCredential("admin", "testPassword"));

        assertEquals(CredentialValidationResult.Status.VALID, result.getStatus());
        assertEquals("admin", result.getCallerPrincipal().getName());
        assertEquals(Set.of("USER", "ADMIN"), result.getCallerGroups());
    }

    @Test
    void rejectsInvalidCredentials() {
        when(userService.authenticate("user", "wrongPassword"))
                .thenThrow(new AuthenticationException("Invalid credentials"));

        CredentialValidationResult result = identityStore.validate(
                new UsernamePasswordCredential("user", "wrongPassword"));

        assertEquals(CredentialValidationResult.Status.INVALID, result.getStatus());
    }

    @Test
    void doesNotValidateUnsupportedCredentialTypes() {
        CredentialValidationResult result = identityStore.validate(mock(Credential.class));

        assertEquals(CredentialValidationResult.Status.NOT_VALIDATED, result.getStatus());
        verifyNoInteractions(userService);
    }

    @Test
    void propagatesTechnicalAuthenticationErrors() {
        when(userService.authenticate("user", "testPassword"))
                .thenThrow(new AuthenticationServiceException("Service unavailable",
                        new IllegalStateException()));

        assertThrows(AuthenticationServiceException.class, () -> identityStore.validate(
                new UsernamePasswordCredential("user", "testPassword")));
    }
}
