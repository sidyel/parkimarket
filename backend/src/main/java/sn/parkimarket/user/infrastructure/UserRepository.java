package sn.parkimarket.user.infrastructure;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.parkimarket.user.domain.Role;
import sn.parkimarket.user.domain.User;
import sn.parkimarket.user.domain.UserStatus;

public interface UserRepository extends JpaRepository<User, UUID> {

    boolean existsByPhone(String phone);

    @Query("select count(u) from User u where :role member of u.roles")
    long countByRole(@Param("role") Role role);

    Optional<User> findByPhone(String phone);

    /**
     * @param name motif en minuscules sur le nom ou l'e-mail
     * @param phone motif sur le numéro
     * @param status {@code null} pour tous les statuts
     */
    @Query(value = """
            select u from User u
            where (:status is null or u.status = :status)
              and (lower(concat(u.firstName, ' ', u.lastName)) like :name escape '!'
                   or lower(coalesce(u.email, '')) like :name escape '!'
                   or u.phone like :phone escape '!')
            """, countQuery = """
            select count(u) from User u
            where (:status is null or u.status = :status)
              and (lower(concat(u.firstName, ' ', u.lastName)) like :name escape '!'
                   or lower(coalesce(u.email, '')) like :name escape '!'
                   or u.phone like :phone escape '!')
            """)
    Page<User> search(
            @Param("name") String name,
            @Param("phone") String phone,
            @Param("status") UserStatus status,
            Pageable pageable);

    /** @param email en minuscules */
    @Query("select u from User u where u.emailVerified = true and lower(u.email) = :email")
    Optional<User> findByVerifiedEmail(@Param("email") String email);
}
