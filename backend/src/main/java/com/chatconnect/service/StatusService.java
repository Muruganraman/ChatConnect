package com.chatconnect.service;

import com.chatconnect.dto.status.CreateStatusRequest;
import com.chatconnect.dto.status.StatusResponse;
import com.chatconnect.dto.ws.WsEventType;
import com.chatconnect.dto.ws.WsOutboundEvent;
import com.chatconnect.entity.MessageType;
import com.chatconnect.entity.Status;
import com.chatconnect.entity.StatusView;
import com.chatconnect.entity.User;
import com.chatconnect.exception.BadRequestException;
import com.chatconnect.exception.ForbiddenException;
import com.chatconnect.exception.ResourceNotFoundException;
import com.chatconnect.repository.BlockedUserRepository;
import com.chatconnect.repository.ConversationParticipantRepository;
import com.chatconnect.repository.StatusRepository;
import com.chatconnect.repository.StatusViewRepository;
import com.chatconnect.repository.UserRepository;
import com.chatconnect.websocket.WebSocketEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Private 24-hour Status service.
 * Statuses are strictly visible ONLY to yourself and your non-blocked 1-to-1 conversation peers.
 */
@Service
public class StatusService {

    private final StatusRepository statusRepository;
    private final StatusViewRepository statusViewRepository;
    private final ConversationParticipantRepository participantRepository;
    private final BlockedUserRepository blockedUserRepository;
    private final UserRepository userRepository;
    private final WebSocketEventPublisher eventPublisher;

    public StatusService(StatusRepository statusRepository,
                         StatusViewRepository statusViewRepository,
                         ConversationParticipantRepository participantRepository,
                         BlockedUserRepository blockedUserRepository,
                         UserRepository userRepository,
                         WebSocketEventPublisher eventPublisher) {
        this.statusRepository = statusRepository;
        this.statusViewRepository = statusViewRepository;
        this.participantRepository = participantRepository;
        this.blockedUserRepository = blockedUserRepository;
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public StatusResponse createStatus(Long currentUserId, CreateStatusRequest request) {
        MessageType type = request.statusType() == null ? MessageType.TEXT : request.statusType();
        String caption = request.caption() == null ? null : request.caption().trim();
        String mediaUrl = request.mediaUrl() == null ? null : request.mediaUrl().trim();
        String mediaPublicId = request.mediaPublicId() == null ? null : request.mediaPublicId().trim();
        String bgColor = (request.backgroundColor() == null || request.backgroundColor().isBlank())
                ? "#1D4ED8"
                : request.backgroundColor().trim();

        if (type == MessageType.TEXT) {
            if (caption == null || caption.isEmpty()) {
                throw new BadRequestException("EMPTY_STATUS", "Please enter text for your status.");
            }
            mediaUrl = null;
            mediaPublicId = null;
        } else {
            if (mediaUrl == null || !mediaUrl.startsWith("https://")) {
                throw new BadRequestException("INVALID_MEDIA_URL", "A valid HTTPS media URL is required.");
            }
        }

        User user = userRepository.findById(currentUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        Status status = statusRepository.save(new Status(user, type, caption, mediaUrl, mediaPublicId, bgColor));
        StatusResponse response = new StatusResponse(
                status.getId(),
                user.getId(),
                user.getUsername(),
                status.getStatusType(),
                status.getCaption(),
                status.getMediaUrl(),
                status.getBackgroundColor(),
                true,
                0L,
                status.getCreatedAt(),
                status.getExpiresAt()
        );

        // Notify only non-blocked 1-to-1 conversation peers
        List<Long> peers = participantRepository.findAllPeerUserIds(currentUserId).stream()
                .filter(peerId -> !blockedUserRepository.isBlockedEitherWay(currentUserId, peerId))
                .toList();
        eventPublisher.sendToUsers(peers, WsOutboundEvent.of(WsEventType.STATUS_UPDATE, response));
        return response;
    }

    @Transactional(readOnly = true)
    public List<StatusResponse> listVisibleStatuses(Long currentUserId) {
        List<Long> allowedUserIds = new ArrayList<>();
        allowedUserIds.add(currentUserId);
        for (Long peerId : participantRepository.findAllPeerUserIds(currentUserId)) {
            if (!blockedUserRepository.isBlockedEitherWay(currentUserId, peerId)) {
                allowedUserIds.add(peerId);
            }
        }

        List<Status> active = statusRepository.findActiveByUserIds(allowedUserIds, Instant.now());
        if (active.isEmpty()) {
            return List.of();
        }

        List<Long> statusIds = active.stream().map(Status::getId).toList();
        List<StatusView> allViews = statusViewRepository.findByStatusIdIn(statusIds);
        Map<Long, Long> countByStatus = new HashMap<>();
        Set<Long> viewedByMeSet = new HashSet<>();
        for (StatusView view : allViews) {
            Long sid = view.getStatus().getId();
            countByStatus.merge(sid, 1L, Long::sum);
            if (view.getViewer().getId().equals(currentUserId)) {
                viewedByMeSet.add(sid);
            }
        }

        return active.stream()
                .map(s -> new StatusResponse(
                        s.getId(),
                        s.getUser().getId(),
                        s.getUser().getUsername(),
                        s.getStatusType(),
                        s.getCaption(),
                        s.getMediaUrl(),
                        s.getBackgroundColor(),
                        s.getUser().getId().equals(currentUserId) || viewedByMeSet.contains(s.getId()),
                        countByStatus.getOrDefault(s.getId(), 0L),
                        s.getCreatedAt(),
                        s.getExpiresAt()
                ))
                .toList();
    }

    @Transactional
    public void markViewed(Long statusId, Long viewerId) {
        Status status = statusRepository.findByIdWithUser(statusId)
                .orElseThrow(() -> new ResourceNotFoundException("Status not found."));
        Long ownerId = status.getUser().getId();
        if (ownerId.equals(viewerId)) {
            return;
        }
        boolean isPeer = participantRepository.findAllPeerUserIds(viewerId).contains(ownerId);
        if (!isPeer || blockedUserRepository.isBlockedEitherWay(viewerId, ownerId)) {
            throw new ForbiddenException("NOT_AUTHORIZED", "You cannot view this private status.");
        }
        if (!statusViewRepository.existsByStatusIdAndViewerId(statusId, viewerId)) {
            User viewer = userRepository.findById(viewerId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found."));
            statusViewRepository.save(new StatusView(status, viewer));
        }
    }

    @Transactional
    public void deleteOwnStatus(Long statusId, Long currentUserId) {
        Status status = statusRepository.findByIdWithUser(statusId)
                .orElseThrow(() -> new ResourceNotFoundException("Status not found."));
        if (!status.getUser().getId().equals(currentUserId)) {
            throw new ForbiddenException("NOT_STATUS_OWNER", "You can only delete your own status.");
        }
        statusViewRepository.deleteByStatusId(statusId);
        statusRepository.delete(status);
    }
}
