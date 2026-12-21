package my.cvmanager.service;

import my.cvmanager.domain.User;
import my.cvmanager.service.dto.AuthenticatedIdentity;

public interface IUserService {
    User register(String username, String password, String email);

    User login(String username, String password);

    AuthenticatedIdentity authenticate(String username, String password);

    void logout(Long userId);

    boolean validateCredentials(String username, String password);

    void sendCredentials(String email);

    User isUserRegistered(String username, String email);

    void deleteUser(Long actingUserId, Long targetUserId);

    void resetPassword(String email, String newRawPassword);
}
