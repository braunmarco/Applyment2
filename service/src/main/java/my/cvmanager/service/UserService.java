package my.cvmanager.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;
import jakarta.validation.ValidationException;
import my.cvmanager.domain.Role;
import my.cvmanager.domain.User;
import my.cvmanager.domain.UserRole;
import my.cvmanager.repositories.UserDao;
import my.cvmanager.repositories.UserRoleDao;
import my.cvmanager.service.dto.AuthenticatedIdentity;
import my.cvmanager.service.dto.RegisterUserRequest;
import my.cvmanager.service.exception.AuthenticationException;
import my.cvmanager.service.exception.AuthenticationServiceException;
import my.cvmanager.service.exception.UserNotFoundException;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * This class represents a user service that provides user-related operations.
 * It implements the IUserService interface and provides methods for registering, logging in, logging out, and unregistering users.
 *
 * @author [Dein Name]
 * @version 1.0
 */
@ApplicationScoped
public class UserService implements IUserService {

    /**
     * The logger instance for this class.
     */
    private final Logger logger = Logger.getLogger(UserService.class.getName());

    /**
     * The constant for the admin username.
     */
    private static final String ADMIN = "admin";

    /**
     * The entity manager instance for this class.
     */
    @PersistenceContext(unitName = "cvmanagerPU")
    private EntityManager em;

    /**
     * The user data provider instance for this class.
     */
    private final UserDao userDao;

    /**
     * the userRole data provider instance for this class
     */
    private final UserRoleDao userRoleDao;

    /**
     * The userService instance for this class
     */
    private final AuthorizationService authorizationService;

    /**
     * Sets the entity manager instance for this class.
     * This method is used for testing purposes to inject a mock entity manager.
     *
     * @param em the entity manager instance to set
     */
    void setEntityManager(EntityManager em) {
        this.em = em;
    }

    // Required for CDI client proxy creation.
    /*protected UserService() {
        this.userDao = null;
        this.userRoleDao = null;
        this.authorizationService = null;
    }*/

    @Inject
    public UserService(UserDao userDao, UserRoleDao userRoleDao, AuthorizationService authorizationService) {
        this.userDao = userDao;
        this.userRoleDao = userRoleDao;
        this.authorizationService = authorizationService;
    }

    /**
     * Registers a new user with the given username, password, and email.
     *
     * @param username the username of the user
     * @param password the password of the user
     * @param email    the email address of the user
     * @return the registered user
     */
    @Transactional
    @Override
    public User register(String username, String password, String email) {
        RegisterUserRequest registerUserRequest = new RegisterUserRequest(username, password, email);

        return register(registerUserRequest);
    }

    @Transactional
    public User register(RegisterUserRequest request) {
        // create user
        User user = new User();
        user.setUsername(request.username());
        user.setPassword(PasswordHasher.hash(request.password()));
        user.setEmail(request.email());

        if (userNameExists(request.username())) {
            throw new ValidationException(
                    "Der Benutzername '" + request.username() + "' ist bereits vergeben."
            );
        }

        if (userEmailExists(request.email())) {
            throw new ValidationException(
                    "Die E-Mail-Adresse '" + request.email() + "' ist bereits registriert."
            );
        }

        userDao.persist(user, em);
        logger.info("User has been registered successfully");

        // set role "USER" to created user
        UserRole userRole = new UserRole();
        userRole.setRole(Role.USER);
        userRole.setUser(user);

        userRoleDao.persist(userRole, em);
        logger.info("Role 'USER' has been assigned to the user");

        return user;
    }

    /**
     * Unregisters the user with the given user ID.
     *
     * @param userId the ID of the user to unregister
     */
    @Transactional
    private void unregister(Long userId) {
    }

    /**
     * Logs in a user with the given username and password.
     *
     * @param username the username of the user
     * @param password the password of the user
     * @return the logged-in user
     */
    @Transactional
    @Override
    public User login(String username, String password) {
        try {
            User user = verifyPassword(username, password);
            requireValidUserRole(user, LocalDateTime.now());

            user.setLoggedIn(true); // mark user as logged-in.

            return userDao.update(user, em); // update user
        } catch (AuthenticationException authEx) {
            logger.warning("Authentifizierung fehlgeschlagen");
            throw authEx;
        } catch (Exception ex) {
            logger.log(
                    Level.SEVERE,
                    "Technischer Fehler während der Authentifizierung",
                    ex
            );

            throw new AuthenticationServiceException(
                    "Anmeldung aufgrund eines technischen Fehlers nicht möglich",
                    ex
            );
        }
    }

    /**
     * Validates credentials and returns the currently active roles without
     * changing the user's loggedIn state.
     */
    @Transactional
    @Override
    public AuthenticatedIdentity authenticate(String username, String password) {
        try {
            User user = verifyPassword(username, password);
            LocalDateTime now = LocalDateTime.now();
            requireValidUserRole(user, now);

            EnumSet<Role> roles = EnumSet.of(Role.USER);
            if (userRoleDao.hasRole(user.getId(), Role.ADMIN, now, em)) {
                roles.add(Role.ADMIN);
            }
            return new AuthenticatedIdentity(user.getId(), user.getUsername(), roles);
        } catch (AuthenticationException ex) {
            logger.warning("Authentifizierung fehlgeschlagen");
            throw ex;
        } catch (Exception ex) {
            logger.log(Level.SEVERE, "Technischer Fehler während der Authentifizierung", ex);
            throw new AuthenticationServiceException(
                    "Anmeldung aufgrund eines technischen Fehlers nicht möglich", ex);
        }
    }

    private User verifyPassword(String username, String password) {
        User user = userDao.findOne("username", username, em);
        if (user == null || !PasswordHasher.verify(password, user.getPassword())) {
            throw new AuthenticationException("Ungültige Anmeldedaten");
        }
        return user;
    }

    private void requireValidUserRole(User user, LocalDateTime now) {
        if (!userRoleDao.hasRole(user.getId(), Role.USER, now, em)) {
            logger.warning("Login verweigert: Keine gültige USER-Rolle für Benutzer-ID "
                    + user.getId());
            throw new AuthenticationException("Keine gültige USER-Rolle vorhanden");
        }
    }

    /**
     * Logs out the user with the given user ID.
     *
     * @param userId the ID of the user to log out
     */
    @Transactional
    @Override
    public void logout(Long userId) {
        User user = userDao.find(userId, em);
        if (user != null) {
            user.setLoggedIn(false);
            userDao.update(user, em);
        }
    }

    /**
     * Updates the password of the user identified by the given ID.
     * <p>
     * Internally delegates to {@link #updatePasswordInternal(User, String)}
     * to locate the user and update the password after hashing.
     * </p>
     *
     * @param id             the ID of the user whose password should be updated
     * @param newRawPassword the new raw password (will be hashed internally)
     */
    @Transactional
    public void updatePassword(Long id, String newRawPassword) {
        User user = userDao.find(id, em);
        updatePasswordInternal(user, newRawPassword);
    }

    /**
     * Resets the password for the user identified by the given email address.
     * <p>
     * This method looks up the user by email, hashes the provided raw password,
     * and updates the persisted user record. If the user cannot be found,
     * it should either log a warning or throw a custom exception depending
     * on the service implementation.
     * </p>
     *
     * @param email          the email of the user whose password should be reset
     * @param newRawPassword the new raw password (will be hashed internally)
     * @throws IllegalArgumentException if the email is {@code null} or empty
     * @throws UserNotFoundException    if no user exists with the given email
     */
    @Transactional
    public void resetPassword(String email, String newRawPassword) {
        throw new UnsupportedOperationException("Password reset requires verified authorization");
    }

    /**
     * Internal helper method to update a user's password.
     * <p>
     * This method takes a {@link Supplier} that resolves a user lookup
     * (by ID or email), and if found, updates the password with a hashed value.
     * If no user is found, a warning is logged.
     * </p>
     *
     * @param rawPassword the new raw password to set (will be hashed)
     */
    private void updatePasswordInternal(User user, String rawPassword) {
        if (user != null) {
            // immer hashen – niemals ein Raw-Passwort speichern
            user.setPassword(PasswordHasher.hash(rawPassword));
            userDao.update(user, em);
        }
    }

    /**
     * Generates a new password string.
     * <p>
     * Currently returns a placeholder hashed password.
     * A proper password generator should be implemented in the future.
     * </p>
     *
     * @return a newly generated (placeholder) password string
     */
    public String findNewPassword() {
        //TODO: create password generator
        throw new UnsupportedOperationException("Password generation is not implemented");
    }

    /**
     * Hashes the provided raw password string.
     * <p>
     * This is a placeholder implementation and should be replaced with
     * a secure hashing algorithm (e.g., BCrypt, Argon2).
     * </p>
     *
     * @param raw the raw password string
     * @return the hashed password (currently just returns the raw value)
     */
    private String hash(String raw) {
        return PasswordHasher.hash(raw);
    }

    /**
     * Validates the credentials of a user.
     *
     * @param username the username of the user
     * @param password the password of the user
     * @return true if the credentials are valid, false otherwise
     */
    @Transactional
    @Override
    public boolean validateCredentials(String username, String password) {
        User user = userDao.findOne("username", username, em);
        return user != null && PasswordHasher.verify(password, user.getPassword());
    }

    /**
     * Sends the credentials of a user to the user.
     *
     * @param email the email address of the user
     */
    @Transactional
    @Override
    public void sendCredentials(String email) {
        throw new UnsupportedOperationException("Sending passwords is not supported");
    }

    /**
     * Checks if a user is registered with the given username and email.
     *
     * @param username the username of the user
     * @param email    the email address of the user
     * @return the registered user, or null if not found
     */
    @Transactional
    @Override
    public User isUserRegistered(String username, String email) {
        Map<String, Object> params = new HashMap<>();
        params.put("username", username);
        params.put("email", email);

        try {
            return userDao.findOne(params, em);
        } catch (Exception ex) {
            logger.severe("Error checking if user is registered: " + ex.getMessage());
        }

        return null;
    }

    /**
     * check userName exist.
     *
     * @param username
     * @return
     */
    public boolean userNameExists(String username) {
        Map<String, Object> params = new HashMap<>();
        params.put("username", username);
        try {
            return userDao.findOne(params, em) != null;
        } catch (Exception ex) {
            logger.severe("Error checking if user name exists: " + ex.getMessage());
        }

        return false;
    }

    /**
     * check email exist.
     *
     * @param email
     * @return
     */
    public boolean userEmailExists(String email) {
        Map<String, Object> params = new HashMap<>();
        params.put("email", email);

        try {
            return userDao.findOne(params, em) != null;
        } catch (Exception ex) {
            logger.severe("Error checking if user email exists: " + ex.getMessage());
        }

        return false;
    }

    /**
     * remove user
     *
     * @param actingUserId user
     * @param targetUserId
     */
    @Transactional
    public void deleteUser(Long actingUserId, Long targetUserId) {

        authorizationService.requireRole(
                actingUserId, Role.ADMIN
        );

        // remove user
        deleteUserInternal(targetUserId);
    }

    /**
     * Unregisters the user with the given user ID.
     *
     * @param targetUserId the ID of the user to unregister
     */
    private void deleteUserInternal(Long targetUserId) {
        User user = userDao.find(targetUserId, em);

        if (user == null) {
            logger.warning("User not found");
            throw new UserNotFoundException(
                    "Benutzer nicht gefunden"
            );
        }

        if (authorizationService.isAdmin(user.getId())) {
            throw new IllegalStateException("Administrator account cannot be deleted");
        }

        // Remove dependent role assignments before deleting the user.
        userRoleDao.deleteByUserId(targetUserId, em);
        userDao.delete(user, em);
        logger.info("User has been unregistered successfully");
    }

    /**
     * assign role to user required admin role.
     *
     * @param userId       which user try to execute the action
     * @param targetUserId user to assign the role  to
     * @param role         assigned role to target user
     */
    @Transactional
    public void assignRole(Long userId, Long targetUserId, Role role) {
        authorizationService.requireRole(userId, Role.ADMIN);
        User targetUser = userDao.find(targetUserId, em);

        if (targetUser == null) {
            throw new UserNotFoundException(
                    "Benutzer nicht gefunden"
            );
        }

        if (userRoleDao.hasRole(
                targetUserId,
                role,
                LocalDateTime.now(),
                em)) {

            logger.warning("User already has active role: " + role);
            return;
        }

        UserRole userRole = new UserRole();
        userRole.setUser(targetUser);
        userRole.setRole(role);

        userRoleDao.persist(userRole, em);
    }
}
