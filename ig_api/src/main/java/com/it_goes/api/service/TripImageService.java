package com.it_goes.api.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.it_goes.api.dto.GalleryImageDto;
import com.it_goes.api.dto.GalleryPageDto;
import com.it_goes.api.dto.TripImageDto;
import com.it_goes.api.dto.TripImageSelection;
import com.it_goes.api.jpa.model.Image;
import com.it_goes.api.jpa.model.ImageUploadIntent;
import com.it_goes.api.jpa.model.Trip;
import com.it_goes.api.jpa.model.User;
import com.it_goes.api.jpa.repo.ImageRepository;
import com.it_goes.api.jpa.repo.ImageUploadIntentRepository;
import com.it_goes.api.jpa.repo.TripRepository;
import com.it_goes.api.jpa.repo.UserRepository;
import com.it_goes.api.util.exception.AccountRequestException;
import com.it_goes.api.util.exception.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class TripImageService {
    private static final Logger logger = LoggerFactory.getLogger(TripImageService.class);
    private static final long MAX_BYTES = 50_000_000;
    static final int MAX_GALLERY_PAGE_SIZE = 24;
    private final ImageRepository images;
    private final ImageUploadIntentRepository intents;
    private final TripRepository trips;
    private final UserRepository users;
    private final S3Presigner presigner;
    private final S3Client s3;
    private final String bucket;

    public TripImageService(ImageRepository images, ImageUploadIntentRepository intents,
                            TripRepository trips, UserRepository users,
                            S3Presigner presigner, S3Client s3,
                            @Value("${images.bucket}") String bucket) {
        this.images = images;
        this.intents = intents;
        this.trips = trips;
        this.users = users;
        this.presigner = presigner;
        this.s3 = s3;
        this.bucket = bucket;
    }

    public record UploadIntent(Long id, String uploadUrl, String contentType) {}

    @Transactional
    public UploadIntent intent(String username, String filename, String contentType, long size) {
        String extension = switch (contentType) {
            case "image/jpeg" -> "jpg";
            case "image/png" -> "png";
            case "image/webp" -> "webp";
            default -> throw new AccountRequestException(HttpStatus.BAD_REQUEST, "Choose a JPEG, PNG, or WebP image.");
        };
        if (size < 1 || size > MAX_BYTES || filename == null || filename.isBlank() || filename.length() > 255) {
            throw new AccountRequestException(HttpStatus.BAD_REQUEST, "Choose an image up to 50 MB.");
        }
        User owner = users.findByUsername(username).orElseThrow(() -> new NotFoundException("User not found."));
        String key = "images/uploads/" + UUID.randomUUID() + "." + extension;
        ImageUploadIntent intent = intents.saveAndFlush(new ImageUploadIntent(key, filename, owner, contentType, size));
        var put = PutObjectRequest.builder().bucket(bucket).key(key).contentType(contentType)
                .cacheControl("public, max-age=31536000, immutable").build();
        var signed = presigner.presignPutObject(PutObjectPresignRequest.builder()
                .signatureDuration(Duration.ofMinutes(10)).putObjectRequest(put).build());
        logger.info("intent: User #{} started upload intent #{} ({}, {} bytes)", owner.getId(), intent.getId(), contentType, size);
        return new UploadIntent(intent.getId(), signed.url().toString(), contentType);
    }

    @Transactional
    public TripImageDto complete(String username, long id) {
        ImageUploadIntent intent = intents.findLockedById(id).orElseThrow(() -> new NotFoundException("Upload not found."));
        if (!intent.getOwner().getUsername().equals(username)) {
            throw new AccountRequestException(HttpStatus.FORBIDDEN, "Only the upload owner can complete this photo.");
        }
        if (intent.getCompletedImage() == null) {
            software.amazon.awssdk.services.s3.model.HeadObjectResponse head;
            try {
                head = s3.headObject(HeadObjectRequest.builder().bucket(bucket).key(intent.getS3Key()).build());
            } catch (S3Exception ex) {
                if (ex.statusCode() == 404) {
                    logger.info("complete: Upload intent #{} has no object in S3 yet", id);
                    throw new AccountRequestException(HttpStatus.BAD_REQUEST, "Upload the photo before completing it.");
                }
                logger.error("complete: S3 check failed for upload intent #{} (status {})", id, ex.statusCode(), ex);
                throw ex;
            }
            if (head.contentLength() == null || !head.contentLength().equals(intent.getByteSize())
                    || !intent.getContentType().equals(head.contentType())) {
                logger.warn("complete: Upload intent #{} size or type does not match the uploaded object", id);
                throw new AccountRequestException(HttpStatus.BAD_REQUEST, "Uploaded image did not match the selected file.");
            }
            byte[] signature = s3.getObjectAsBytes(GetObjectRequest.builder().bucket(bucket)
                    .key(intent.getS3Key()).range("bytes=0-15").build()).asByteArray();
            if (!validSignature(intent.getContentType(), signature)) {
                logger.warn("complete: Upload intent #{} is not a valid {} file", id, intent.getContentType());
                throw new AccountRequestException(HttpStatus.BAD_REQUEST, "Uploaded file is not a supported image.");
            }
            Image image = new Image(intent.getS3Key(), intent.getImageName());
            image.setOwner(intent.getOwner());
            image.setContentType(intent.getContentType());
            image.setByteSize(intent.getByteSize());
            image.setCreatedAt(Instant.now());
            intent.setCompletedImage(images.saveAndFlush(image));
            logger.info("complete: User #{} completed upload intent #{} as image #{}",
                    intent.getOwner().getId(), id, intent.getCompletedImage().getId());
        }
        return dto(intent.getCompletedImage());
    }

    @Transactional(readOnly = true)
    public List<TripImageDto> list(long tripId) {
        Trip trip = trips.findById(tripId).orElseThrow(() -> new NotFoundException("Trip not found."));
        return trip.getImages().stream().map(this::dto).sorted((a, b) -> a.id().compareTo(b.id())).toList();
    }

    @Transactional
    public void apply(String username, Trip trip, List<TripImageSelection> choices, Long coverId, JsonNode body) {
        if (choices == null) return; // Old callers retain existing images.
        if (choices.size() > 30) rejectInvalidImageSelection();
        Set<Long> ids = new HashSet<>();
        List<Image> selected = new ArrayList<>();
        for (TripImageSelection choice : choices) {
            if (choice == null || choice.id() == null || !ids.add(choice.id())
                    || choice.caption() != null && choice.caption().length() > 500) rejectInvalidImageSelection();
            Image image = owned(username, choice.id());
            if (images.countAttachedTrips(image.getId()) > (trip.getImages().contains(image) ? 1 : 0)
                    || users.existsByProfileImageId(image.getId())) rejectInvalidImageSelection();
            image.setCaption(choice.caption() == null ? "" : choice.caption().strip());
            selected.add(image);
        }
        if (coverId != null && !ids.contains(coverId)) rejectInvalidImageSelection();
        if (!ids.containsAll(TripBody.referencedImages(body))) rejectInvalidImageSelection();
        for (Image old : List.copyOf(trip.getImages())) if (!selected.contains(old)) trip.removeImage(old);
        selected.forEach(trip::addImage);
        trip.setCoverImageKey(coverId == null ? null : selected.stream()
                .filter(image -> image.getId().equals(coverId)).findFirst().orElseThrow().getS3Key());
    }

    private Image owned(String username, long id) {
        Image image = images.findLockedById(id).orElseThrow(() -> new NotFoundException("Image not found."));
        if (image.getOwner() == null || !image.getOwner().getUsername().equals(username)) {
            throw new AccountRequestException(HttpStatus.FORBIDDEN, "Only the image owner can use this photo.");
        }
        return image;
    }

    private TripImageDto dto(Image image) {
        return new TripImageDto(image.getId(), ImageService.buildImageUrl(image.getS3Key()), image.getCaption());
    }

    @Transactional(readOnly = true)
    public GalleryPageDto gallery(int page, int size, Long locationId, Long seasonId, String sort) {
        if (page < 0 || size < 1 || size > MAX_GALLERY_PAGE_SIZE)
            throw new AccountRequestException(HttpStatus.BAD_REQUEST, "Invalid page or size.");
        if (!"newest".equals(sort) && !"oldest".equals(sort))
            throw new AccountRequestException(HttpStatus.BAD_REQUEST, "Invalid sort.");
        Pageable pageable = PageRequest.of(page, size);
        Page<Long> idPage = "oldest".equals(sort)
                ? images.findGalleryIdsOldest(locationId, seasonId, pageable)
                : images.findGalleryIdsNewest(locationId, seasonId, pageable);
        List<Long> ids = idPage.getContent();
        if (ids.isEmpty()) return new GalleryPageDto(List.of(), (int) idPage.getTotalPages());
        Map<Long, Image> byId = images.findByIdsWithTrips(ids).stream()
                .collect(Collectors.toMap(Image::getId, Function.identity()));
        List<GalleryImageDto> dtos = ids.stream()
                .map(byId::get).filter(Objects::nonNull)
                .map(this::toGalleryDto).toList();
        return new GalleryPageDto(dtos, idPage.getTotalPages());
    }

    private GalleryImageDto toGalleryDto(Image image) {
        Trip trip = image.getTrips().stream()
                .min(Comparator.comparing(Trip::getId)).orElseThrow();
        return new GalleryImageDto(image.getId(), ImageService.buildImageUrl(image.getS3Key()),
                image.getCaption(), trip.getId(), trip.getTitle(), trip.getDateOfTrip());
    }

    private static void rejectInvalidImageSelection() {
        throw new AccountRequestException(HttpStatus.BAD_REQUEST, "Choose uploaded photos that belong to you and this trip.");
    }

    private static boolean validSignature(String type, byte[] bytes) {
        if (bytes == null) return false;
        return switch (type) {
            case "image/jpeg" -> bytes.length >= 3 && (bytes[0] & 0xff) == 0xff
                    && (bytes[1] & 0xff) == 0xd8 && (bytes[2] & 0xff) == 0xff;
            case "image/png" -> bytes.length >= 8 && (bytes[0] & 0xff) == 0x89
                    && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G'
                    && bytes[4] == 13 && bytes[5] == 10 && bytes[6] == 26 && bytes[7] == 10;
            case "image/webp" -> bytes.length >= 12 && bytes[0] == 'R' && bytes[1] == 'I'
                    && bytes[2] == 'F' && bytes[3] == 'F' && bytes[8] == 'W'
                    && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
            default -> false;
        };
    }

    @Scheduled(cron = "0 0 3 * * *")
    @Transactional
    public void cleanAbandoned() {
        Instant cutoff = Instant.now().minus(Duration.ofDays(7));
        int deletedIntents = 0, deletedImages = 0;
        for (ImageUploadIntent candidate : intents.findByCreatedAtBefore(cutoff)) {
            ImageUploadIntent intent = intents.findLockedById(candidate.getId()).orElse(null);
            if (intent == null || !intent.getCreatedAt().isBefore(cutoff)) continue;
            if (intent.getCompletedImage() == null) {
                s3.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(intent.getS3Key()).build());
            }
            intents.delete(intent);
            deletedIntents++;
        }
        intents.flush();
        for (Image candidate : images.findAbandoned(cutoff)) {
            Image image = images.findLockedById(candidate.getId()).orElse(null);
            if (image == null || image.getCreatedAt() == null || !image.getCreatedAt().isBefore(cutoff)
                    || images.countAttachedTrips(image.getId()) != 0
                    || users.existsByProfileImageId(image.getId())) continue;
            s3.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(image.getS3Key()).build());
            images.delete(image);
            deletedImages++;
        }
        logger.info("cleanAbandoned: Removed {} upload intents and {} unattached images older than 7 days",
                deletedIntents, deletedImages);
    }
}
