package com.example.notes;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "notes")
class Note {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private long teamId;
    private String author;
    private String title;
    private String content;
    private Instant createdAt;
    private Instant updatedAt;
    @Version
    private long version;

    protected Note() {}

    Note(long teamId, String author, String title, String content) {
        this.teamId = teamId;
        this.author = author;
        edit(title, content);
        createdAt = updatedAt;
    }

    void edit(String title, String content) {
        this.title = title.strip();
        this.content = content;
        updatedAt = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
    }

    record View(long id, long teamId, String author, String title, String content,
                Instant createdAt, Instant updatedAt, long version) {}

    View view() {
        return new View(id, teamId, author, title, content, createdAt, updatedAt, version);
    }

    long version() {
        return version;
    }
}
