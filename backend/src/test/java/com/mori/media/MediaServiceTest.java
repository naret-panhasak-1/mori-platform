package com.mori.media;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.mori.common.AppException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;

class MediaServiceTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3};

    /** Remembers what was stored instead of talking to a bucket. */
    private static class RecordingStorage implements ImageStorage {
        final List<String> keys = new ArrayList<>();
        final List<String> contentTypes = new ArrayList<>();

        @Override
        public void put(String key, String contentType, byte[] data) {
            keys.add(key);
            contentTypes.add(contentType);
        }
    }

    private static MediaProperties props(String baseUrl, long maxBytes) {
        return new MediaProperties(true, "", "auto", "bucket", "key", "secret", baseUrl, true, maxBytes);
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<ImageStorage> provider(ImageStorage storage) {
        ObjectProvider<ImageStorage> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(storage);
        return provider;
    }

    private static MediaService service(RecordingStorage storage, String baseUrl, long maxBytes) {
        return new MediaService(props(baseUrl, maxBytes), provider(storage));
    }

    @Test
    void storesAValidImageAndReturnsItsPublicUrl() {
        RecordingStorage storage = new RecordingStorage();
        String url = service(storage, "https://cdn.example.com", 1024).upload("products", PNG);

        assertEquals(1, storage.keys.size());
        assertEquals("image/png", storage.contentTypes.get(0));
        String key = storage.keys.get(0);
        assertTrue(key.startsWith("products/"));
        assertTrue(key.endsWith(".png"));
        assertEquals("https://cdn.example.com/" + key, url);
    }

    @Test
    void aTrailingSlashOnTheBaseUrlIsIgnored() {
        RecordingStorage storage = new RecordingStorage();
        String url = service(storage, "https://cdn.example.com/media/", 1024).upload("banners", PNG);
        assertTrue(url.startsWith("https://cdn.example.com/media/banners/"));
    }

    @Test
    void everyUploadGetsAFreshKey() {
        RecordingStorage storage = new RecordingStorage();
        MediaService service = service(storage, "https://cdn.example.com", 1024);
        service.upload("products", PNG);
        service.upload("products", PNG);
        assertEquals(2, storage.keys.size());
        assertTrue(!storage.keys.get(0).equals(storage.keys.get(1)));
    }

    @Test
    void rejectsAFileThatIsNotAnImage() {
        MediaService service = service(new RecordingStorage(), "https://cdn.example.com", 1024);
        AppException ex = assertThrows(AppException.class, () -> service.upload("products", "hello".getBytes()));
        assertEquals("UNSUPPORTED_IMAGE", ex.getCode());
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }

    @Test
    void rejectsAnImageOverTheSizeLimit() {
        MediaService service = service(new RecordingStorage(), "https://cdn.example.com", 8);
        AppException ex = assertThrows(AppException.class, () -> service.upload("products", PNG));
        assertEquals("IMAGE_TOO_LARGE", ex.getCode());
    }

    @Test
    void rejectsAnEmptyFile() {
        MediaService service = service(new RecordingStorage(), "https://cdn.example.com", 1024);
        AppException ex = assertThrows(AppException.class, () -> service.upload("products", new byte[0]));
        assertEquals("EMPTY_FILE", ex.getCode());
    }

    @Test
    void rejectsAFolderThatIsNotOnTheList() {
        MediaService service = service(new RecordingStorage(), "https://cdn.example.com", 1024);
        AppException ex = assertThrows(AppException.class, () -> service.upload("../etc", PNG));
        assertEquals("INVALID_FOLDER", ex.getCode());
    }

    @Test
    void saysSoWhenStorageIsNotSetUp() {
        MediaService service = new MediaService(props("https://cdn.example.com", 1024), provider(null));
        AppException ex = assertThrows(AppException.class, () -> service.upload("products", PNG));
        assertEquals("MEDIA_NOT_CONFIGURED", ex.getCode());
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatus());
    }

    @Test
    void keysAreFiledByFolderYearAndMonth() {
        String key = MediaService.key("promotions", ImageType.WEBP);
        assertNotNull(key);
        assertTrue(key.matches("promotions/\\d{4}/\\d{2}/[0-9a-f-]{36}\\.webp"));
    }
}
