package fingerprint;

/**
 * One database row for a song: a hash plus the frame at which its anchor peak occurs.
 *
 * @param hash       32-bit hash of a peak pair (see {@link Hasher#pack(int, int, int)})
 * @param timeOffset anchor time in FRAMES (never seconds), the Matcher relies on one unit only
 */
public record Fingerprint(int hash, int timeOffset) { }