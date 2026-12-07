package musicplugin.sql;

import org.sqlite.SQLiteConfig;
import org.sqlite.SQLiteDataSource;

import javax.sql.DataSource;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

public final class MusicDatabase {
    private MusicDatabase() {}

    public static DataSource open(Path file, String legacyUrl, String user, String password) throws SQLException {
        SQLiteConfig config = new SQLiteConfig();
        config.setBusyTimeout(5000);
        SQLiteDataSource dataSource = new SQLiteDataSource(config);
        dataSource.setUrl("jdbc:sqlite:" + file.toAbsolutePath());

        try (var connection = dataSource.getConnection()) {
            int schemaVersion;
            try (var statement = connection.createStatement();
                 var version = statement.executeQuery("PRAGMA user_version")) {
                schemaVersion = version.next() ? version.getInt(1) : 0;
            }
            if (schemaVersion >= 3) {
                return dataSource;
            }

            connection.setAutoCommit(false);
            try (var statement = connection.createStatement()) {
                if (schemaVersion == 0) {
                    statement.executeUpdate("""
                            CREATE TABLE music_record (
                                id INTEGER PRIMARY KEY,
                                title TEXT,
                                creator_nickname TEXT,
                                duration INTEGER
                            )
                            """);
                    statement.executeUpdate("CREATE INDEX idx_creator_nickname ON music_record (creator_nickname)");
                    statement.executeUpdate("CREATE TABLE track_sequence (last_id INTEGER NOT NULL)");
                    statement.executeUpdate("INSERT INTO track_sequence VALUES (0)");
                    if (legacyUrl != null && !legacyUrl.isBlank()) {
                        importPostgres(connection, legacyUrl, user, password);
                    }
                }
                if (schemaVersion < 2) {
                    statement.executeUpdate("""
                            CREATE TABLE downloaded_track (
                                source_key TEXT PRIMARY KEY NOT NULL,
                                track_id INTEGER NOT NULL REFERENCES music_record(id),
                                creator_uuid TEXT NOT NULL
                            )
                            """);
                }
                statement.executeUpdate("ALTER TABLE music_record ADD COLUMN last_used_at INTEGER NOT NULL DEFAULT 0");
                statement.executeUpdate("UPDATE music_record SET last_used_at = unixepoch('now') * 1000");
                statement.executeUpdate("CREATE TABLE deleted_track_cleanup (track_id INTEGER PRIMARY KEY)");
                statement.execute("PRAGMA user_version = 3");
                connection.commit();
            } catch (SQLException e) {
                connection.rollback();
                throw e;
            }
        }
        return dataSource;
    }

    private static void importPostgres(Connection target, String url, String user, String password) throws SQLException {
        try {
            Class.forName("org.postgresql.Driver");
        } catch (ClassNotFoundException e) {
            throw new SQLException("PostgreSQL import driver is unavailable", e);
        }
        Properties credentials = new Properties();
        credentials.setProperty("connectTimeout", "5");
        credentials.setProperty("socketTimeout", "30");
        if (user != null) {
            credentials.setProperty("user", user);
        }
        if (password != null) {
            credentials.setProperty("password", password);
        }
        try (var source = DriverManager.getConnection(url, credentials);
             var select = source.createStatement();
             var insert = target.prepareStatement("""
                     INSERT INTO music_record (id, title, creator_nickname, duration) VALUES (?, ?, ?, ?)
                     """);
             var sequence = target.prepareStatement("UPDATE track_sequence SET last_id = ?")) {
            long lastId = 0;
            try (var rows = select.executeQuery("SELECT id, title, creator_nickname, duration FROM music_record")) {
                while (rows.next()) {
                    int id = rows.getInt("id");
                    insert.setInt(1, id);
                    insert.setString(2, rows.getString("title"));
                    insert.setString(3, rows.getString("creator_nickname"));
                    insert.setObject(4, rows.getObject("duration"));
                    insert.addBatch();
                    lastId = Math.max(lastId, id);
                }
            }
            insert.executeBatch();
            try (var row = select.executeQuery("SELECT last_value, is_called FROM music_record_id_seq")) {
                if (row.next() && row.getBoolean("is_called")) {
                    lastId = Math.max(lastId, row.getLong("last_value"));
                }
            }
            sequence.setLong(1, lastId);
            sequence.executeUpdate();
        } catch (SQLException e) {
            throw new SQLException("Couldn't import the existing PostgreSQL catalog into SQLite. "
                    + "Start the old database and retry. For a fresh catalog, remove database.postgresql from config.yml.", e);
        }
    }
}
