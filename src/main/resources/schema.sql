CREATE TABLE IF NOT EXISTS teams (
    id BIGINT PRIMARY KEY,
    name VARCHAR(80) NOT NULL
);

CREATE TABLE IF NOT EXISTS memberships (
    team_id BIGINT REFERENCES teams(id),
    username VARCHAR(80) NOT NULL,
    PRIMARY KEY (team_id, username)
);

CREATE TABLE IF NOT EXISTS notes (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    team_id BIGINT NOT NULL REFERENCES teams(id),
    author VARCHAR(80) NOT NULL,
    title VARCHAR(200) NOT NULL,
    content VARCHAR(20000) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    version BIGINT NOT NULL
);

CREATE INDEX IF NOT EXISTS notes_by_team ON notes(team_id, updated_at DESC, id DESC);
