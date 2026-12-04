package com.findback.claim;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClaimMessageRepository extends JpaRepository<ClaimMessage, Long> {

    @EntityGraph(attributePaths = "sender")
    List<ClaimMessage> findByClaimIdOrderByCreatedAtAscIdAsc(Long claimId);

    long countByClaimId(Long claimId);

    /** Latest message per claim, for inbox previews (PostgreSQL DISTINCT ON). */
    @Query(value = """
            SELECT DISTINCT ON (claim_id) * FROM claim_messages
            WHERE claim_id IN (:claimIds)
            ORDER BY claim_id, created_at DESC, id DESC
            """, nativeQuery = true)
    List<ClaimMessage> findLatestForClaims(@Param("claimIds") Collection<Long> claimIds);
}
