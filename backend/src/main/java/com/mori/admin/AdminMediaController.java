package com.mori.admin;

import com.mori.common.AppException;
import com.mori.media.MediaService;
import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Image upload for product, banner and promotion pictures. Returns the public URL to put on the record. */
@RestController
@RequestMapping("/api/v1/admin/media")
@PreAuthorize("hasAnyAuthority('PERM_MANAGE_PRODUCTS', 'PERM_MANAGE_PROMOTIONS')")
public class AdminMediaController {

    public record UploadResponse(String url) {
    }

    private final MediaService media;

    public AdminMediaController(MediaService media) {
        this.media = media;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public UploadResponse upload(@RequestParam("folder") String folder, @RequestParam("file") MultipartFile file) {
        try {
            return new UploadResponse(media.upload(folder, file.getBytes()));
        } catch (IOException e) {
            throw AppException.badRequest("UNREADABLE_FILE", "The file could not be read");
        }
    }
}
