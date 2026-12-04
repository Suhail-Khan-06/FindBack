package com.findback.matching;

import org.springframework.data.jpa.repository.JpaRepository;

public interface MatchSuggestionRepository extends JpaRepository<MatchSuggestion, Long> {

    boolean existsByLostReportIdAndFoundReportId(Long lostReportId, Long foundReportId);
}
