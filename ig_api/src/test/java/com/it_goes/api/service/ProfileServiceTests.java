package com.it_goes.api.service;

import com.it_goes.api.jpa.model.SocialLink;
import com.it_goes.api.jpa.model.User;
import com.it_goes.api.jpa.repo.UserRepository;
import com.it_goes.api.util.enums.Social;
import com.it_goes.api.util.exception.AccountRequestException;
import com.it_goes.api.util.exception.NotFoundException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class ProfileServiceTests {
    private final UserRepository users = mock(UserRepository.class);
    private final ProfileService service = new ProfileService(users);
    private final User owner = new User("owner", "owner@example.com", "hash", "Owner", "Skier", null);

    private static ProfileService.Link link(Social platform, String handle, String url) {
        return new ProfileService.Link(platform, handle, url);
    }

    @Test
    void peopleListUsesFirstNamesNoPhotoAndLinksInPlatformOrder() {
        owner.addSocialLink(new SocialLink("https://www.tiktok.com/@owner", Social.TIKTOK, "owner"));
        owner.addSocialLink(new SocialLink("https://www.instagram.com/owner", Social.INSTAGRAM, "owner.ig"));
        when(users.findAboutPeople()).thenReturn(List.of(owner));

        final List<ProfileService.Person> people = service.listPeople();

        assertThat(people).hasSize(1);
        assertThat(people.getFirst().name()).isEqualTo("Owner");
        assertThat(people.getFirst().photoUrl()).isNull();
        assertThat(people.getFirst().links()).extracting(ProfileService.Link::platform)
                .containsExactly(Social.INSTAGRAM, Social.TIKTOK);
    }

    @Test
    void updateReplacesAllLinksAndTrimsInput() {
        owner.addSocialLink(new SocialLink("https://www.instagram.com/old", Social.INSTAGRAM, "old"));
        owner.addSocialLink(new SocialLink("https://www.tiktok.com/@old", Social.TIKTOK, "old"));
        when(users.findByUsername("owner")).thenReturn(Optional.of(owner));

        final ProfileService.Profile saved = service.updateLinks("owner",
                List.of(link(Social.INSTAGRAM, "  new.name ", " https://instagram.com/new.name ")));

        assertThat(saved.links()).containsExactly(link(Social.INSTAGRAM, "new.name", "https://instagram.com/new.name"));
        assertThat(owner.getSocialLinks()).hasSize(1);
        // Old rows are flushed away before the new ones are added.
        verify(users).flush();
    }

    @Test
    void emptyListRemovesEveryLink() {
        owner.addSocialLink(new SocialLink("https://www.instagram.com/old", Social.INSTAGRAM, "old"));
        when(users.findByUsername("owner")).thenReturn(Optional.of(owner));

        assertThat(service.updateLinks("owner", List.of()).links()).isEmpty();
        assertThat(owner.getSocialLinks()).isEmpty();
    }

    @Test
    void invalidLinksAreRejectedBeforeAnyChange() {
        owner.addSocialLink(new SocialLink("https://www.instagram.com/keep", Social.INSTAGRAM, "keep"));
        when(users.findByUsername("owner")).thenReturn(Optional.of(owner));

        assertThatThrownBy(() -> service.updateLinks("owner", List.of(
                link(Social.INSTAGRAM, "a", "https://www.instagram.com/a"),
                link(Social.INSTAGRAM, "b", "https://www.instagram.com/b"))))
                .isInstanceOf(AccountRequestException.class).hasMessageContaining("at most one Instagram");
        assertThatThrownBy(() -> service.updateLinks("owner", List.of(link(Social.TIKTOK, " ", "https://www.tiktok.com/@a"))))
                .isInstanceOf(AccountRequestException.class).hasMessageContaining("TikTok name");
        assertThatThrownBy(() -> service.updateLinks("owner", List.of(link(Social.TIKTOK, "a".repeat(101), "https://www.tiktok.com/@a"))))
                .isInstanceOf(AccountRequestException.class).hasMessageContaining("1 to 100 characters");
        assertThatThrownBy(() -> service.updateLinks("owner", List.of(link(Social.YOUTUBE, "a", "https://evil.example/youtube.com"))))
                .isInstanceOf(AccountRequestException.class).hasMessageContaining("https://youtube.com/");
        assertThatThrownBy(() -> service.updateLinks("owner", List.of(link(null, "a", "https://www.instagram.com/a"))))
                .isInstanceOf(AccountRequestException.class).hasMessageContaining("platform");
        assertThatThrownBy(() -> service.updateLinks("owner", null))
                .isInstanceOf(AccountRequestException.class);

        assertThat(owner.getSocialLinks()).extracting(SocialLink::getHandle).containsExactly("keep");
        verify(users, never()).flush();
    }

    @Test
    void platformUrlsMustBeHttpsOnThatDomainWithAPath() {
        assertThat(ProfileService.isPlatformUrl("https://www.instagram.com/a", "instagram.com")).isTrue();
        assertThat(ProfileService.isPlatformUrl("https://instagram.com/a", "instagram.com")).isTrue();
        assertThat(ProfileService.isPlatformUrl("https://www.youtube.com/@a", "youtube.com")).isTrue();

        assertThat(ProfileService.isPlatformUrl("http://www.instagram.com/a", "instagram.com")).isFalse();
        assertThat(ProfileService.isPlatformUrl("https://www.instagram.com/", "instagram.com")).isFalse();
        assertThat(ProfileService.isPlatformUrl("https://www.instagram.com", "instagram.com")).isFalse();
        assertThat(ProfileService.isPlatformUrl("https://notinstagram.com/a", "instagram.com")).isFalse();
        assertThat(ProfileService.isPlatformUrl("https://instagram.com.evil.example/a", "instagram.com")).isFalse();
        assertThat(ProfileService.isPlatformUrl("https://user@instagram.com/a", "instagram.com")).isFalse();
        assertThat(ProfileService.isPlatformUrl("https://instagram.com:8443/a", "instagram.com")).isFalse();
        assertThat(ProfileService.isPlatformUrl("javascript:alert(1)", "instagram.com")).isFalse();
        assertThat(ProfileService.isPlatformUrl("https://instagram.com/" + "a".repeat(255), "instagram.com")).isFalse();
    }

    @Test
    void unknownUserIsNotFound() {
        when(users.findByUsername("ghost")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getProfile("ghost")).isInstanceOf(NotFoundException.class);
    }
}
