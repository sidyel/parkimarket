package sn.parkimarket.user.infrastructure;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.parkimarket.user.domain.Role;
import sn.parkimarket.user.domain.User;

public interface UserRepository extends JpaRepository<User, UUID> {

    boolean existsByPhone(String phone);

    @Query("select count(u) from User u where :role member of u.roles")
    long countByRole(@Param("role") Role role);

    Optional<User> findByPhone(String phone);

    /** @param email en minuscules */
    @Query("select u from User u where u.emailVerified = true and lower(u.email) = :email")
    Optional<User> findByVerifiedEmail(@Param("email") String email);
}
