package com.findback.audit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Records audit events inside the caller's transaction, so an event exists only if the action committed. */
@Service
public class AuditService {

    private final AuditEventRepository events;

    public AuditService(AuditEventRepository events) {
        this.events = events;
    }

    @Transactional
    public void record(Long actorId, String action, String targetType, Long targetId, String details) {
        events.save(new AuditEvent(actorId, action, targetType, targetId, details));
    }
}
