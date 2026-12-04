package com.findback.moderation;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReportFlagRepository extends JpaRepository<ReportFlag, Long> {

    @EntityGraph(attributePaths = {"report", "report.owner", "reporter"})
    Page<ReportFlag> findByStatus(FlagStatus status, Pageable pageable);

    List<ReportFlag> findByReportIdAndStatus(Long reportId, FlagStatus status);

    boolean existsByReportIdAndReporterIdAndStatus(Long reportId, Long reporterId, FlagStatus status);

    long countByStatus(FlagStatus status);
}
