package com.workflow_automation.audit_service.controller;

import com.workflow_automation.audit_service.dto.AuditLogRequest;
import com.workflow_automation.audit_service.entity.AuditLog;
import com.workflow_automation.audit_service.service.AuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

@RestController
@RequestMapping("/api/audit")
@RequiredArgsConstructor
public class AuditController {

    private final AuditService auditService;

    @Value("${internal.service.secret:${INTERNAL_SERVICE_SECRET:}}")
    private String internalSecret;

    @PostMapping
    public ResponseEntity<AuditLog> record(
            @RequestBody AuditLogRequest request,
            @RequestHeader(value = "X-Internal-Secret", required = false) String providedSecret
    ) {
        if (internalSecret != null && !internalSecret.isBlank()) {
            if (providedSecret == null || !MessageDigest.isEqual(
                    internalSecret.getBytes(StandardCharsets.UTF_8),
                    providedSecret.getBytes(StandardCharsets.UTF_8)
            )) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Forbidden internal endpoint");
            }
        }
        return ResponseEntity.ok(auditService.record(request));
    }

    @GetMapping("/organization/{organizationId}")
    public ResponseEntity<List<AuditLog>> byOrganization(
            @PathVariable Long organizationId,
            @RequestHeader(value = "X-Organization-Id", required = false) Long currentOrganizationId,
            @RequestHeader(value = "X-Role", required = false) String role
    ) {
        if (currentOrganizationId == null || !organizationId.equals(currentOrganizationId)
                || role == null || !"ADMIN".equalsIgnoreCase(role.trim())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied to organization audit logs");
        }
        return ResponseEntity.ok(auditService.findByOrganization(organizationId));
    }
}
