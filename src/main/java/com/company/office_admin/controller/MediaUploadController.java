package com.company.office_admin.controller;

import com.company.office_admin.service.MediaStorageService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/media")
public class MediaUploadController {

    private final MediaStorageService mediaStorageService;

    public MediaUploadController(MediaStorageService mediaStorageService) {
        this.mediaStorageService = mediaStorageService;
    }

    @PostMapping("/upload")
    public ResponseEntity<Map<String, Object>> uploadMedia(@RequestParam("file") MultipartFile file) {
        try {
            MediaStorageService.StoredMedia stored = mediaStorageService.store(file);
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "url", stored.url(),
                    "mediaType", stored.mediaType(),
                    "fileName", stored.fileName(),
                    "sizeBytes", stored.sizeBytes(),
                    "provider", stored.provider()
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "message", e.getMessage()
            ));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of(
                    "success", false,
                    "message", "Failed to store media: " + e.getMessage()
            ));
        }
    }
}
