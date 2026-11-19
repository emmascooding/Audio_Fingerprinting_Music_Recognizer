package ui;

final class Viridis {

    // 9 key colours of the viridis scale, from quiet to loud.
    private static final int[] KEY = {
            0x440154, 0x472d7b, 0x3b528b, 0x2c728e, 0x21918c,
            0x28ae80, 0x5ec962, 0xaddc30, 0xfde725
    };

    // Lookup table: 256 ready-made colours, so drawing is just an array read.
    private static final int[] LUT = build();

    private Viridis() {}

    /** t between 0 (quiet) and 1 (loud) -> colour as ARGB int. */
    static int argb(double t) {
        t = Math.max(0, Math.min(1, t));
        return LUT[(int) (t * 255)];
    }

    private static int[] build() {
        int[] lut = new int[256];
        for (int i = 0; i < 256; i++) {
            double pos = i / 255.0 * (KEY.length - 1);   // position among the key colours
            int k = Math.min((int) pos, KEY.length - 2);
            double f = pos - k;                          // 0..1 between key k and k+1
            int r = lerp(KEY[k] >> 16 & 0xFF, KEY[k + 1] >> 16 & 0xFF, f);
            int g = lerp(KEY[k] >> 8 & 0xFF,  KEY[k + 1] >> 8 & 0xFF,  f);
            int b = lerp(KEY[k] & 0xFF,       KEY[k + 1] & 0xFF,       f);
            lut[i] = 0xFF000000 | r << 16 | g << 8 | b;
        }
        return lut;
    }

    private static int lerp(int a, int b, double f) {
        return (int) Math.round(a + (b - a) * f);
    }
}
