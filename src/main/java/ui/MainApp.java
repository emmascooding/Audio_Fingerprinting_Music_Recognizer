package ui;
import dsp.Spectrogram;
import fingerprint.Fingerprint;
import fingerprint.Fingerprinter;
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
    // The Recognize tab: a top bar (button + info text) above the waveform area.
    private javafx.scene.Node recognizePane(Stage stage) {
        Button open = new Button("Open WAV...");
        Button record = new Button("Record (10s)");
        Label micLevel = new Label("Micro: Prêt");
        micLevel.setStyle("-fx-text-fill: gray;");
        final audio.MicrophoneRecorder recorder = new audio.MicrophoneRecorder();

        open.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.getExtensionFilters()
                    .add(new FileChooser.ExtensionFilter("WAV audio", "*.wav"));
            File file = chooser.showOpenDialog(stage);
            if (file == null) return;                 // user cancelled

            info.setText("Loading " + file.getName() + "...");

            Task<AudioData> task = new Task<>() {
                @Override
                protected AudioData call() throws Exception {
                    return WavLoader.loadWav(file);
                }
            };

            task.setOnSucceeded(ev -> {
                AudioData d = task.getValue();
                waveform.setAudio(d);
                spectrogram.setSpectrogram(Spectrogram.compute(d));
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

        record.setOnAction(e -> {
            if (!recorder.isRecording()) {
                // --- DÉMARRAGE DE L'ENREGISTREMENT ---
                try {
                    recorder.startRecording();
                    record.setText("⏹ Stop");
                    record.setStyle("-fx-background-color: #ffcccc;"); // Bouton rouge clair
                    micLevel.setText("Micro: 🔴 Enregistrement...");
                    micLevel.setStyle("-fx-text-fill: red; -fx-font-weight: bold;");
                    info.setText("Enregistrement en cours... Parlez maintenant !");
                } catch (Exception ex) {
                    info.setText("Erreur micro");
                    new Alert(Alert.AlertType.ERROR, "Impossible d'accéder au microphone : " + ex.getMessage()).showAndWait();
                }
            } else {
                // --- ARRÊT ET RECONNAISSANCE ---
                record.setText("🎤 Record (10s)");
                record.setStyle("");

                micLevel.setText("Micro: Traitement...");
                micLevel.setStyle("-fx-text-fill: blue;");
                AudioData recordedAudio = recorder.stopRecording();

                if (recordedAudio != null) {
                    waveform.setAudio(recordedAudio);
                    info.setText("Clip enregistré. Lancement de la reconnaissance...");

                    // ⚠️ ON LANCE LA RECONNAISSANCE DANS UNE TASK (THREAD SÉPARÉ)
                    Task<Void> recognitionTask = new Task<>() {
                        @Override
                        protected Void call() throws Exception {
                            // 1. Empreintes du clip (Membre A)
                            fingerprint.Fingerprinter fingerprinter = new fingerprint.Fingerprinter();
                            java.util.List<Fingerprint> fps = fingerprinter.fingerprint(recordedAudio);
                            java.util.Set<Integer> hashes = new java.util.HashSet<>();
                            for (Fingerprint fp : fps) {
                                hashes.add(fp.hash());
                            }

                            // 2. Recherche SQL (Ton code B-04)
                            String url = "jdbc:postgresql://localhost:5432/audio_db";
                            String user = "postgres";
                            String password = "postgres";

                            try (java.sql.Connection conn = java.sql.DriverManager.getConnection(url, user, password)) {
                                db.FingerprintRepository repo = new db.FingerprintRepository(conn);
                                java.util.List<matching.MatchResult> results = repo.findMatches(hashes, 0);

                                javafx.application.Platform.runLater(() -> {
                                    if (results.isEmpty()) {
                                        info.setText("Aucune correspondance trouvée.");
                                    } else {
                                        StringBuilder sb = new StringBuilder("Top Candidats : ");
                                        for (matching.MatchResult r : results) {
                                            sb.append("[ID: ").append(r.songId())
                                                    .append(" | Score: ").append(r.score()).append("] ");
                                        }
                                        info.setText(sb.toString());
                                    }
                                    micLevel.setText("Micro: Prêt");
                                    micLevel.setStyle("-fx-text-fill: gray;");
                                    spectrogram.setSpectrogram(Spectrogram.compute(recordedAudio)); // À remplacer par le vrai spectrogramme
                                });
                            }
                            return null;
                        }
                    };

                    recognitionTask.setOnFailed(ev -> {
                        info.setText("Erreur lors de la reconnaissance.");
                        micLevel.setText("Micro: Prêt");
                        micLevel.setStyle("-fx-text-fill: gray;");
                        ev.getSource().getException().printStackTrace();
                    });

                    new Thread(recognitionTask).start();

                } else {
                    info.setText("Erreur : Aucune donnée audio capturée.");
                    micLevel.setText("Micro: Prêt");
                    micLevel.setStyle("-fx-text-fill: gray;");
                }
            }
        });

        HBox topBar = new HBox(10, open, record, info, micLevel);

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