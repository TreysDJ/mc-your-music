package bro.maks.musicplugin.sql;

import com.zaxxer.hikari.util.ConcurrentBag;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class MusicRepository {
    private final DataSource dataSource;

    public MusicRepository(@NotNull DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource);
    }

    public void insertIntoRecordsBase(@NotNull Integer id, @NotNull String title, @NotNull Integer duration, @NotNull String creatorNickName) {
        String recordsBase = "INSERT INTO music_record (id, title, creator_nickname, duration) " + "VALUES (?, ?, ?, ?)";
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(recordsBase)) {
            statement.setInt(1, Objects.requireNonNull(id));
            statement.setString(2, Objects.requireNonNull(title));
            statement.setString(3, Objects.requireNonNull(creatorNickName));
            statement.setInt(4, Objects.requireNonNull(duration));

            statement.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Couldn't insert track into MusicRecords Base", e);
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

    public List<TrackData> printRecords(String playerName) {
        String print = "SELECT id, title, duration FROM music_record WHERE creator_nickname = ?";
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(print)) {
            statement.setString(1, Objects.requireNonNull(playerName));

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
        String nextId = "SELECT nextval('music_record_id_seq') AS id";

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(nextId)) {

            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getInt("id");
            }
        } catch (SQLException e) {
            throw new RuntimeException("Couldn't get next id", e);
        }
    }
}