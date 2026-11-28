package com.civicvote.auth.integration;

import com.civicvote.auth.entity.Role;
import com.civicvote.auth.entity.User;
import com.civicvote.auth.repository.UserRepository;
import io.zonky.test.db.AutoConfigureEmbeddedDatabase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDateTime;

import static io.zonky.test.db.AutoConfigureEmbeddedDatabase.DatabaseProvider.ZONKY;
import static io.zonky.test.db.AutoConfigureEmbeddedDatabase.DatabaseType.POSTGRES;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Repository slice test: query methods and constraints executed as real SQL on PostgreSQL. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@AutoConfigureEmbeddedDatabase(type = POSTGRES, provider = ZONKY)
@DisplayName("UserRepository — query methods on PostgreSQL")
class UserRepositoryIT {

    @Autowired private UserRepository users;

    private User save(String name, Role role, boolean enabled) {
        User u = new User(name, name + "@x.edu", "$2a$12$hash", role);
        u.setEnabled(enabled);
        return users.saveAndFlush(u);
    }

    @Test
    @DisplayName("Derived queries: case-insensitive lookups and role counts")
    void derivedQueries() {
        save("Alice", Role.VOTER, true);
        save("root1", Role.ADMIN, true);
        save("root2", Role.ADMIN, false);

        assertThat(users.findByEmailIgnoreCase("ALICE@X.EDU")).isPresent();
        assertThat(users.existsByUsernameIgnoreCase("alice")).isTrue();
        assertThat(users.countByRole(Role.ADMIN)).isEqualTo(2);
        assertThat(users.countByRoleAndEnabledTrue(Role.ADMIN)).isEqualTo(1);
        assertThat(users.findByRole(Role.VOTER, PageRequest.of(0, 10)).getContent())
                .extracting(User::getUsername).containsExactly("Alice");
    }

    @Test
    @DisplayName("JPQL search matches username or e-mail, case-insensitively, with paging")
    void jpqlSearch() {
        save("bob_smith", Role.VOTER, true);
        save("carol", Role.VOTER, true);
        assertThat(users.search("SMITH", PageRequest.of(0, 10)).getContent()).extracting(User::getUsername).containsExactly("bob_smith");
        assertThat(users.search("x.edu", PageRequest.of(0, 1)).getTotalElements()).isEqualTo(2);
    }

    @Test
    @DisplayName("@Modifying bulk update sets lastLoginAt without loading the entity")
    void bulkUpdate() {
        User u = save("dave", Role.VOTER, true);
        LocalDateTime t = LocalDateTime.of(2026, 1, 1, 10, 0);
        assertThat(users.updateLastLogin(u.getId(), t)).isEqualTo(1);
        assertThat(users.findById(u.getId())).get().extracting(User::getLastLoginAt).isEqualTo(t);
    }

    @Test
    @DisplayName("Unique constraint on e-mail is enforced by the database")
    void uniqueEmail() {
        save("erin", Role.VOTER, true);
        User clash = new User("erin2", "erin@x.edu", "$2a$12$hash", Role.VOTER);
        assertThatThrownBy(() -> users.saveAndFlush(clash)).isInstanceOf(DataIntegrityViolationException.class);
    }
}
