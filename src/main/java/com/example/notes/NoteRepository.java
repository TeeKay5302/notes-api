package com.example.notes;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface NoteRepository extends JpaRepository<Note, Long> {
    Optional<Note> findByTeamIdAndId(long teamId, long id);

    List<Note> findByTeamIdOrderByUpdatedAtDescIdDesc(long teamId, Pageable page);
}
