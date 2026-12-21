package my.cvmanager.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.EntityTransaction;
import jakarta.persistence.Persistence;
import my.cvmanager.domain.Role;
import my.cvmanager.domain.User;
import my.cvmanager.domain.UserRole;
import my.cvmanager.repositories.UserDao;
import my.cvmanager.repositories.UserRoleDao;
import my.cvmanager.service.dto.AuthenticatedIdentity;
import my.cvmanager.service.dto.RegisterUserRequest;
import my.cvmanager.service.exception.AuthenticationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Set;
import java.util.function.Supplier;

public class UserServiceIntegrationTest {
    private static final String TEST_USERNAME = "testUser";
    private static final String TEST_PWD_1234 = "testPwd1234!";
    private static final String TEST_USER_MAIL = "testUser@example.com";
    private static final LocalDateTime TEST_NOW = LocalDateTime.now();//LocalDateTime.of(2026, 10, 14, 12, 0);
    private EntityManagerFactory emf;
    private EntityManager em;
    private UserService userService;
    private AuthorizationService authorizationService;

    @BeforeEach
    public void setUp() {
        emf = Persistence.createEntityManagerFactory("cvmanagerTestPU");
        em = emf.createEntityManager();

        UserDao userDao = new UserDao();
        UserRoleDao userRoleDao = new UserRoleDao();

        authorizationService = new AuthorizationService(userRoleDao);
        authorizationService.setEntityManager(em);
        userService = new UserService(userDao, userRoleDao, authorizationService);
        userService.setEntityManager(em);
    }

    @AfterEach
    public void tearDown() {
        if (em != null) em.close();
        if (emf != null) emf.close();
    }

    @Test
    public void testRegisterAssignUserRole() {
        RegisterUserRequest registerUserRequest = new RegisterUserRequest("testUser", TEST_PWD_1234, TEST_USER_MAIL);
        User user = inTransaction(() -> userService.register(registerUserRequest));
        Assertions.assertNotNull(user.getId());

        em.clear();

        UserRoleDao userRoleDao = new UserRoleDao();
        boolean hasUserRole = userRoleDao.hasRole(user.getId(), Role.USER, TEST_NOW, em);
        Assertions.assertTrue(hasUserRole);
    }

    @Test
    public void testLoginWithExpiredUserRole() {
        registerTestUserWithRoleExpiry(TEST_NOW, TEST_NOW.minusDays(1));
        Assertions.assertThrows(
                AuthenticationException.class,
                () -> inTransaction(
                        () -> userService.login(
                                TEST_USERNAME,
                                TEST_PWD_1234
                        )
                )
        );
    }

    @Test
    public void testLoginWithInvalidPassword() {
        registerTestUserWithRoleExpiry(TEST_NOW, TEST_NOW.plusDays(10));
        Assertions.assertThrows(
                AuthenticationException.class,
                () -> inTransaction(
                        () -> userService.login(
                                TEST_USERNAME,
                                "wrongPwd"
                        )
                )
        );
    }

    @Test
    public void testLoginWithUnknownUser() {
        registerTestUserWithRoleExpiry(TEST_NOW, TEST_NOW.plusDays(10));
        Assertions.assertThrows(
                AuthenticationException.class,
                () -> inTransaction(
                        () -> userService.login(
                                "unknownUser",
                                TEST_PWD_1234
                        )
                )
        );
    }

    @Test
    public void testLoginWithUserRoleValidInFuture() {
        registerTestUserWithRoleExpiry(TEST_NOW.plusDays(10), TEST_NOW.plusDays(12));
        Assertions.assertThrows(
                AuthenticationException.class,
                () -> inTransaction(
                        () -> userService.login(
                                TEST_USERNAME,
                                TEST_PWD_1234
                        )
                )
        );
    }

    @Test
    public void testLoginWithValidUserRole() {
        User user = registerTestUserWithRoleExpiry(TEST_NOW, TEST_NOW.plusDays(12));

        User login = inTransaction(
                () -> userService.login(
                        TEST_USERNAME,
                        TEST_PWD_1234
                )
        );

        Assertions.assertNotNull(login);

        em.clear();

        User storedUser = em.find(User.class, user.getId());
        Assertions.assertTrue(storedUser.isLoggedIn());
    }

    /**
     * verify loggedIn is still false after rollback
     */
    @Test
    void testRollbackRestoresLoggedInState() {
        // register user and commit
        User user = registerTestUserWithRoleExpiry(TEST_NOW, TEST_NOW.plusDays(1));
        // start new transaction
        EntityTransaction tx = em.getTransaction();
        tx.begin();
        User managedUser = em.find(User.class, user.getId());
        // loggedIn auf true
        managedUser.setLoggedIn(Boolean.TRUE);
        em.flush();
        // transaction rollback
        tx.rollback();
        // clear context and reload user
        em.clear();
        User storedUser = em.find(User.class, user.getId());
        // verify user attribute loggedIn
        Assertions.assertFalse(storedUser.isLoggedIn());
    }

    @Test
    void testDeleteUserRemovesAllRoleAssignments() {
        User admin = inTransaction(() -> userService.register(
                new RegisterUserRequest("adminUser", TEST_PWD_1234, "adminUser@example.com")));
        User target = inTransaction(() -> userService.register(
                new RegisterUserRequest(TEST_USERNAME, TEST_PWD_1234, TEST_USER_MAIL)));

        inTransaction(() -> {
            UserRole adminRole = new UserRole();
            adminRole.setUser(em.find(User.class, admin.getId()));
            adminRole.setRole(Role.ADMIN);
            em.persist(adminRole);

            // An expired role must also be removed, not only active USER roles.
            UserRole expiredRole = new UserRole();
            expiredRole.setUser(em.find(User.class, target.getId()));
            expiredRole.setRole(Role.ADMIN);
            expiredRole.setValidTo(TEST_NOW.minusDays(1));
            em.persist(expiredRole);
            return null;
        });

        em.clear();
        Assertions.assertEquals(2L, countRoleAssignments(target.getId()));
        Assertions.assertEquals(2L, countRoleAssignments(admin.getId()));

        inTransaction(() -> {
            userService.deleteUser(admin.getId(), target.getId());
            return null;
        });

        em.clear();
        Assertions.assertNull(em.find(User.class, target.getId()));
        Assertions.assertEquals(0L, countRoleAssignments(target.getId()));
        Assertions.assertNotNull(em.find(User.class, admin.getId()));
        Assertions.assertEquals(2L, countRoleAssignments(admin.getId()));
    }

    @Test
    void testAuthenticateWithActiveAdminRole() {
        User user = registerTestUserWithRoleExpiry(TEST_NOW, TEST_NOW.plusDays(10));
        addAdminRole(user.getId(), null);

        AuthenticatedIdentity identity = inTransaction(
                () -> userService.authenticate(TEST_USERNAME, TEST_PWD_1234));

        Assertions.assertEquals(user.getId(), identity.userId());
        Assertions.assertEquals(TEST_USERNAME, identity.username());
        Assertions.assertEquals(Set.of(Role.USER, Role.ADMIN), identity.roles());
        em.clear();
        Assertions.assertFalse(em.find(User.class, user.getId()).isLoggedIn());
    }

    @Test
    void testAuthenticateWithExpiredAdminRole() {
        User user = registerTestUserWithRoleExpiry(TEST_NOW, TEST_NOW.plusDays(10));
        addAdminRole(user.getId(), TEST_NOW.minusDays(1));

        AuthenticatedIdentity identity = inTransaction(
                () -> userService.authenticate(TEST_USERNAME, TEST_PWD_1234));

        Assertions.assertEquals(Set.of(Role.USER), identity.roles());
    }

    @Test
    void testAuthenticateRejectsExpiredUserRoleEvenWithAdminRole() {
        User user = registerTestUserWithRoleExpiry(TEST_NOW.minusDays(10), TEST_NOW.minusDays(1));
        addAdminRole(user.getId(), null);

        Assertions.assertThrows(AuthenticationException.class,
                () -> inTransaction(() -> userService.authenticate(TEST_USERNAME, TEST_PWD_1234)));
    }

    private void addAdminRole(Long userId, LocalDateTime validTo) {
        inTransaction(() -> {
            UserRole role = new UserRole();
            role.setUser(em.find(User.class, userId));
            role.setRole(Role.ADMIN);
            role.setValidTo(validTo);
            em.persist(role);
            return null;
        });
    }

    private long countRoleAssignments(Long userId) {
        return em.createQuery(
                        "SELECT COUNT(ur) FROM UserRole ur WHERE ur.user.id = :userId", Long.class)
                .setParameter("userId", userId)
                .getSingleResult();
    }

    private User registerTestUserWithRoleExpiry(LocalDateTime from, LocalDateTime to) {
        RegisterUserRequest request = new RegisterUserRequest(
                TEST_USERNAME,
                TEST_PWD_1234,
                TEST_USER_MAIL
        );

        User user = inTransaction(
                () -> userService.register(request)
        );

        inTransaction(() -> {
            UserRoleDao userRoleDao = new UserRoleDao();

            UserRole userRole = userRoleDao.findByUserIdAndRole(
                    user.getId(),
                    Role.USER,
                    em
            );

            userRole.setValidFrom(from);
            userRole.setValidTo(to);

            return userRole;
        });

        return user;
    }

    private <T> T inTransaction(Supplier<T> action) {
        EntityTransaction tx = em.getTransaction();
        tx.begin();
        try {
            T result = action.get();
            tx.commit();
            return result;
        } catch (RuntimeException | Error e) {
            if (tx.isActive()) {
                tx.rollback();
            }
            throw e;
        }
    }
}
