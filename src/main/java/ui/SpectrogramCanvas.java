package ui;

import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import fingerprint.Peak;
import javafx.scene.paint.Color;

import java.util.List;

/** Draws a spectrogram: x = time, y = frequency (low at the bottom), colour = loudness. */
public class SpectrogramCanvas extends Canvas {

    private static final double DYNAMIC_RANGE_DB = 80;   // quietest level we still show
    private WritableImage image;
    private int frames, bins;            // size of the matrix behind the image (to place the peaks)
    private List<Peak> peaks;
    private boolean showPeaks = true;

    public SpectrogramCanvas() {
        widthProperty().addListener(o -> redraw());
        heightProperty().addListener(o -> redraw());
    }

    /** spec[timeFrame][freqBin] = magnitude. Same layout as Part A's contract. */
    public void setSpectrogram(double[][] spec) {
        if (spec == null || spec.length == 0) {
            image = null;
            peaks = null;
            redraw();
            return;
        }
        frames = spec.length;
        bins = spec[0].length;

        // Magnitudes span a huge range, so we convert to decibels (a log scale).
        double[][] db = new double[frames][bins];
        double max = -Double.MAX_VALUE;
        for (int f = 0; f < frames; f++) {
            for (int b = 0; b < bins; b++) {
                db[f][b] = 20 * Math.log10(spec[f][b] + 1e-12);
                max = Math.max(max, db[f][b]);
            }
        }

        // One image pixel per (frame, bin). It gets stretched to the canvas size when drawn.
        WritableImage img = new WritableImage(frames, bins);
        PixelWriter pw = img.getPixelWriter();
        for (int f = 0; f < frames; f++) {
            for (int b = 0; b < bins; b++) {
                double t = (db[f][b] - (max - DYNAMIC_RANGE_DB)) / DYNAMIC_RANGE_DB;
                pw.setArgb(f, bins - 1 - b, Viridis.argb(t));   // flip: low frequency at the bottom
            }
        }
        image = img;
        redraw();
    }

    /** Constellation map: the peaks are drawn as dots over the spectrogram. */
    public void setPeaks(List<Peak> peaks) {
        this.peaks = peaks;
        redraw();
    }

    public void setShowPeaks(boolean show) {
        this.showPeaks = show;
        redraw();
    }

    private void redraw() {
        GraphicsContext g = getGraphicsContext2D();
        g.setFill(Color.BLACK);
        g.fillRect(0, 0, getWidth(), getHeight());
        if (image != null) {
            g.drawImage(image, 0, 0, getWidth(), getHeight());
        }
        if (showPeaks && peaks != null && frames > 0 && bins > 0) {
            double w = getWidth(), h = getHeight();
            g.setFill(Color.web("#ff6b6b", 0.9));
            for (Peak p : peaks) {
                double x = (p.timeFrame() + 0.5) / frames * w;
                double y = h - (p.freqBin() + 0.5) / bins * h;     // low frequency at the bottom
                g.fillOval(x - 2, y - 2, 4, 4);
            }
        }
    }
}