package ui;

import audio.AudioData;
import audio.AudioResampler;
import audio.UnsupportedAudioException;
import audio.WavLoader;
import dsp.RobustnessEngine;
import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Robustness Lab: damage clips cut from the songs of a folder (noise, shorter clips) and chart how
 * often the right song is still found. The folder must be the one that was added to the Library.
 */
public class RobustnessLabTab extends Tab {

    private static final String SWEEP_NOISE = "Accuracy vs noise (SNR)";
    private static final String SWEEP_LENGTH = "Accuracy vs clip length";
    private static final double[] SNR_STEPS = {40, 30, 20, 15, 10, 5, 0};
    private static final double[] LENGTH_STEPS = {2, 3, 5, 8, 10, 15};

    private record Point(String label, int correct, int total) {
        double accuracy() { return total == 0 ? 0 : 100.0 * correct / total; }
    }

    private final Stage stage;
    private File folder;

    private final Label folderLabel = new Label("No folder chosen");
    private final Slider snr = slider(0, 40, 10);
    private final Slider length = slider(2, 15, 8);
    private final ComboBox<String> sweep = new ComboBox<>(FXCollections.observableArrayList(SWEEP_NOISE, SWEEP_LENGTH));
    private final Button run = new Button("Run");
    private final Button cancel = new Button("Cancel");
    private final ProgressBar progress = new ProgressBar(0);
    private final Label status = new Label("Choose the folder of songs you indexed, then press Run.");
    private final TextArea report = new TextArea();
    private final CategoryAxis xAxis = new CategoryAxis();
    private final NumberAxis yAxis = new NumberAxis(0, 100, 20);
    private final LineChart<String, Number> chart = new LineChart<>(xAxis, yAxis);
    private Task<List<Point>> running;

    public RobustnessLabTab(Stage stage) {
        super("Robustness Lab");
        this.stage = stage;
        setClosable(false);
        setContent(build());
    }

    private static Slider slider(double min, double max, double value) {
        Slider s = new Slider(min, max, value);
        s.setMajorTickUnit(10);
        s.setBlockIncrement(1);
        s.setPrefWidth(180);
        return s;
    }

    private Pane build() {
        Button choose = new Button("Choose folder...");
        choose.setOnAction(e -> {
            File f = new DirectoryChooser().showDialog(stage);
            if (f != null) { folder = f; folderLabel.setText(f.getName()); }
        });
        folderLabel.getStyleClass().add("status-label");

        sweep.getSelectionModel().selectFirst();
        Label snrValue = new Label();
        snrValue.textProperty().bind(snr.valueProperty().asString("%.0f dB"));
        Label lengthValue = new Label();
        lengthValue.textProperty().bind(length.valueProperty().asString("%.0f s"));
        snr.setTooltip(new Tooltip("Signal-to-noise ratio. Lower = noisier. 0 dB: noise as loud as the music."));
        length.setTooltip(new Tooltip("How many seconds of the song are used as the query clip."));

        snr.disableProperty().bind(sweep.valueProperty().isEqualTo(SWEEP_NOISE));
        length.disableProperty().bind(sweep.valueProperty().isEqualTo(SWEEP_LENGTH));

        run.getStyleClass().add("primary-button");
        run.setOnAction(e -> start());
        run.disableProperty().bind(Async.INDEXING);
        cancel.setVisible(false);
        cancel.setManaged(false);
        cancel.setOnAction(e -> { if (running != null) running.cancel(true); });

        HBox row1 = new HBox(10, choose, folderLabel);
        row1.setAlignment(Pos.CENTER_LEFT);
        HBox row2 = new HBox(10, new Label("Noise:"), snr, snrValue,
                new Label("Clip length:"), length, lengthValue, sweep, run, cancel);
        row2.setAlignment(Pos.CENTER_LEFT);

        xAxis.setLabel("");
        yAxis.setLabel("Songs recognised (%)");
        chart.setAnimated(false);
        chart.setCreateSymbols(true);
        chart.setLegendVisible(false);
        VBox.setVgrow(chart, Priority.ALWAYS);

        report.setEditable(false);
        report.setPrefRowCount(6);
        report.setPromptText("The numbers of each run appear here: copy them into your report or slides.");
        progress.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(progress, Priority.ALWAYS);
        status.getStyleClass().add("status-label");
        HBox progressRow = new HBox(10, progress, status);
        progressRow.setAlignment(Pos.CENTER_LEFT);

        VBox root = new VBox(10, row1, row2, progressRow, chart, report);
        root.setPadding(new Insets(12));
        return root;
    }

    private void start() {
        if (folder == null) {
            new Alert(Alert.AlertType.INFORMATION, "Choose the folder of songs first.").showAndWait();
            return;
        }
        boolean noiseSweep = SWEEP_NOISE.equals(sweep.getValue());
        double fixedSnr = snr.getValue(), fixedLength = length.getValue();
        File dir = folder;

        Task<List<Point>> task = new Task<>() {
            @Override protected List<Point> call() throws Exception {
                File[] wavs = dir.listFiles((d, n) -> n.toLowerCase().endsWith(".wav"));
                if (wavs == null || wavs.length == 0) {
                    throw new UnsupportedAudioException("No WAV files in " + dir.getName(), null);
                }
                Arrays.sort(wavs);

                // On charge le contexte AVANT la boucle pour éviter les erreurs silencieuses
                AppContext ctx = AppContext.get();

                updateMessage("Loading " + wavs.length + " songs...");
                List<File> files = new ArrayList<>();
                List<AudioData> songs = new ArrayList<>();
                for (File f : wavs) {
                    try {
                        AudioData audio = WavLoader.loadWav(f);
                        // On force le resampling pour être sûr d'être à 44100 Hz
                        audio = AudioResampler.resampleTo44100(audio);
                        songs.add(audio);
                        files.add(f);
                    } catch (Exception skip) {
                        // On ignore silencieusement les fichiers qui ne peuvent pas être lus
                        System.err.println("Skipping unreadable file: " + f.getName());
                    }
                }

                if (songs.isEmpty()) {
                    throw new UnsupportedAudioException("No readable WAV files in " + dir.getName(), null);
                }

                double[] steps = noiseSweep ? SNR_STEPS : LENGTH_STEPS;
                List<Point> points = new ArrayList<>();
                int done = 0, total = steps.length * songs.size();

                for (double step : steps) {
                    double snrDb = noiseSweep ? step : fixedSnr;
                    double seconds = noiseSweep ? fixedLength : step;
                    int correct = 0;

                    for (int i = 0; i < songs.size(); i++) {
                        if (isCancelled()) return points;

                        // On s'assure que la durée ne dépasse pas la chanson
                        double maxDuration = Math.min(seconds, songs.get(i).durationSeconds());
                        AudioData clip = damaged(songs.get(i), maxDuration, snrDb);

                        try {
                            var found = ctx.recognition.identify(clip);
                            if (!found.isEmpty() && found.get(0).title().equals(files.get(i).getName())) {
                                correct++;
                            }
                        } catch (Exception e) {
                            // On attrape TOUTES les exceptions (pas seulement UnsupportedAudio)
                            // Si ça échoue, on compte comme un échec (miss) et on continue
                            System.err.println("Error recognizing " + files.get(i).getName() + ": " + e.getMessage());
                        }

                        updateProgress(++done, total);
                        updateMessage(String.format("%s %.0f%s...", noiseSweep ? "SNR" : "Length", step,
                                noiseSweep ? " dB" : " s"));
                    }
                    points.add(new Point(String.format("%.0f", step), correct, songs.size()));
                }
                return points;
            }
        };

        running = task;
        run.disableProperty().unbind();   // a bound property cannot be set by hand
        run.setDisable(true);
        cancel.setVisible(true);
        cancel.setManaged(true);
        progress.progressProperty().bind(task.progressProperty());
        status.textProperty().bind(task.messageProperty());

        task.setOnSucceeded(e -> { finish(); show(task.getValue(), noiseSweep, fixedSnr, fixedLength); });
        task.setOnCancelled(e -> { finish(); status.setText("Cancelled."); });
        task.setOnFailed(e -> {
            finish();
            status.setText("Failed.");
            Throwable ex = task.getException();
            if (ex instanceof EmptyLibraryException) {
                new Alert(Alert.AlertType.INFORMATION,
                        "The library is empty. Add the songs of this folder in the Library tab first.").showAndWait();
            } else {
                ErrorDialogs.show(ex);
            }
        });
        AppContext.run(task);
    }

    /** A random-but-reproducible clip from the middle of the song, with noise at the given SNR. */
    private static AudioData damaged(AudioData song, double seconds, double snrDb) {
        AudioData clip = song;
        // On coupe la chanson si elle est plus longue que la durée demandée
        if (song.durationSeconds() > seconds) {
            clip = RobustnessEngine.cut(song, (song.durationSeconds() - seconds) / 2, seconds);
        }
        return RobustnessEngine.addNoise(clip, snrDb, new Random(42));
    }

    private void finish() {
        progress.progressProperty().unbind();
        status.textProperty().unbind();
        progress.setProgress(0);
        cancel.setVisible(false);
        cancel.setManaged(false);

        // 1. On délie
        run.disableProperty().unbind();
        // 2. On modifie la valeur
        run.setDisable(false);
        // 3. On relie à nouveau pour la prochaine fois
        run.disableProperty().bind(Async.INDEXING);

        running = null;
    }

    private void show(List<Point> points, boolean noiseSweep, double fixedSnr, double fixedLength) {
        xAxis.setLabel(noiseSweep ? "Noise: SNR in dB (lower = noisier)" : "Clip length in seconds");
        XYChart.Series<String, Number> series = new XYChart.Series<>();
        StringBuilder text = new StringBuilder(noiseSweep
                ? String.format("Clip length %.0f s%n", fixedLength)
                : String.format("SNR %.0f dB%n", fixedSnr));
        for (Point p : points) {
            series.getData().add(new XYChart.Data<>(p.label(), p.accuracy()));
            text.append(String.format("%s %s : %5.1f %%  (%d/%d)%n",
                    noiseSweep ? "SNR" : "Length", p.label(), p.accuracy(), p.correct(), p.total()));
        }
        chart.getData().setAll(List.of(series));
        report.setText(text.toString());
        status.setText("Done.");
    }
}