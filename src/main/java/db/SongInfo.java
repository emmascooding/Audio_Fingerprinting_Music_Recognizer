package db;

/** One row of the songs table, as shown in the Library tab. */
public record SongInfo(long id, String title, String artist, int duration) { }

