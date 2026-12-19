package com.example.notes;

import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
class NoteService {
    private final NoteRepository notes;
    private final Teams teams;

    NoteService(NoteRepository notes, Teams teams) {
        this.notes = notes;
        this.teams = teams;
    }

    private void requireMember(String user, long teamId) {
        if (!teams.includes(teamId, user)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Team not found");
        }
    }

    private Note find(String user, long teamId, long id) {
        requireMember(user, teamId);
        return notes.findByTeamIdAndId(teamId, id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Note not found"));
    }

    List<Note.View> list(String user, long teamId, int page, int size) {
        requireMember(user, teamId);
        return notes.findByTeamIdOrderByUpdatedAtDescIdDesc(teamId, PageRequest.of(page, size))
                .stream().map(Note::view).toList();
    }

    Note.View get(String user, long teamId, long id) {
        return find(user, teamId, id).view();
    }

    @Transactional
    Note.View create(String user, long teamId, String title, String content) {
        requireMember(user, teamId);
        return notes.save(new Note(teamId, user, title, content)).view();
    }

    private Note current(String user, long teamId, long id, long version) {
        Note note = find(user, teamId, id);
        if (note.version() != version) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Note changed. Reload before retrying.");
        }
        return note;
    }

    @Transactional
    Note.View update(String user, long teamId, long id, long version, String title, String content) {
        Note note = current(user, teamId, id, version);
        note.edit(title, content);
        notes.flush(); // Return the version assigned by JPA during the update.
        return note.view();
    }

    @Transactional
    void delete(String user, long teamId, long id, long version) {
        notes.delete(current(user, teamId, id, version));
        notes.flush();
    }
}
