MERGE INTO teams KEY(id) VALUES (1, 'Engineering'), (2, 'Design');
MERGE INTO memberships KEY(team_id, username) VALUES
    (1, 'alice'), (1, 'bob'), (2, 'bob'), (2, 'carol');
