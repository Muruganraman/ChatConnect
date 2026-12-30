package com.chatconnect.controller;

import com.chatconnect.dto.ApiResponse;
import com.chatconnect.dto.conversation.ConversationResponse;
import com.chatconnect.dto.conversation.CreateConversationRequest;
import com.chatconnect.security.SecurityUtils;
import com.chatconnect.service.ConversationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/conversations")
public class ConversationController {

    private final ConversationService conversationService;

    public ConversationController(ConversationService conversationService) {
        this.conversationService = conversationService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ConversationResponse>> createOrGet(
            @Valid @RequestBody CreateConversationRequest request) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        ConversationResponse response =
                conversationService.createOrGetConversation(currentUserId, request.participantId());
        return ResponseEntity.status(HttpStatus.OK)
                .body(ApiResponse.ok("Private conversation ready.", response));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<ConversationResponse>>> listMine() {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(ApiResponse.ok(conversationService.listUserConversations(currentUserId)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ConversationResponse>> getById(@PathVariable("id") Long id) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(ApiResponse.ok(conversationService.getConversation(id, currentUserId)));
    }

    @PutMapping("/{id}/disappearing")
    public ResponseEntity<ApiResponse<ConversationResponse>> setDisappearing(
            @PathVariable("id") Long id,
            @RequestParam("seconds") int seconds) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(ApiResponse.ok("Disappearing timer updated.",
                conversationService.setDisappearingTimer(id, currentUserId, seconds)));
    }
}
