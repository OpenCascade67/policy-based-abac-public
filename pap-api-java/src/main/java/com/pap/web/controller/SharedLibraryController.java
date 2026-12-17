package com.pap.web.controller;

import com.abac.xacml.model.SharedComponentKind;
import com.pap.common.exception.ValidationException;
import com.pap.json.EnumNames;
import com.pap.service.SharedLibraryService;
import com.pap.web.dto.sharedlibrary.SharedComponentDto;
import com.pap.web.dto.sharedlibrary.SharedComponentRequest;
import com.pap.web.dto.sharedlibrary.SharedRuleDto;
import com.pap.web.dto.sharedlibrary.SharedRuleRequest;
import com.pap.web.dto.sharedlibrary.SharedTargetDto;
import com.pap.web.dto.sharedlibrary.SharedTargetRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The Shared Library: rules, targets and components (attributes, values, matches, condition groups). */
@Tag(name = "Shared Library")
@RestController
public class SharedLibraryController {

    private final SharedLibraryService library;

    public SharedLibraryController(SharedLibraryService library) {
        this.library = library;
    }

    // ── Rules ───────────────────────────────────────────────────────────────────────────────────

    @GetMapping("/api/shared-rules")
    public List<SharedRuleDto> listRules() {
        return library.listRules();
    }

    @GetMapping("/api/shared-rules/{id}")
    public SharedRuleDto getRule(@PathVariable UUID id) {
        return library.getRule(id);
    }

    @PostMapping("/api/shared-rules")
    public ResponseEntity<SharedRuleDto> createRule(@RequestBody SharedRuleRequest request) {
        SharedRuleDto created = library.createRule(request);
        return ResponseEntity.created(Locations.ofCreated(created.id())).body(created);
    }

    @PutMapping("/api/shared-rules/{id}")
    public SharedRuleDto updateRule(@PathVariable UUID id, @RequestBody SharedRuleRequest request) {
        return library.updateRule(id, request);
    }

    @DeleteMapping("/api/shared-rules/{id}")
    public ResponseEntity<Void> deleteRule(@PathVariable UUID id) {
        library.deleteRule(id);
        return ResponseEntity.noContent().build();
    }

    // ── Targets ─────────────────────────────────────────────────────────────────────────────────

    @GetMapping("/api/shared-targets")
    public List<SharedTargetDto> listTargets() {
        return library.listTargets();
    }

    @GetMapping("/api/shared-targets/{id}")
    public SharedTargetDto getTarget(@PathVariable UUID id) {
        return library.getTarget(id);
    }

    @PostMapping("/api/shared-targets")
    public ResponseEntity<SharedTargetDto> createTarget(@RequestBody SharedTargetRequest request) {
        SharedTargetDto created = library.createTarget(request);
        return ResponseEntity.created(Locations.ofCreated(created.id())).body(created);
    }

    @PutMapping("/api/shared-targets/{id}")
    public SharedTargetDto updateTarget(@PathVariable UUID id, @RequestBody SharedTargetRequest request) {
        return library.updateTarget(id, request);
    }

    @DeleteMapping("/api/shared-targets/{id}")
    public ResponseEntity<Void> deleteTarget(@PathVariable UUID id) {
        library.deleteTarget(id);
        return ResponseEntity.noContent().build();
    }

    // ── Components ──────────────────────────────────────────────────────────────────────────────

    @Operation(summary = "List components", description = "kind: Attribute, Value, Match or ConditionGroup; all kinds when left out")
    @GetMapping("/api/shared-components")
    public List<SharedComponentDto> listComponents(@RequestParam(required = false) String kind) {
        SharedComponentKind parsed = kind == null || kind.isBlank() ? null : EnumNames.parse(SharedComponentKind.class, kind.replace("_", ""));
        if (kind != null && !kind.isBlank() && parsed == null) {
            throw new ValidationException(Map.of("kind", List.of("The value '%s' is not valid for kind.".formatted(kind))));
        }
        return library.listComponents(parsed);
    }

    @GetMapping("/api/shared-components/{id}")
    public SharedComponentDto getComponent(@PathVariable UUID id) {
        return library.getComponent(id);
    }

    @PostMapping("/api/shared-components")
    public ResponseEntity<SharedComponentDto> createComponent(@RequestBody SharedComponentRequest request) {
        SharedComponentDto created = library.createComponent(request);
        return ResponseEntity.created(Locations.ofCreated(created.id())).body(created);
    }

    @Operation(summary = "Change a component", description = "The stored kind is kept; the request's kind is ignored.")
    @PutMapping("/api/shared-components/{id}")
    public SharedComponentDto updateComponent(@PathVariable UUID id, @RequestBody SharedComponentRequest request) {
        return library.updateComponent(id, request);
    }

    @Operation(summary = "Delete a component", description = "Refused (409) while another component uses it.")
    @DeleteMapping("/api/shared-components/{id}")
    public ResponseEntity<Void> deleteComponent(@PathVariable UUID id) {
        library.deleteComponent(id);
        return ResponseEntity.noContent().build();
    }
}
