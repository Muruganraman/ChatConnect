package com.chatconnect.controller;

import com.chatconnect.dto.ApiResponse;
import com.chatconnect.dto.message.MessagePageResponse;
import com.chatconnect.dto.message.MessageResponse;
import com.chatconnect.dto.message.SendMessageRequest;
import com.chatconnect.security.SecurityUtils;
import com.chatconnect.service.MessageService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class MessageController {

    private final MessageService messageService;

    public MessageController(MessageService messageService) {
        this.messageService = messageService;
    }

    @GetMapping("/conversations/{id}/messages")
    public ResponseEntity<ApiResponse<MessagePageResponse>> getMessages(
            @PathVariable("id") Long conversationId,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "40") int size) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        MessagePageResponse result = messageService.getConversationMessages(conversationId, currentUserId, page, size);
        return ResponseEntity.ok(ApiResponse.ok(result));
    }

    @PostMapping("/conversations/{id}/messages")
    public ResponseEntity<ApiResponse<MessageResponse>> sendMessage(
            @PathVariable("id") Long conversationId,
            @Valid @RequestBody SendMessageRequest request) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        MessageResponse response = messageService.sendMessage(
                conversationId,
                currentUserId,
                request.content(),
                request.clientMessageId(),
                request.messageType(),
                request.mediaUrl(),
                request.mediaPublicId()
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Message sent.", response));
    }

    @PostMapping("/conversations/{id}/read")
    public ResponseEntity<ApiResponse<Void>> markRead(@PathVariable("id") Long conversationId) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        messageService.markConversationRead(conversationId, currentUserId);
        return ResponseEntity.ok(ApiResponse.okMessage("Messages marked as read."));
    }

    @DeleteMapping("/messages/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteMessage(
            @PathVariable("id") Long messageId,
            @RequestParam(name = "scope", defaultValue = "everyone") String scope) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        messageService.deleteMessage(messageId, currentUserId, scope);
        String msg = "me".equalsIgnoreCase(scope) ? "Message deleted for you." : "Message deleted for everyone.";
        return ResponseEntity.ok(ApiResponse.okMessage(msg));
    }
}
