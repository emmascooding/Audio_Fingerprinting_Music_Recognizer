package ui;

import audio.AudioData;
import audio.UnsupportedAudioException;
import audio.WavLoader;
import javafx.application.Application;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;

public class MainApp extends Application {
    private final SpectrogramCanvas spectrogram = new SpectrogramCanvas();
    // Fields: the button handler needs to reach these after start() has finished.
    private final Label info = new Label("No file loaded");
    private final WaveformCanvas waveform = new WaveformCanvas();

    @Override
    public void start(Stage stage) {
        TabPane tabs = new TabPane(
                new Tab("Recognize", recognizePane(stage)),
                new Tab("Library", placeholder("Library")),
                new Tab("Robustness Lab", placeholder("Robustness Lab")));
        tabs.getTabs().forEach(t -> t.setClosable(false));

        stage.setTitle("Music Recognizer");
        stage.setScene(new Scene(tabs, 960, 560));
        stage.show();
    }

    // The Recognize tab: a top bar (button + info text) above the waveform area.
    private javafx.scene.Node recognizePane(Stage stage) {
        Button open = new Button("Open WAV...");

        open.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.getExtensionFilters()
                    .add(new FileChooser.ExtensionFilter("WAV audio", "*.wav"));
            File file = chooser.showOpenDialog(stage);
            if (file == null) return;                 // user cancelled

            info.setText("Loading " + file.getName() + "...");

            // Load on a background thread so a long song doesn't freeze the window.
            Task<AudioData> task = new Task<>() {
                @Override
                protected AudioData call() throws Exception {
                    return WavLoader.loadWav(file);
                }
            };

            // These two run back on the UI thread, where touching the UI is safe.
            task.setOnSucceeded(ev -> {
                AudioData d = task.getValue();
                waveform.setAudio(d);
                // TODO when Part A is merged: replace this line with Spectrogram.compute(d)
                spectrogram.setSpectrogram(FakeSpectrogram.chirp(400, 512));
                info.setText(String.format("%s | %d Hz | %.1f s | %d samples",
                        file.getName(), d.sampleRate(), d.durationSeconds(), d.samples().length));
            });
            task.setOnFailed(ev -> {
                Throwable ex = task.getException();
                info.setText("Error");
                new Alert(Alert.AlertType.ERROR,
                        ex instanceof UnsupportedAudioException ? ex.getMessage()
                                : "Could not read file: " + ex).showAndWait();
            });

            Thread t = new Thread(task, "wav-loader");
            t.setDaemon(true);
            t.start();
        });

        HBox topBar = new HBox(10, open, info);

        Pane waveformArea = new Pane(waveform);
        waveform.widthProperty().bind(waveformArea.widthProperty());
        waveform.heightProperty().bind(waveformArea.heightProperty());

        Pane spectrogramArea = new Pane(spectrogram);
        spectrogram.widthProperty().bind(spectrogramArea.widthProperty());
        spectrogram.heightProperty().bind(spectrogramArea.heightProperty());


        VBox.setVgrow(waveformArea, Priority.ALWAYS);
        VBox.setVgrow(spectrogramArea, Priority.ALWAYS);

        VBox root = new VBox(10, topBar, waveformArea, spectrogramArea);
        root.setPadding(new Insets(12));
        return root;
    }

    private javafx.scene.Node placeholder(String name) {
        return new StackPane(new Label(name + " (coming soon)"));
    }

    public static void main(String[] args) {
        launch(args);
    }
}