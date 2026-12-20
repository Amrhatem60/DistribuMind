package com.distribumind.modules.assistant;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/assistant/conversations")
@PreAuthorize("hasAnyRole('ADMIN','MANAGER','SUPER_ADMIN','WAREHOUSE','PURCHASING','FINANCE')")
public class AssistantController {
    private final AssistantService assistant;
    public AssistantController(AssistantService assistant) { this.assistant = assistant; }

    @GetMapping
    public List<AssistantService.Conversation> list() { return assistant.list(); }
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AssistantService.Conversation create() { return assistant.create(); }
    @GetMapping("/{id}")
    public AssistantService.History history(@PathVariable UUID id) { return assistant.history(id); }
    @PatchMapping("/{id}")
    public AssistantService.Conversation rename(@PathVariable UUID id, @Valid @RequestBody Title input) {
        return assistant.rename(id, input.title());
    }
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) { assistant.delete(id); }
    @PostMapping("/{id}/messages")
    public AssistantService.SendResult send(@PathVariable UUID id, @Valid @RequestBody Question input) {
        return assistant.send(id, input.requestId() == null ? UUID.randomUUID() : input.requestId(), input.text().strip());
    }

    @PostMapping("/{id}/messages/{requestId}/retry")
    public AssistantService.SendResult retry(@PathVariable UUID id, @PathVariable UUID requestId) {
        return assistant.retry(id, requestId);
    }

    public record Title(@NotBlank @Size(max=100) String title) {}
    public record Question(@NotBlank @Size(max=1000) String text, UUID requestId) {
        @com.fasterxml.jackson.annotation.JsonAnySetter
        public void rejectUnknown(String field, Object ignored) {
            throw new IllegalArgumentException("Unknown assistant message field.");
        }
    }
}
