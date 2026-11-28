package matching;

/** One database row: hash occurs in song songId at time songOffset. */
public record StoredHit(int songId, int hash, int songOffset) {}