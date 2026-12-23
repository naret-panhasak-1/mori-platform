package com.mori.media;

import com.mori.common.AppException;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class MediaService {

    /** Where an image may be filed. A fixed list so a caller can never choose an arbitrary object key. */
    public static final Set<String> FOLDERS = Set.of("products", "banners", "promotions");

    private final MediaProperties props;
    private final ObjectProvider<ImageStorage> storage;

    public MediaService(MediaProperties props, ObjectProvider<ImageStorage> storage) {
        this.props = props;
        this.storage = storage;
    }

    /** Validates the image, stores it under a new random key and returns the public URL to save on the record. */
    public String upload(String folder, byte[] data) {
        if (!FOLDERS.contains(folder)) {
            throw AppException.badRequest("INVALID_FOLDER", "Unknown image folder");
        }
        ImageStorage target = storage.getIfAvailable();
        if (target == null) {
            throw new AppException(HttpStatus.SERVICE_UNAVAILABLE, "MEDIA_NOT_CONFIGURED",
                    "Image upload is not set up. Paste an image URL instead, or ask your administrator to enable it.");
        }
        if (data == null || data.length == 0) {
            throw AppException.badRequest("EMPTY_FILE", "Choose an image file");
        }
        if (data.length > props.maxBytes()) {
            throw AppException.badRequest("IMAGE_TOO_LARGE",
                    "The image is larger than " + (props.maxBytes() / (1024 * 1024)) + " MB");
        }
        ImageType type = ImageType.detect(data);
        if (type == null) {
            throw AppException.badRequest("UNSUPPORTED_IMAGE", "Use a JPEG, PNG or WebP image");
        }
        String key = key(folder, type);
        target.put(key, type.contentType(), data);
        return props.publicBaseUrl().replaceAll("/+$", "") + "/" + key;
    }

    static String key(String folder, ImageType type) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        return "%s/%d/%02d/%s.%s".formatted(folder, today.getYear(), today.getMonthValue(), UUID.randomUUID(),
                type.extension());
    }
}
