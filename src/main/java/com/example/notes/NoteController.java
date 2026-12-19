package com.example.notes;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.net.URI;
import java.security.Principal;
import java.util.List;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/teams")
class NoteController {
    private final Teams teams;
    private final NoteService notes;

    NoteController(Teams teams, NoteService notes) {
        this.teams = teams;
        this.notes = notes;
    }

    record Create(@NotBlank @Size(max = 200) String title,
                  @NotNull @Size(max = 20000) String content) {}

    record Update(@NotBlank @Size(max = 200) String title,
                  @NotNull @Size(max = 20000) String content,
                  @NotNull @PositiveOrZero Long version) {}

    @GetMapping
    List<Teams.Team> teams(Principal user) {
        return teams.forUser(user.getName());
    }

    @GetMapping("/{teamId}/notes")
    List<Note.View> list(Principal user, @PathVariable long teamId,
                         @RequestParam(defaultValue = "0") @Min(0) @Max(1000000) int page,
                         @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return notes.list(user.getName(), teamId, page, size);
    }

    @PostMapping("/{teamId}/notes")
    ResponseEntity<Note.View> create(Principal user, @PathVariable long teamId,
                                     @Valid @RequestBody Create body) {
        var note = notes.create(user.getName(), teamId, body.title(), body.content());
        return ResponseEntity.created(URI.create("/teams/" + teamId + "/notes/" + note.id())).body(note);
    }

    @GetMapping("/{teamId}/notes/{id}")
    Note.View get(Principal user, @PathVariable long teamId, @PathVariable long id) {
        return notes.get(user.getName(), teamId, id);
    }

    @PutMapping("/{teamId}/notes/{id}")
    Note.View update(Principal user, @PathVariable long teamId, @PathVariable long id,
                     @Valid @RequestBody Update body) {
        return notes.update(user.getName(), teamId, id, body.version(), body.title(), body.content());
    }

    @DeleteMapping("/{teamId}/notes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(Principal user, @PathVariable long teamId, @PathVariable long id,
                @RequestParam @PositiveOrZero long version) {
        notes.delete(user.getName(), teamId, id, version);
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ProblemDetail conflict() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "Note changed. Reload before retrying.");
    }
}
