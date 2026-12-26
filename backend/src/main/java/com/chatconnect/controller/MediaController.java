package com.chatconnect.controller;

import com.chatconnect.dto.ApiResponse;
import com.chatconnect.dto.media.MediaUploadResponse;
import com.chatconnect.security.SecurityUtils;
import com.chatconnect.service.CloudinaryService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/media")
public class MediaController {

    private final CloudinaryService cloudinaryService;

    public MediaController(CloudinaryService cloudinaryService) {
        this.cloudinaryService = cloudinaryService;
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<MediaUploadResponse>> upload(@RequestParam("file") MultipartFile file) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        MediaUploadResponse result = cloudinaryService.uploadMedia(file, currentUserId);
        return ResponseEntity.ok(ApiResponse.ok("Media uploaded.", result));
    }
}
