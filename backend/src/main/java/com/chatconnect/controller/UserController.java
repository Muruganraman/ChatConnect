package com.chatconnect.controller;

import com.chatconnect.dto.ApiResponse;
import com.chatconnect.dto.user.FcmTokenRequest;
import com.chatconnect.dto.user.MobileOtpRequest;
import com.chatconnect.dto.user.MobileVerifyRequest;
import com.chatconnect.dto.user.UpdateProfileRequest;
import com.chatconnect.dto.user.UserResponse;
import com.chatconnect.security.SecurityUtils;
import com.chatconnect.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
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
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<UserResponse>> getMe() {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(ApiResponse.ok(userService.getMe(currentUserId)));
    }

    @PostMapping("/me/mobile/request-otp")
    public ResponseEntity<ApiResponse<Void>> requestMobileOtp(@Valid @RequestBody MobileOtpRequest request) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        String msg = userService.requestMobileUpdateOtp(currentUserId, request.newMobileNumber());
        return ResponseEntity.ok(ApiResponse.okMessage(msg));
    }

    @PostMapping("/me/mobile/verify")
    public ResponseEntity<ApiResponse<UserResponse>> verifyMobileOtp(@Valid @RequestBody MobileVerifyRequest request) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        UserResponse updated = userService.verifyAndUpdateMobile(currentUserId, request.newMobileNumber(), request.otp());
        return ResponseEntity.ok(ApiResponse.ok("Mobile number updated successfully.", updated));
    }

    @PutMapping("/me/profile")
    public ResponseEntity<ApiResponse<UserResponse>> updateProfile(@Valid @RequestBody UpdateProfileRequest request) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        UserResponse updated = userService.updateProfile(currentUserId, request.avatarUrl(), request.bio());
        return ResponseEntity.ok(ApiResponse.ok("Profile updated.", updated));
    }

    @DeleteMapping("/me")
    public ResponseEntity<ApiResponse<Void>> deleteAccount() {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        userService.deleteAccount(currentUserId);
        return ResponseEntity.ok(ApiResponse.okMessage("Account permanently deleted."));
    }

    @PostMapping("/me/fcm-token")
    public ResponseEntity<ApiResponse<Void>> registerFcmToken(@Valid @RequestBody FcmTokenRequest request) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        userService.updateFcmToken(currentUserId, request.fcmToken());
        return ResponseEntity.ok(ApiResponse.okMessage("Notification token updated."));
    }

    @GetMapping("/search")
    public ResponseEntity<ApiResponse<List<UserResponse>>> searchUsers(@RequestParam("query") String query) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(ApiResponse.ok(userService.searchUsers(query, currentUserId)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<UserResponse>> getUserById(@PathVariable("id") Long id) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(ApiResponse.ok(userService.getUserById(id, currentUserId)));
    }
}
