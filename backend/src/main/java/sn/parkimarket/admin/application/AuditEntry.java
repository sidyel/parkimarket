package sn.parkimarket.admin.application;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record AuditEntry(String action, UUID actorId, Instant at, Map<String, Object> after) {}
