package com.findback.report;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReportRepository extends JpaRepository<Report, Long> {

    @EntityGraph(attributePaths = "owner")
    @Query("select r from Report r where r.id = :id")
    Optional<Report> findWithOwnerById(@Param("id") Long id);

    /** Row lock (SELECT ... FOR UPDATE) used to serialise claim approval and handover on one item. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Report r where r.id = :id")
    Optional<Report> findByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = "owner")
    @Query("select r from Report r where r.id in :ids")
    List<Report> findAllWithOwnerByIdIn(@Param("ids") Collection<Long> ids);

    @EntityGraph(attributePaths = "owner")
    Page<Report> findByOwnerIdAndStatusIn(Long ownerId, Collection<ReportStatus> statuses, Pageable pageable);

    List<Report> findByOwnerIdAndStatus(Long ownerId, ReportStatus status);

    @EntityGraph(attributePaths = "owner")
    Page<Report> findByStatusIn(Collection<ReportStatus> statuses, Pageable pageable);

    long countByOwnerIdAndTypeAndStatus(Long ownerId, ReportType type, ReportStatus status);

    long countByStatus(ReportStatus status);

    long countByTypeAndStatusIn(ReportType type, Collection<ReportStatus> statuses);

    /**
     * Candidate filter for the matching engine, evaluated in PostgreSQL: opposite type, compatible
     * category, ACTIVE, a different owner, and an occurrence time inside the plausible window.
     */
    @EntityGraph(attributePaths = "owner")
    @Query("""
            select r from Report r
            where r.type = :type
              and r.status = com.findback.report.ReportStatus.ACTIVE
              and r.category in :categories
              and r.owner.id <> :excludeOwnerId
              and r.occurredAt between :from and :to
            """)
    List<Report> findMatchCandidates(@Param("type") ReportType type,
            @Param("categories") Collection<Category> categories, @Param("excludeOwnerId") Long excludeOwnerId,
            @Param("from") Instant from, @Param("to") Instant to);
}
