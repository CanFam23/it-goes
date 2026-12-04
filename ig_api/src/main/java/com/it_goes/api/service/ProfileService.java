package com.it_goes.api.service;

import com.it_goes.api.jpa.model.Image;
import com.it_goes.api.jpa.model.SocialLink;
import com.it_goes.api.jpa.model.User;
import com.it_goes.api.jpa.repo.ImageRepository;
import com.it_goes.api.jpa.repo.UserRepository;
import com.it_goes.api.util.enums.Social;
import com.it_goes.api.util.exception.AccountRequestException;
import com.it_goes.api.util.exception.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The people listed on the About page, and each user's own social links and photo. */
@Service
public class ProfileService {
    private static final Logger logger = LoggerFactory.getLogger(ProfileService.class);

    static final int MAX_HANDLE_LENGTH = 100;
    static final int MAX_URL_LENGTH = 255;

    private static final Map<Social, String> DOMAINS = Map.of(
            Social.INSTAGRAM, "instagram.com",
            Social.TIKTOK, "tiktok.com",
            Social.YOUTUBE, "youtube.com");

    private static final Map<Social, String> NAMES = Map.of(
            Social.INSTAGRAM, "Instagram",
            Social.TIKTOK, "TikTok",
            Social.YOUTUBE, "YouTube");

    private final UserRepository users;
    private final ImageRepository images;

    public ProfileService(UserRepository users, ImageRepository images) {
        this.users = users;
        this.images = images;
    }

    @Transactional(readOnly = true)
    public List<Person> listPeople() {
        return users.findAboutPeople().stream()
                .map(user -> new Person(user.getFirstName(), photoUrl(user), links(user)))
                .toList();
    }

    @Transactional(readOnly = true)
    public Profile getProfile(String username) {
        return profile(user(username));
    }

    /** Replaces all of the user's links with the given ones; an empty list removes them all. */
    @Transactional
    public Profile updateLinks(String username, List<Link> requested) {
        if (requested == null) {
            throw badRequest("Please check the request fields and try again.");
        }
        final Set<Social> seen = EnumSet.noneOf(Social.class);
        final List<SocialLink> validated = requested.stream().map(link -> validate(link, seen)).toList();

        final User user = user(username);
        user.clearSocialLinks();
        // Delete the old rows before inserting, so a re-added platform doesn't hit the one-per-platform index.
        users.flush();
        validated.forEach(user::addSocialLink);
        logger.info("updateLinks: User #{} saved {} social link(s)", user.getId(), validated.size());
        return profile(user);
    }

    /**
     * Sets the user's profile photo to an image they uploaded that isn't in a trip. The replaced photo is left
     * for the abandoned-image cleanup.
     */
    @Transactional
    public Profile setPhoto(String username, Long imageId) {
        if (imageId == null) {
            throw badRequest("Choose a photo to upload.");
        }
        final User user = user(username);
        final Image image = images.findLockedById(imageId).orElseThrow(() -> new NotFoundException("Image not found."));
        if (image.getOwner() == null || !image.getOwner().getUsername().equals(username)) {
            throw new AccountRequestException(HttpStatus.FORBIDDEN, "Only the image owner can use this photo.");
        }
        if (images.countAttachedTrips(image.getId()) > 0) {
            throw badRequest("That photo is in a trip. Upload a new photo for your profile.");
        }
        user.setProfileImage(image);
        logger.info("setPhoto: User #{} set image #{} as their profile photo", user.getId(), image.getId());
        return profile(user);
    }

    private static Profile profile(User user) {
        return new Profile(user.isShowOnAbout(), photoUrl(user), links(user));
    }

    private static String photoUrl(User user) {
        return user.getProfileImage() == null ? null : ImageService.buildImageUrl(user.getProfileImage().getS3Key());
    }

    private static SocialLink validate(Link link, Set<Social> seen) {
        if (link == null || link.platform() == null) {
            throw badRequest("Choose a platform for each link.");
        }
        final String name = NAMES.get(link.platform());
        if (!seen.add(link.platform())) {
            throw badRequest("Add at most one " + name + " link.");
        }
        final String handle = link.handle() == null ? "" : link.handle().strip();
        if (handle.isEmpty() || handle.length() > MAX_HANDLE_LENGTH) {
            throw badRequest("Enter your " + name + " name (1 to " + MAX_HANDLE_LENGTH + " characters).");
        }
        final String url = link.url() == null ? "" : link.url().strip();
        if (!isPlatformUrl(url, DOMAINS.get(link.platform()))) {
            throw badRequest("Enter your " + name + " link, starting with https://" + DOMAINS.get(link.platform()) + "/.");
        }
        return new SocialLink(url, link.platform(), handle);
    }

    /** True for an https URL on the domain (or a subdomain of it) with a path to a page, and nothing hidden in it. */
    static boolean isPlatformUrl(String url, String domain) {
        if (url.isEmpty() || url.length() > MAX_URL_LENGTH) {
            return false;
        }
        final URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException e) {
            return false;
        }
        final String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        final String path = uri.getPath() == null ? "" : uri.getPath();
        return "https".equalsIgnoreCase(uri.getScheme())
                && uri.getRawUserInfo() == null
                && uri.getPort() == -1
                && (host.equals(domain) || host.endsWith("." + domain))
                && !path.isEmpty() && !path.equals("/");
    }

    private static List<Link> links(User user) {
        return user.getSocialLinks().stream()
                .sorted(Comparator.comparing(SocialLink::getPlatformEnum))
                .map(link -> new Link(link.getPlatformEnum(), link.getHandle(), link.getUrl()))
                .toList();
    }

    private User user(String username) {
        return users.findByUsername(username).orElseThrow(() -> new NotFoundException("User not found."));
    }

    private static AccountRequestException badRequest(String message) {
        return new AccountRequestException(HttpStatus.BAD_REQUEST, message);
    }

    public record Link(Social platform, String handle, String url) {}
    public record Person(String name, String photoUrl, List<Link> links) {}
    public record Profile(boolean showOnAbout, String photoUrl, List<Link> links) {}
}
