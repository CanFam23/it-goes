package com.it_goes.api.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.it_goes.api.dto.TripImageSelection;
import com.it_goes.api.jpa.model.Image;
import com.it_goes.api.jpa.model.ImageUploadIntent;
import com.it_goes.api.jpa.model.Trip;
import com.it_goes.api.jpa.model.User;
import com.it_goes.api.jpa.repo.ImageRepository;
import com.it_goes.api.jpa.repo.ImageUploadIntentRepository;
import com.it_goes.api.jpa.repo.TripRepository;
import com.it_goes.api.jpa.repo.UserRepository;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.core.ResponseBytes;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@ExtendWith(MockitoExtension.class)
class TripImageServiceTests {
    @Mock ImageRepository images;
    @Mock ImageUploadIntentRepository intents;
    @Mock TripRepository trips;
    @Mock UserRepository users;
    @Mock S3Presigner presigner;
    @Mock S3Client s3;
    private final ObjectMapper mapper = new ObjectMapper();

    @BeforeAll
    static void imageHost() {
        ImageService.setBaseUrl("https://images.example.test");
    }

    private TripImageService service() {
        return new TripImageService(images, intents, trips, users, presigner, s3, "it-goes");
    }

    private Image image(String ownerName) {
        User owner = new User(ownerName, ownerName + "@example.com", "hash", "A", "B", null);
        Image image = new Image("images/uploads/a.jpg", "a.jpg");
        ReflectionTestUtils.setField(image, "id", 11L);
        image.setOwner(owner);
        image.setContentType("image/jpeg");
        image.setByteSize(5L);
        return image;
    }

    @Test
    void completionChecksActualObjectBeforeMakingItUsable() {
        User alice = new User("alice", "alice@example.com", "hash", "A", "B", null);
        ImageUploadIntent intent = new ImageUploadIntent("images/uploads/a.jpg", "a.jpg", alice, "image/jpeg", 5);
        ReflectionTestUtils.setField(intent, "id", 11L);
        when(intents.findLockedById(11L)).thenReturn(Optional.of(intent));
        when(images.saveAndFlush(any(Image.class))).thenAnswer(call -> {
            Image saved = call.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 12L);
            return saved;
        });
        when(s3.headObject(any(HeadObjectRequest.class))).thenReturn(HeadObjectResponse.builder()
                .contentLength(4L).contentType("image/jpeg").build(), HeadObjectResponse.builder()
                .contentLength(5L).contentType("image/jpeg").build());
        when(s3.getObjectAsBytes(any(GetObjectRequest.class))).thenReturn(ResponseBytes.fromByteArray(
                GetObjectResponse.builder().build(), new byte[] {(byte) 0xff, (byte) 0xd8, (byte) 0xff}));
        assertThatThrownBy(() -> service().complete("alice", 11L)).hasMessageContaining("did not match");
        verify(images, never()).saveAndFlush(any());
        assertThat(service().complete("alice", 11L).id()).isEqualTo(12L);
        verify(images).saveAndFlush(any());
    }

    @Test
    void completionRejectsFilesWithFalseImageContentType() {
        User alice = new User("alice", "alice@example.com", "hash", "A", "B", null);
        ImageUploadIntent intent = new ImageUploadIntent("images/uploads/a.jpg", "a.jpg", alice, "image/jpeg", 5);
        when(intents.findLockedById(11L)).thenReturn(Optional.of(intent));
        when(s3.headObject(any(HeadObjectRequest.class))).thenReturn(HeadObjectResponse.builder()
                .contentLength(5L).contentType("image/jpeg").build());
        when(s3.getObjectAsBytes(any(GetObjectRequest.class))).thenReturn(ResponseBytes.fromByteArray(
                GetObjectResponse.builder().build(), "hello".getBytes()));
        assertThatThrownBy(() -> service().complete("alice", 11L)).hasMessageContaining("not a supported image");
        verify(images, never()).saveAndFlush(any());
    }

    @Test
    void tripRejectsAnothersPhotoAndUnlistedInlinePhoto() throws Exception {
        Trip trip = new Trip("Snow", new User("alice", "a@example.com", "hash", "A", "B", null), null, java.time.LocalDate.now());
        var body = mapper.readTree("""
                {"root":{"type":"root","children":[{"type":"paragraph","children":[{"type":"text","text":"Snow"}]},
                {"type":"image","imageId":11,"version":1}]}}
                """);
        when(images.findLockedById(11L)).thenReturn(Optional.of(image("bob")));
        assertThatThrownBy(() -> service().apply("alice", trip, List.of(new TripImageSelection(11L, "Trees")), 11L, body))
                .hasMessageContaining("Only the image owner");
        assertThatThrownBy(() -> service().apply("alice", trip, List.of(), null, body))
                .hasMessageContaining("Choose uploaded photos");
    }

    @Test
    void tripAttachesOwnedPhotoWithCoverAndCaption() throws Exception {
        Trip trip = new Trip("Snow", new User("alice", "a@example.com", "hash", "A", "B", null), null, java.time.LocalDate.now());
        Image photo = image("alice");
        when(images.findLockedById(11L)).thenReturn(Optional.of(photo));
        var body = mapper.readTree("""
                {"root":{"type":"root","children":[{"type":"paragraph","children":[{"type":"text","text":"Snow"}]},
                {"type":"image","imageId":11,"version":1}]}}
                """);
        service().apply("alice", trip, List.of(new TripImageSelection(11L, "Fresh tracks")), 11L, body);
        assertThat(trip.getImages()).containsExactly(photo);
        assertThat(trip.getCoverImageKey()).isEqualTo("images/uploads/a.jpg");
        assertThat(photo.getCaption()).isEqualTo("Fresh tracks");
    }

    @Test
    void tripRejectsTheAuthorsProfilePhoto() throws Exception {
        Trip trip = new Trip("Snow", new User("alice", "a@example.com", "hash", "A", "B", null), null, java.time.LocalDate.now());
        when(images.findLockedById(11L)).thenReturn(Optional.of(image("alice")));
        when(users.existsByProfileImageId(11L)).thenReturn(true);
        var body = mapper.readTree("""
                {"root":{"type":"root","children":[{"type":"paragraph","children":[{"type":"text","text":"Snow"}]}]}}
                """);
        assertThatThrownBy(() -> service().apply("alice", trip, List.of(new TripImageSelection(11L, "")), null, body))
                .hasMessageContaining("Choose uploaded photos");
        assertThat(trip.getImages()).isEmpty();
    }
}
