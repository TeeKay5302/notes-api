package com.example.notes;

import java.nio.file.Path;
import java.sql.DriverManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NoteStorageTests {
    @Test
    void fileDatabaseDoesNotDelayCommittedWrites(@TempDir Path dir) throws Exception {
        // Use the application's H2 options, but never open the developer's notes.
        var config = PropertiesLoaderUtils.loadProperties(new ClassPathResource("application.properties"));
        String url = config.getProperty("spring.datasource.url");
        assertTrue(url.startsWith("jdbc:h2:file:./data/notes"));
        String temporaryUrl = url.replace("./data/notes", dir.resolve("notes").toString());

        try (var connection = DriverManager.getConnection(temporaryUrl);
             var statement = connection.createStatement();
             var settings = statement.executeQuery("""
                     SELECT MAX(CAST(SETTING_VALUE AS INTEGER))
                     FROM INFORMATION_SCHEMA.SETTINGS WHERE SETTING_NAME = 'WRITE_DELAY'
                     """)) {
            assertTrue(settings.next());
            assertEquals(0, settings.getObject(1, Integer.class));
        }
    }
}
