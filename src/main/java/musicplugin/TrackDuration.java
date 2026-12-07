package musicplugin;

public final class TrackDuration {
    private TrackDuration() {}

    public static String format(int totalSeconds) {
        int minutes = totalSeconds / 60;
        int seconds = totalSeconds % 60;
        return minutes + " " + unit(minutes, "минута", "минуты", "минут")
                + ", " + seconds + " " + unit(seconds, "секунда", "секунды", "секунд");
    }

    private static String unit(int number, String singular, String few, String many) {
        int lastTwo = number % 100;
        if (lastTwo >= 11 && lastTwo <= 14) {
            return many;
        }
        return switch (number % 10) {
            case 1 -> singular;
            case 2, 3, 4 -> few;
            default -> many;
        };
    }
}
