package com.findback.claim;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClaimRepository extends JpaRepository<Claim, Long> {

    @EntityGraph(attributePaths = {"report", "report.owner", "claimant", "lostReport"})
    @Query("select c from Claim c where c.id = :id")
    Optional<Claim> findDetailedById(@Param("id") Long id);

    @Query("select c.report.id from Claim c where c.id = :id")
    Optional<Long> findReportIdById(@Param("id") Long id);

    @EntityGraph(attributePaths = {"report", "claimant"})
    List<Claim> findByReportIdOrderByCreatedAtAsc(Long reportId);

    @EntityGraph(attributePaths = {"report", "report.owner"})
    Page<Claim> findByClaimantId(Long claimantId, Pageable pageable);

    List<Claim> findByReportIdAndStatus(Long reportId, ClaimStatus status);

    boolean existsByReportIdAndStatus(Long reportId, ClaimStatus status);

    boolean existsByReportIdAndClaimantIdAndStatusIn(Long reportId, Long claimantId, Collection<ClaimStatus> statuses);

    long countByClaimantIdAndCreatedAtAfter(Long claimantId, Instant after);

    long countByStatus(ClaimStatus status);

    @Query("select count(c) from Claim c where c.report.owner.id = :ownerId and c.status = :status")
    long countForFinder(@Param("ownerId") Long ownerId, @Param("status") ClaimStatus status);

    long countByClaimantIdAndStatus(Long claimantId, ClaimStatus status);

    /** Every claim the user takes part in, as claimant or as finder (the conversations inbox). */
    @EntityGraph(attributePaths = {"report", "report.owner", "claimant"})
    @Query("""
            select c from Claim c
            where c.claimant.id = :userId or c.report.owner.id = :userId
            order by c.updatedAt desc, c.id desc
            """)
    Page<Claim> findInvolving(@Param("userId") Long userId, Pageable pageable);

    @EntityGraph(attributePaths = {"report", "report.owner", "claimant", "lostReport"})
    @Query("""
            select c from Claim c
            where c.completedAt is not null and (c.claimant.id = :userId or c.report.owner.id = :userId)
            order by c.completedAt desc
            """)
    List<Claim> findCompletedInvolving(@Param("userId") Long userId);

    @EntityGraph(attributePaths = {"report", "report.owner", "claimant"})
    Page<Claim> findByStatus(ClaimStatus status, Pageable pageable);

    long countByCompletedAtIsNotNull();
}
