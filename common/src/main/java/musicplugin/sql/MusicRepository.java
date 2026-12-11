package musicplugin.sql;

import org.jetbrains.annotations.NotNull;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public class MusicRepository {
    private final DataSource dataSource;

    public MusicRepository(@NotNull DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource);
    }

    public void insertIntoRecordsBase(int id, String title, int duration, String creatorNickName,
                                      UUID creatorId, String sourceKey) {
        String recordsBase = """
                INSERT INTO music_record (id, title, creator_nickname, duration, last_used_at) VALUES (?, ?, ?, ?, ?)
                """;
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (PreparedStatement statement = connection.prepareStatement(recordsBase)) {
                statement.setInt(1, id);
                statement.setString(2, Objects.requireNonNull(title));
                statement.setString(3, Objects.requireNonNull(creatorNickName));
                statement.setInt(4, duration);
                statement.setLong(5, System.currentTimeMillis());
                statement.executeUpdate();
                if (sourceKey != null) {
                    try (PreparedStatement remember = connection.prepareStatement("""
                            INSERT INTO downloaded_track (source_key, track_id, creator_uuid) VALUES (?, ?, ?)
                            ON CONFLICT (source_key) DO UPDATE SET track_id = excluded.track_id,
                                creator_uuid = excluded.creator_uuid
                            """)) {
                        remember.setString(1, sourceKey);
                        remember.setInt(2, id);
                        remember.setString(3, creatorId.toString());
                        remember.executeUpdate();
                    }
                }
                connection.commit();
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Couldn't insert track into MusicRecords Base", e);
        }
    }

    public Optional<StoredTrack> findDownloadedTrack(String sourceKey) {
        return findTrack("""
                SELECT m.id, m.title, m.duration, m.creator_nickname, d.creator_uuid
                FROM downloaded_track d JOIN music_record m ON m.id = d.track_id
                WHERE d.source_key = ?
                """, sourceKey);
    }

    public Optional<StoredTrack> findTrackById(int id) {
        return findTrack("""
                SELECT m.id, m.title, m.duration, m.creator_nickname,
                       (SELECT d.creator_uuid FROM downloaded_track d WHERE d.track_id = m.id LIMIT 1) AS creator_uuid
                FROM music_record m
                WHERE m.id = ?
                """, id);
    }

    private Optional<StoredTrack> findTrack(String sql, Object parameter) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, parameter);
            try (ResultSet row = statement.executeQuery()) {
                if (row.next()) {
                    int id = row.getInt("id");
                    String creatorId = row.getString("creator_uuid");
                    return Optional.of(new StoredTrack(id, Objects.toString(row.getString("title"), "YourMusic #" + id),
                            row.getInt("duration"), Objects.toString(row.getString("creator_nickname"), "Неизвестен"),
                            creatorId == null ? null : UUID.fromString(creatorId)));
                }
                return Optional.empty();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Couldn't find stored track", e);
        }
    }

    public record StoredTrack(int id, String title, int duration, String creatorName, UUID creatorId) {}

    public boolean markTrackUsed(int id, long usedAt) {
        String sql = "UPDATE music_record SET last_used_at = MAX(last_used_at, ?) WHERE id = ?";
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            statement.setLong(1, usedAt);
            statement.setInt(2, id);
            return statement.executeUpdate() != 0;
        } catch (SQLException e) {
            throw new IllegalStateException("Couldn't mark track used", e);
        }
    }

    public boolean deleteTrack(int id) {
        String claim = """
                INSERT OR IGNORE INTO deleted_track_cleanup (track_id)
                SELECT id FROM music_record WHERE id = ?
                """;
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (var statement = connection.prepareStatement(claim)) {
                statement.setInt(1, id);
                statement.executeUpdate();
                try (var pending = connection.prepareStatement("SELECT 1 FROM deleted_track_cleanup WHERE track_id = ?")) {
                    pending.setInt(1, id);
                    try (var rows = pending.executeQuery()) {
                        if (!rows.next()) {
                            connection.rollback();
                            return false;
                        }
                    }
                }
                try (var removeLink = connection.prepareStatement("DELETE FROM downloaded_track WHERE track_id = ?");
                     var removeRecord = connection.prepareStatement("DELETE FROM music_record WHERE id = ?")) {
                    removeLink.setInt(1, id);
                    removeLink.executeUpdate();
                    removeRecord.setInt(1, id);
                    removeRecord.executeUpdate();
                }
                connection.commit();
                return true;
            } catch (SQLException e) {
                connection.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Couldn't delete track " + id, e);
        }
    }

    public void finishTrackCleanup(int id) {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("DELETE FROM deleted_track_cleanup WHERE track_id = ?")) {
            statement.setInt(1, id);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Couldn't complete cleanup for track " + id, e);
        }
    }

    public void updateRecord(@NotNull String playerName, @NotNull Integer id, @NotNull String newTitle) {
        String update = "UPDATE music_record SET title = ? WHERE id = ? AND creator_nickname = ?";
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(update)) {
            statement.setString(1, Objects.requireNonNull(newTitle));
            statement.setInt(2, Objects.requireNonNull(id));
            statement.setString(3, Objects.requireNonNull(playerName));

            statement.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Couldn't update title of record", e);
        }
    }

    public List<TrackData> printRecords(String playerName, int limit, long offset) {
        String print = """
                SELECT id, title, duration FROM music_record WHERE creator_nickname = ?
                ORDER BY id LIMIT ? OFFSET ?
                """;
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(print)) {
            statement.setString(1, Objects.requireNonNull(playerName));
            statement.setInt(2, limit);
            statement.setLong(3, offset);

            try (ResultSet resultSet = statement.executeQuery()) {
                List<TrackData> records = new ArrayList<>();

                while (resultSet.next()) {

                    int id = resultSet.getInt("id");
                    String title = resultSet.getString("title");
                    int duration = resultSet.getInt("duration");

                    TrackData track = new TrackData(id, title, duration);
                    records.add(track);
                }
                return records;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Couldn't print the records", e);
        }
    }

    public int nextId() {
        String nextId = "UPDATE track_sequence SET last_id = last_id + 1 RETURNING last_id";

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(nextId)) {

            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    throw new SQLException("Track sequence is missing");
                }
                return resultSet.getInt("last_id");
            }
        } catch (SQLException e) {
            throw new RuntimeException("Couldn't get next id", e);
        }
    }

    public List<TrackData> listRecords() {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT id, title, duration FROM music_record ORDER BY id");
             ResultSet rows = statement.executeQuery()) {
            List<TrackData> records = new ArrayList<>();
            while (rows.next()) {
                records.add(new TrackData(rows.getInt("id"), rows.getString("title"), rows.getInt("duration")));
            }
            return records;
        } catch (SQLException e) {
            throw new IllegalStateException("Couldn't list published tracks", e);
        }
    }
}
