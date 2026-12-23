package com.mori.media;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class ImageTypeTest {

    @Test
    void recognisesJpeg() {
        byte[] data = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16};
        assertEquals(ImageType.JPEG, ImageType.detect(data));
    }

    @Test
    void recognisesPng() {
        byte[] data = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0};
        assertEquals(ImageType.PNG, ImageType.detect(data));
    }

    @Test
    void recognisesWebp() {
        byte[] data = "RIFF....WEBPVP8 ".getBytes(StandardCharsets.US_ASCII);
        assertEquals(ImageType.WEBP, ImageType.detect(data));
    }

    @Test
    void rejectsRiffFilesThatAreNotWebp() {
        byte[] data = "RIFF....WAVEfmt ".getBytes(StandardCharsets.US_ASCII);
        assertNull(ImageType.detect(data));
    }

    @Test
    void rejectsSvgAndTextEvenWhenTheyLookLikeImages() {
        assertNull(ImageType.detect("<svg xmlns=\"http://www.w3.org/2000/svg\"></svg>".getBytes(StandardCharsets.UTF_8)));
        assertNull(ImageType.detect("GIF89a....".getBytes(StandardCharsets.US_ASCII)));
    }

    @Test
    void rejectsEmptyAndTinyInput() {
        assertNull(ImageType.detect(null));
        assertNull(ImageType.detect(new byte[0]));
        assertNull(ImageType.detect(new byte[] {(byte) 0xFF, (byte) 0xD8}));
    }

    @Test
    void contentTypeAndExtensionMatchTheFormat() {
        assertEquals("image/jpeg", ImageType.JPEG.contentType());
        assertEquals("png", ImageType.PNG.extension());
        assertEquals("image/webp", ImageType.WEBP.contentType());
    }
}
