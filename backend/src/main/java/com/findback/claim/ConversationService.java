package com.findback.claim;

import com.findback.auth.UserPrincipal;
import com.findback.claim.ClaimDtos.ConversationDto;
import com.findback.claim.ClaimDtos.MessageDto;
import com.findback.claim.ClaimDtos.ViewerRole;
import com.findback.common.ApiException;
import com.findback.common.PageResponse;
import com.findback.notification.NotificationService;
import com.findback.notification.NotificationType;
import com.findback.user.UserRepository;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Private message threads attached to claims. Only the claimant, the finder and moderators can read them. */
@Service
public class ConversationService {

    private final ClaimService claimService;
    private final ClaimRepository claims;
    private final ClaimMessageRepository messages;
    private final UserRepository users;
    private final NotificationService notifications;

    public ConversationService(ClaimService claimService, ClaimRepository claims, ClaimMessageRepository messages,
            UserRepository users, NotificationService notifications) {
        this.claimService = claimService;
        this.claims = claims;
        this.messages = messages;
        this.users = users;
        this.notifications = notifications;
    }

    @Transactional(readOnly = true)
    public List<MessageDto> thread(Long claimId, UserPrincipal viewer) {
        claimService.loadForParticipant(claimId, viewer);
        return messages.findByClaimIdOrderByCreatedAtAscIdAsc(claimId).stream()
                .map(m -> toDto(m, viewer)).toList();
    }

    @Transactional
    public MessageDto send(Long claimId, String body, UserPrincipal sender) {
        Claim claim = claimService.loadForParticipant(claimId, sender);
        ViewerRole role = ClaimService.role(claim, sender);
        if (role == ViewerRole.MODERATOR) {
            throw ApiException.forbidden("Moderators can read but not post in claim conversations");
        }
        if (!claim.isOpen()) {
            throw ApiException.conflict("CONVERSATION_CLOSED", "This conversation is closed");
        }
        ClaimMessage message = messages.save(new ClaimMessage(claimId, users.getReferenceById(sender.id()), body.strip()));
        Long recipient = role == ViewerRole.FINDER ? claim.getClaimant().getId() : claim.getReport().getOwner().getId();
        notifications.notify(recipient, NotificationType.NEW_MESSAGE,
                "New message about " + claim.getReport().getTitle(),
                preview(body.strip()), "/claims/" + claimId);
        return new MessageDto(message.getId(), sender.displayName(), true, message.getBody(), message.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public PageResponse<ConversationDto> inbox(UserPrincipal viewer, int page, int size) {
        Page<Claim> involving = claims.findInvolving(viewer.id(), PageRequest.of(page, size));
        Map<Long, ClaimMessage> latest = involving.isEmpty() ? Map.of()
                : messages.findLatestForClaims(involving.getContent().stream().map(Claim::getId).toList()).stream()
                        .collect(Collectors.toMap(ClaimMessage::getClaimId, Function.identity()));
        return PageResponse.of(involving, c -> {
            ViewerRole role = ClaimService.role(c, viewer);
            ClaimMessage last = latest.get(c.getId());
            String other = role == ViewerRole.FINDER ? c.getClaimant().publicName() : c.getReport().getOwner().publicName();
            return new ConversationDto(c.getId(), c.getStatus(), c.getReport().getId(), c.getReport().getTitle(), other,
                    role, last == null ? null : preview(last.getBody()),
                    last == null ? c.getUpdatedAt() : max(last.getCreatedAt(), c.getUpdatedAt()),
                    c.getCompletedAt() != null);
        });
    }

    private static MessageDto toDto(ClaimMessage m, UserPrincipal viewer) {
        boolean mine = m.getSender().getId().equals(viewer.id());
        return new MessageDto(m.getId(), m.getSender().publicName(), mine, m.getBody(), m.getCreatedAt());
    }

    private static java.time.Instant max(java.time.Instant a, java.time.Instant b) {
        return a.isAfter(b) ? a : b;
    }

    private static String preview(String body) {
        return body.length() <= 120 ? body : body.substring(0, 117) + "…";
    }
}
