package com.it_goes.api.jpa.repo;

import com.it_goes.api.service.ProfileService;
import com.it_goes.api.util.enums.Social;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
@Import(ProfileService.class)
class AboutPeopleTests {
    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgis/postgis:16-3.4");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository users;
    @Autowired ProfileService service;

    private void user(long id, String name, boolean showOnAbout, Integer aboutOrder) {
        jdbc.update("INSERT INTO it_goes_user (id,email,first_name,hashed_password_string,last_name,username,show_on_about,about_order) "
                + "VALUES (?,?,?,'hash','Skier',?,?,?)", id, name + "@example.com", name, name.toLowerCase(), showOnAbout, aboutOrder);
    }

    private void link(long userId, int platform, String handle) {
        jdbc.update("INSERT INTO social_link (platform_enum,it_goes_user_id,url,handle) VALUES (?,?,?,?)",
                platform, userId, "https://www.instagram.com/" + handle, handle);
    }

    @Test
    void onlyFlaggedUsersAppearInAboutOrderWithUnsetOrderLast() {
        user(1, "Unordered", true, null);
        user(2, "Second", true, 2);
        user(3, "Hidden", false, 1);
        user(4, "First", true, 1);
        link(4, 0, "first.ig");
        link(4, 1, "first.tt");
        link(3, 0, "hidden.ig");

        final List<ProfileService.Person> people = service.listPeople();

        assertThat(people).extracting(ProfileService.Person::name).containsExactly("First", "Second", "Unordered");
        assertThat(people.getFirst().links()).extracting(ProfileService.Link::handle).containsExactly("first.ig", "first.tt");
        assertThat(people.get(1).links()).isEmpty();
    }

    @Test
    void theDatabaseAllowsOneLinkPerPlatformPerUser() {
        user(1, "Alice", true, 1);
        user(2, "Bob", true, 2);
        link(1, 0, "alice");
        link(2, 0, "bob");
        link(1, 1, "alice.tt");

        assertThatThrownBy(() -> link(1, 0, "alice.again")).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void resavingAPlatformTheUserAlreadyHasReplacesItsRow() {
        user(1, "Alice", true, 1);
        link(1, 0, "old");
        link(1, 1, "dropped");

        service.updateLinks("alice", List.of(
                new ProfileService.Link(Social.INSTAGRAM, "new", "https://www.instagram.com/new")));
        users.flush();

        assertThat(jdbc.queryForList("SELECT handle FROM social_link WHERE it_goes_user_id = 1", String.class))
                .containsExactly("new");
    }
}
