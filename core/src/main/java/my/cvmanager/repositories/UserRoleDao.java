package my.cvmanager.repositories;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import my.cvmanager.domain.Role;
import my.cvmanager.domain.UserRole;

import java.time.LocalDateTime;

@ApplicationScoped
public class UserRoleDao extends BaseDao<UserRole> {
    public UserRoleDao() {
        super(UserRole.class);
    }

    public boolean hasRole(Long userId, Role role, LocalDateTime now, EntityManager entityManager) {
        TypedQuery<Long> query = entityManager.createQuery(
                "SELECT COUNT(ur)\n" +
                        "FROM UserRole ur\n" +
                        "WHERE ur.user.id = :userId\n" +
                        "AND ur.role = :role\n" +
                        "AND (ur.validFrom IS NULL OR ur.validFrom <= :now)\n" +
                        "AND (ur.validTo IS NULL OR ur.validTo > :now)", Long.class
        );

        query.setParameter("userId", userId);
        query.setParameter("role", role);
        query.setParameter("now", now);

        Long cnt = query.getSingleResult();

        return cnt > 0;
    }

    /**
     * Deletes all role assignments of the specified user, regardless of validity.
     * Must be called within the transaction that deletes the user. As a bulk
     * operation, this does not synchronize already managed UserRole instances.
     *
     * @param userId the user whose assignments should be deleted
     * @param entityManager the entity manager of the current transaction
     * @return the number of deleted role assignments
     */
    public int deleteByUserId(Long userId, EntityManager entityManager) {
        return entityManager.createQuery(
                        "DELETE FROM UserRole ur WHERE ur.user.id = :userId")
                .setParameter("userId", userId)
                .executeUpdate();
    }

    public UserRole findByUserIdAndRole(Long userId, Role role, EntityManager entityManager) {
        TypedQuery<UserRole> query = entityManager.createQuery(
                "SELECT ur from UserRole ur\n" +
                        "WHERE ur.user.id = :userId\n" +
                        "AND ur.role = :role", UserRole.class
        );

        query.setParameter("userId", userId);
        query.setParameter("role", role);

        return query.getSingleResult();
    }
}
