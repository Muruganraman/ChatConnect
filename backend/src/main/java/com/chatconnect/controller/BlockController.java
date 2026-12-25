package com.chatconnect.controller;

import com.chatconnect.dto.ApiResponse;
import com.chatconnect.dto.user.UserResponse;
import com.chatconnect.security.SecurityUtils;
import com.chatconnect.service.BlockService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/users")
public class BlockController {

    private final BlockService blockService;

    public BlockController(BlockService blockService) {
        this.blockService = blockService;
    }

    @GetMapping("/blocked")
    public ResponseEntity<ApiResponse<List<UserResponse>>> getBlockedUsers() {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(ApiResponse.ok(blockService.getBlockedUsers(currentUserId)));
    }

    @PostMapping("/{id}/block")
    public ResponseEntity<ApiResponse<Void>> blockUser(@PathVariable("id") Long targetUserId) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        blockService.blockUser(currentUserId, targetUserId);
        return ResponseEntity.ok(ApiResponse.okMessage("User blocked."));
    }

    @DeleteMapping("/{id}/block")
    public ResponseEntity<ApiResponse<Void>> unblockUser(@PathVariable("id") Long targetUserId) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        blockService.unblockUser(currentUserId, targetUserId);
        return ResponseEntity.ok(ApiResponse.okMessage("User unblocked."));
    }
}
