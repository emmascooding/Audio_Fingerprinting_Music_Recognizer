package dsp;

public final class Fft {
    private Fft() {
    }

    public static boolean isPowerOfTwo(int n) {
        return n > 0 && (n & (n - 1)) == 0;
    }

    public static int nextPowerOfTwo(int n) {
        int p = 1;
        while (p < n) p <<= 1;
        return p;
    }

    public static double[] zeroPad(double[] x, int length) {
        return java.util.Arrays.copyOf(x, length);
    }

    public static Complex[] transform(double[] x) {
        int n = x.length;
        if (!isPowerOfTwo(n)) throw new IllegalArgumentException("Length must be a power of 2: " + n);
        double[] re = x.clone();          // never mutate the caller's array
        double[] im = new double[n];
        transformInPlace(re, im);
        Complex[] out = new Complex[n];
        for (int i = 0; i < n; i++) out[i] = new Complex(re[i], im[i]);
        return out;
    }

    static void transformInPlace(double[] re, double[] im) {
        int n = re.length;
        bitReverse(re, im);

        double[] cos = new double[n / 2], sin = new double[n / 2];
        for (int k = 0; k < n / 2; k++) {
            cos[k] = Math.cos(-2 * Math.PI * k / n);
            sin[k] = Math.sin(-2 * Math.PI * k / n);
        }

        for (int len = 2; len <= n; len <<= 1) {
            int half = len / 2, step = n / len;
            for (int i = 0; i < n; i += len) {
                for (int j = 0; j < half; j++) {
                    double wr = cos[j * step], wi = sin[j * step];
                    int a = i + j, b = a + half;
                    double vr = re[b] * wr - im[b] * wi;
                    double vi = re[b] * wi + im[b] * wr;
                    re[b] = re[a] - vr;
                    im[b] = im[a] - vi;
                    re[a] += vr;
                    im[a] += vi;
                }
            }
        }
    }

    static void bitReverse(double[] re, double[] im) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) {
                double t = re[i];
                re[i] = re[j];
                re[j] = t;
                t = im[i];
                im[i] = im[j];
                im[j] = t;
            }
        }
    }
}
