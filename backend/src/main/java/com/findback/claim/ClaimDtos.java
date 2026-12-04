package com.findback.claim;

import com.findback.report.ReportDtos.ReportSummary;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

public final class ClaimDtos {

    private ClaimDtos() {}

    public enum ViewerRole {
        FINDER,
        CLAIMANT,
        MODERATOR
    }

    public record SubmitClaim(
            @NotBlank(message = "Answer the verification question")
            @Size(min = 2, max = 500, message = "Answer must be 2–500 characters") String verificationAnswer,
            @Size(max = 1000, message = "Details must be at most 1000 characters") String supportingDetails,
            Long lostReportId) {}

    public record Decision(@Size(max = 300, message = "Note must be at most 300 characters") String note) {}

    public record NewMessage(@NotBlank(message = "Write a message")
            @Size(max = 1000, message = "Messages must be at most 1000 characters") String body) {}

    public record Handover(boolean finderConfirmed, boolean claimantConfirmed, Instant completedAt) {}

    public record Actions(boolean canApprove, boolean canReject, boolean canWithdraw, boolean canConfirmHandover,
            boolean canMessage) {}

    public record CollectionPoint(String code, String name) {}

    public record ClaimSummary(Long id, ClaimStatus status, ReportSummary item, String claimantName,
            String finderName, ViewerRole viewerRole, boolean handoverComplete, Instant createdAt,
            Instant updatedAt) {}

    /** Full claim, only ever returned to the claimant, the finder or a moderator. */
    public record ClaimDetail(Long id, ClaimStatus status, ReportSummary item, String verificationQuestion,
            String verificationAnswer, String supportingDetails, ReportSummary lostReport, String claimantName,
            String finderName, String decisionNote, Instant decidedAt, Handover handover, ViewerRole viewerRole,
            Actions actions, List<CollectionPoint> collectionPoints, Instant createdAt) {}

    public record MessageDto(Long id, String senderName, boolean mine, String body, Instant createdAt) {}

    public record ConversationDto(Long claimId, ClaimStatus status, Long itemId, String itemTitle,
            String otherPartyName, ViewerRole viewerRole, String lastMessage, Instant lastActivityAt,
            boolean handoverComplete) {}
}
