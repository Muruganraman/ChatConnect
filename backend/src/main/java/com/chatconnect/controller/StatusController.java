package com.chatconnect.controller;

import com.chatconnect.dto.ApiResponse;
import com.chatconnect.dto.status.CreateStatusRequest;
import com.chatconnect.dto.status.StatusResponse;
import com.chatconnect.security.SecurityUtils;
import com.chatconnect.service.StatusService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/statuses")
public class StatusController {

    private final StatusService statusService;

    public StatusController(StatusService statusService) {
        this.statusService = statusService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<StatusResponse>> create(@Valid @RequestBody CreateStatusRequest request) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Status posted.", statusService.createStatus(currentUserId, request)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<StatusResponse>>> listVisible() {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(ApiResponse.ok(statusService.listVisibleStatuses(currentUserId)));
    }

    @PostMapping("/{id}/view")
    public ResponseEntity<ApiResponse<Void>> markViewed(@PathVariable("id") Long id) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        statusService.markViewed(id, currentUserId);
        return ResponseEntity.ok(ApiResponse.okMessage("Marked viewed."));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteOwn(@PathVariable("id") Long id) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        statusService.deleteOwnStatus(id, currentUserId);
        return ResponseEntity.ok(ApiResponse.okMessage("Status deleted."));
    }
}
