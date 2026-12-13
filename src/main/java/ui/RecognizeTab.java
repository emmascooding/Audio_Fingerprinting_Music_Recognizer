package ui;

import audio.AudioData;
import audio.MicRecorder;
import audio.WavLoader;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import audio.AudioResampler;
import java.io.File;
import java.util.List;

/** Recognize tab: pick a WAV or record, then see waveform, spectrogram, constellation and candidates. */
public class RecognizeTab extends Tab {

    private static final double RECORD_SECONDS = 8;

    private record Outcome(AudioData clip, RecognitionService.Result result) { }

    private final Stage stage;
    private final Runnable goToLibrary;
    private final BooleanProperty busy = new SimpleBooleanProperty(false);

    private final WaveformCanvas waveform = new WaveformCanvas();
    private final SpectrogramCanvas spectrogram = new SpectrogramCanvas();
    private final Label status = new Label("Open a WAV file or record a clip to identify a song.");
    private final Label verdict = new Label();
    private final VBox candidates = new VBox(6);
    private final ProgressBar micLevel = new ProgressBar(0);

    public RecognizeTab(Stage stage, Runnable goToLibrary) {
        super("Recognize");
        this.stage = stage;
        this.goToLibrary = goToLibrary;
        setClosable(false);
        setContent(build());
    }

    private Pane build() {
        Button open = new Button("Open WAV...");
        open.getStyleClass().add("primary-button");
        open.setOnAction(e -> chooseAndRecognize());

        Button record = new Button("Record " + (int) RECORD_SECONDS + " s");
        record.setOnAction(e -> recordAndRecognize());
        if (!MicRecorder.isAvailable()) {                 // no microphone: say it before the user clicks
            record.setDisable(true);
            record.setTooltip(new Tooltip("No microphone detected"));
        }
        open.disableProperty().bind(busy.or(Async.INDEXING));
        if (!record.isDisabled()) record.disableProperty().bind(busy.or(Async.INDEXING));

        micLevel.setPrefWidth(110);
        CheckBox showPeaks = new CheckBox("Constellation");
        showPeaks.setSelected(true);
        showPeaks.setOnAction(e -> spectrogram.setShowPeaks(showPeaks.isSelected()));

        status.getStyleClass().add("status-label");
        HBox topBar = new HBox(10, open, record, micLevel, showPeaks, status);
        topBar.setAlignment(Pos.CENTER_LEFT);

        verdict.getStyleClass().add("verdict");
        Pane waveformArea = fill(waveform);
        Pane spectrogramArea = fill(spectrogram);
        VBox.setVgrow(waveformArea, Priority.ALWAYS);
        VBox.setVgrow(spectrogramArea, Priority.ALWAYS);

        VBox results = new VBox(8, verdict, candidates);
        results.getStyleClass().add("card");
        results.setPadding(new Insets(10));
        results.setPrefWidth(340);
        results.setMinWidth(300);

        VBox left = new VBox(10, waveformArea, spectrogramArea);
        HBox.setHgrow(left, Priority.ALWAYS);
        HBox body = new HBox(12, left, results);
        VBox.setVgrow(body, Priority.ALWAYS);

        VBox root = new VBox(10, topBar, body);
        root.setPadding(new Insets(12));
        return root;
    }

    /** A Pane that stretches a Canvas to its own size. */
    private static Pane fill(javafx.scene.canvas.Canvas canvas) {
        Pane pane = new Pane(canvas);
        canvas.widthProperty().bind(pane.widthProperty());
        canvas.heightProperty().bind(pane.heightProperty());
        return pane;
    }

    private void chooseAndRecognize() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Choose a clip to identify");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Audio Files", "*.wav", "*.mp3"));
        File file = chooser.showOpenDialog(stage);
        if (file == null) return;                                   // user cancelled

        Task<Outcome> task = new Task<>() {
            @Override protected Outcome call() throws Exception {
                AudioData clip = WavLoader.loadWav(file);
                clip = AudioResampler.resampleTo44100(clip);
                return new Outcome(clip, AppContext.get().recognition.recognize(clip));
            }
        };
        start(task, "Analysing " + file.getName() + "...");
    }

    private void recordAndRecognize() {
        Task<Outcome> task = new Task<>() {
            @Override protected Outcome call() throws Exception {
                AudioData clip = MicRecorder.record(RECORD_SECONDS,
                        level -> Platform.runLater(() -> micLevel.setProgress(level)));
                Platform.runLater(() -> status.setText("Analysing the recording..."));
                return new Outcome(clip, AppContext.get().recognition.recognize(clip));
            }
        };
        start(task, "Recording... play the music near the microphone.");
    }

    /** Common flow: busy on, run on the DB thread, show the result or ONE friendly error, busy off. */
    private void start(Task<Outcome> task, String message) {
        busy.set(true);
        status.setText(message);
        verdict.setText("");
        verdict.getStyleClass().removeAll("verdict-good", "verdict-bad");
        candidates.getChildren().clear();

        task.setOnSucceeded(e -> {
            busy.set(false);
            micLevel.setProgress(0);
            show(task.getValue());
        });
        task.setOnFailed(e -> {
            busy.set(false);
            micLevel.setProgress(0);
            status.setText("Failed.");
            Throwable ex = task.getException();
            if (ex instanceof EmptyLibraryException) ErrorDialogs.emptyLibrary(goToLibrary);
            else ErrorDialogs.show(ex);
        });
        AppContext.run(task);
    }

    private void show(Outcome o) {
        AudioData clip = o.clip();
        RecognitionService.Result r = o.result();
        waveform.setAudio(clip);
        spectrogram.setSpectrogram(r.spectrogram());
        spectrogram.setPeaks(r.peaks());
        status.setText(String.format("%.1f s | %d Hz | %d peaks",
                clip.durationSeconds(), clip.sampleRate(), r.peaks().size()));

        RecognitionService.Candidate best = r.best();
        if (r.recognized()) {
            verdict.setText(String.format("%s%nat %.0f s into the song", best.title(), best.offsetSeconds()));
            verdict.getStyleClass().add("verdict-good");
        } else {
            verdict.setText(best == null ? "No match found" : "No confident match");
            verdict.getStyleClass().add("verdict-bad");
        }
        candidates.getChildren().setAll(rows(r.candidates()));
    }

    private static List<Node> rows(List<RecognitionService.Candidate> list) {
        return list.stream().map(c -> {
            Label name = new Label(c.title());
            ProgressBar bar = new ProgressBar(c.relative());
            bar.setMaxWidth(Double.MAX_VALUE);
            Label hits = new Label(c.score() + " matching hashes");
            hits.getStyleClass().add("status-label");
            return (Node) new VBox(2, name, bar, hits);
        }).toList();
    }
}
