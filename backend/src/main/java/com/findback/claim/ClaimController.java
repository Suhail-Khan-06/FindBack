package com.findback.claim;

import com.findback.auth.UserPrincipal;
import com.findback.claim.ClaimDtos.ClaimDetail;
import com.findback.claim.ClaimDtos.ClaimSummary;
import com.findback.claim.ClaimDtos.ConversationDto;
import com.findback.claim.ClaimDtos.Decision;
import com.findback.claim.ClaimDtos.MessageDto;
import com.findback.claim.ClaimDtos.NewMessage;
import com.findback.claim.ClaimDtos.SubmitClaim;
import com.findback.common.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@Tag(name = "Claims & conversations")
public class ClaimController {

    private final ClaimService claimService;
    private final ConversationService conversationService;

    public ClaimController(ClaimService claimService, ConversationService conversationService) {
        this.claimService = claimService;
        this.conversationService = conversationService;
    }

    @PostMapping("/api/reports/{reportId}/claims")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Claim a found item by answering the finder's private verification question")
    public ClaimDetail submit(@PathVariable Long reportId, @Valid @RequestBody SubmitClaim request,
            @AuthenticationPrincipal UserPrincipal user) {
        return claimService.submit(reportId, request, user);
    }

    @GetMapping("/api/reports/{reportId}/claims")
    @Operation(summary = "Claims on one of your found items (finder or moderator only)")
    public List<ClaimSummary> forReport(@PathVariable Long reportId, @AuthenticationPrincipal UserPrincipal user) {
        return claimService.forReport(reportId, user);
    }

    @GetMapping("/api/me/claims")
    public PageResponse<ClaimSummary> mine(@AuthenticationPrincipal UserPrincipal user,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return claimService.mine(user, page, size);
    }

    @GetMapping("/api/claims/{id}")
    @Operation(summary = "Claim details (claimant, finder or moderator only)")
    public ClaimDetail get(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal user) {
        return claimService.get(id, user);
    }

    @PostMapping("/api/claims/{id}/approve")
    @Operation(summary = "Approve a pending claim (finder only; at most one approval per item)")
    public ClaimDetail approve(@PathVariable Long id, @Valid @RequestBody(required = false) Decision decision,
            @AuthenticationPrincipal UserPrincipal user) {
        return claimService.approve(id, decision == null ? null : decision.note(), user);
    }

    @PostMapping("/api/claims/{id}/reject")
    public ClaimDetail reject(@PathVariable Long id, @Valid @RequestBody(required = false) Decision decision,
            @AuthenticationPrincipal UserPrincipal user) {
        return claimService.reject(id, decision == null ? null : decision.note(), user);
    }

    @PostMapping("/api/claims/{id}/withdraw")
    public ClaimDetail withdraw(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal user) {
        return claimService.withdraw(id, user);
    }

    @PostMapping("/api/claims/{id}/confirm-handover")
    @Operation(summary = "Confirm the item changed hands; RETURNED once both parties confirm")
    public ClaimDetail confirmHandover(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal user) {
        return claimService.confirmHandover(id, user);
    }

    @GetMapping("/api/claims/{id}/messages")
    public List<MessageDto> messages(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal user) {
        return conversationService.thread(id, user);
    }

    @PostMapping("/api/claims/{id}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageDto send(@PathVariable Long id, @Valid @RequestBody NewMessage message,
            @AuthenticationPrincipal UserPrincipal user) {
        return conversationService.send(id, message.body(), user);
    }

    @GetMapping("/api/conversations")
    @Operation(summary = "Your claim conversations, most recent activity first")
    public PageResponse<ConversationDto> inbox(@AuthenticationPrincipal UserPrincipal user,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return conversationService.inbox(user, page, size);
    }
}
