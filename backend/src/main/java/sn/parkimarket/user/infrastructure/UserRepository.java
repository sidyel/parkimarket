package sn.parkimarket.user.infrastructure;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.parkimarket.user.domain.User;

public interface UserRepository extends JpaRepository<User, UUID> {

    /** @param email en minuscules, ou {@code null} */
    @Query("select u from User u where u.phone = :phone or (:email is not null and lower(u.email) = :email)")
    List<User> findByPhoneOrEmail(@Param("phone") String phone, @Param("email") String email);
}
