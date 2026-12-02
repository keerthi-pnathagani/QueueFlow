package com.queueflow.repository;

import com.queueflow.domain.Role;
import com.queueflow.domain.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    @EntityGraph(attributePaths = "department")
    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    @EntityGraph(attributePaths = "department")
    @Query("select u from User u where u.id = :id")
    Optional<User> findWithDepartmentById(Long id);

    @EntityGraph(attributePaths = "department")
    @Query("""
            select u from User u
            where (:role is null or u.role = :role)
              and (:active is null or u.active = :active)
              and (:q is null or lower(u.fullName) like lower(concat('%', :q, '%'))
                   or lower(u.email) like lower(concat('%', :q, '%'))
                   or u.phone like concat('%', :q, '%'))
            """)
    Page<User> search(Role role, Boolean active, String q, Pageable pageable);

    @Query("""
            select u from User u
            where u.role = com.queueflow.domain.Role.CUSTOMER and u.active = true
              and (lower(u.fullName) like lower(concat('%', :q, '%'))
                   or lower(u.email) like lower(concat('%', :q, '%'))
                   or u.phone like concat('%', :q, '%'))
            order by u.fullName
            """)
    List<User> searchCustomers(String q, Pageable pageable);

    long countByRole(Role role);
}
