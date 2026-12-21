package my.cvmanager.web;

import my.cvmanager.domain.User;
import my.cvmanager.service.IUserService;
import my.cvmanager.service.exception.AuthenticationException;
import my.cvmanager.service.exception.AuthenticationServiceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserBeanTest {
    private static final String USERNAME = "testUser";
    private static final String PASSWORD = "testPassword";
    private static final String EMAIL = "test@example.com";

    @Mock
    private IUserService userService;

    @Spy
    private PasswordInput passwordInput = new PasswordInput();

    @InjectMocks
    private UserBean userBean;

    @BeforeEach
    void setUp() {
        userBean.setUsername(USERNAME);
        userBean.setEmail(EMAIL);
        userBean.setPassword(PASSWORD);
        userBean.setConfirmPassword(PASSWORD);
    }

    @Test
    void clearsPasswordsAfterSuccessfulLogin() {
        User user = new User();
        when(userService.login(USERNAME, PASSWORD)).thenReturn(user);

        assertEquals("home.xhtml?faces-redirect=true", userBean.login());
        assertSame(user, userBean.getLoggedInUser());
        assertPasswordsCleared();
    }

    @Test
    void clearsPasswordsAfterFailedLogin() {
        when(userService.login(USERNAME, PASSWORD))
                .thenThrow(new AuthenticationException("Invalid credentials"));

        assertEquals("login.xhtml?error=true", userBean.login());
        assertPasswordsCleared();
    }

    @Test
    void clearsPasswordsAfterTechnicalLoginError() {
        when(userService.login(USERNAME, PASSWORD))
                .thenThrow(new AuthenticationServiceException("Service unavailable",
                        new IllegalStateException()));

        assertThrows(AuthenticationServiceException.class, userBean::login);
        assertPasswordsCleared();
    }

    @Test
    void clearsPasswordsAfterSuccessfulRegistration() {
        User user = new User();
        when(userService.register(USERNAME, PASSWORD, EMAIL)).thenReturn(user);

        assertEquals("home.xhtml?faces-redirect=true", userBean.register());
        assertSame(user, userBean.getLoggedInUser());
        assertPasswordsCleared();
    }

    @Test
    void clearsPasswordsAfterRegistrationError() {
        when(userService.register(USERNAME, PASSWORD, EMAIL))
                .thenThrow(new IllegalStateException("Service unavailable"));

        assertThrows(IllegalStateException.class, userBean::register);
        assertPasswordsCleared();
    }

    private void assertPasswordsCleared() {
        assertNull(userBean.getPassword());
        assertNull(userBean.getConfirmPassword());
    }
}
