package ui;

import audio.AudioData;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

/** Draws the waveform: for each pixel column, a vertical line from the min to the max sample. */
public class WaveformCanvas extends Canvas {

    private AudioData data;

    public WaveformCanvas() {
        // Redraw whenever the window is resized.
        widthProperty().addListener(o -> redraw());
        heightProperty().addListener(o -> redraw());
    }

    public void setAudio(AudioData data) {
        this.data = data;
        redraw();
    }

    private void redraw() {
        GraphicsContext g = getGraphicsContext2D();
        double w = getWidth(), h = getHeight();

        g.setFill(Color.web("#2b2b3a"));          // background
        g.fillRect(0, 0, w, h);
        double mid = h / 2;
        g.setStroke(Color.web("#555566"));        // centre line = silence
        g.strokeLine(0, mid, w, mid);

        if (data == null || data.samples().length == 0 || w < 1) return;

        float[] s = data.samples();
        int columns = (int) w;
        g.setStroke(Color.web("#89b4fa"));
        for (int x = 0; x < columns; x++) {
            // The slice of samples that falls under this pixel column.
            int from = (int) ((long) x * s.length / columns);
            int to = Math.max(from + 1, (int) ((long) (x + 1) * s.length / columns));
            to = Math.min(to, s.length);

            float min = 0, max = 0;
            for (int i = from; i < to; i++) {
                if (s[i] < min) min = s[i];
                if (s[i] > max) max = s[i];
            }
            // Sample +1 is the top of the canvas, -1 the bottom.
            double y1 = mid - max * mid;
            double y2 = mid - min * mid;
            g.strokeLine(x + 0.5, y1, x + 0.5, Math.max(y2, y1 + 1));
        }
    }
}