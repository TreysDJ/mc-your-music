package bro.maks.musicplugin.sql;

import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;

public class MusicRepository {
    private final DataSource dataSource;

    public MusicRepository(@NotNull DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource);
    }

    public void insertIntoRecordsBase(@NotNull String title, @NotNull Integer duration, @NotNull String creatorNickName) {
        String recordsBase = "INSERT INTO MusicRecords (title, creator_nickname, duration) " + "VALUES (?, ?, ?)";
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(recordsBase)) {
            statement.setString(1, Objects.requireNonNull(title));
            statement.setString(2, Objects.requireNonNull(creatorNickName));
            statement.setInt(3, Objects.requireNonNull(duration));

            statement.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Couldn't insert track into MusicRecords Base", e);
        }
    }

    public void updateRecord(@NotNull Player player, @NotNull String curTitle, @NotNull String newTitle) {
        String update = "UPDATE MusicRecords SET title = ? WHERE title = ? AND creator_name = ?";
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(update)) {
            statement.setString(1, Objects.requireNonNull(newTitle));
            statement.setString(2, Objects.requireNonNull(curTitle));
            statement.setString(3, Objects.requireNonNull(player.getName()));

            statement.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Couldn't update title of record", e);
        }
    }

    public void printRecords(Player player) {
        String print = "SELECT id, title, duration FROM MusicRecords WHERE creator_name = ?";
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(print)) {
            statement.setString(1, String.valueOf(Objects.requireNonNull(player)));

            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    int id = resultSet.getInt("id");
                    String title = resultSet.getString("title");
                    int duration = resultSet.getInt("duration");

                    player.sendMessage("ID: " + id + " | Название:" + title + ", длительность: " + duration / 60 + ":" + duration % 60);
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Couldn't print the records", e);
        }
    }


}
