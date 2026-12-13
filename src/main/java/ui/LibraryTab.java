package ui;

import db.DatabaseUnavailableException;
import db.SongInfo;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;
import java.util.List;

/** Library tab: add a song or a folder, watch the progress, see what is indexed. */
public class LibraryTab extends Tab {

    private final Stage stage;
    private final TableView<SongInfo> table = new TableView<>();
    private final Label count = new Label();
    private final Label status = new Label("");
    private final Label banner = new Label();                 // shown when the database is unreachable
    private final ProgressBar progress = new ProgressBar(0);
    private final Button addSong = new Button("Add song...");
    private final Button addFolder = new Button("Add folder...");
    private final Button downloadJamendo = new Button("Download Jamendo..."); // NEW BUTTON
    private final Button refresh = new Button("Refresh");
    private final Button cancel = new Button("Cancel");
    private Task<Void> running;

    public LibraryTab(Stage stage) {
        super("Library");
        this.stage = stage;
        setClosable(false);
        setContent(build());
        refreshList(true);
        // Refresh every time the tab is selected, so it is never out of date.
        setOnSelectionChanged(e -> { if (isSelected()) refreshList(true); });
    }

    private Pane build() {
        addSong.getStyleClass().add("primary-button");
        addSong.setOnAction(e -> chooseSong());

        addFolder.setOnAction(e -> chooseFolder());

        // NEW: Wire up the Jamendo button
        downloadJamendo.setOnAction(e -> downloadJamendoSong());

        refresh.setOnAction(e -> refreshList(false));
        cancel.setVisible(false);
        cancel.setManaged(false);
        cancel.setOnAction(e -> { if (running != null) running.cancel(true); });

        banner.getStyleClass().add("banner-error");
        banner.setWrapText(true);
        banner.setVisible(false);
        banner.setManaged(false);

        progress.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(progress, Priority.ALWAYS);
        status.getStyleClass().add("status-label");
        count.getStyleClass().add("status-label");

        TableColumn<SongInfo, String> title = new TableColumn<>("Title");
        title.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().title()));
        title.setPrefWidth(420);
        TableColumn<SongInfo, String> artist = new TableColumn<>("Artist");
        artist.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().artist()));
        artist.setPrefWidth(160);
        TableColumn<SongInfo, String> duration = new TableColumn<>("Duration");
        duration.setCellValueFactory(c -> new SimpleStringProperty(
                String.format("%d:%02d", c.getValue().duration() / 60, c.getValue().duration() % 60)));
        duration.setPrefWidth(90);
        table.getColumns().addAll(List.of(title, artist, duration));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("No songs yet. Use \"Add song...\" or \"Add folder...\" above."));
        VBox.setVgrow(table, Priority.ALWAYS);

        // NEW: Added downloadJamendo to the HBox layout
        HBox buttons = new HBox(10, addSong, addFolder, downloadJamendo, refresh, cancel);
        buttons.setAlignment(Pos.CENTER_LEFT);
        HBox progressRow = new HBox(10, progress, status);
        progressRow.setAlignment(Pos.CENTER_LEFT);

        VBox root = new VBox(10, buttons, banner, progressRow, table, count);
        root.setPadding(new Insets(12));
        return root;
    }

    private void chooseSong() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Add a song");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Audio Files", "*.wav", "*.mp3"));
        File file = chooser.showOpenDialog(stage);
        if (file == null) return;
        Async.withContext(ctx -> runIndexing(ctx.library.addSongTask(file)));
    }

    private void chooseFolder() {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Add every WAV file of a folder");
        File folder = chooser.showDialog(stage);
        if (folder == null) return;
        Async.withContext(ctx -> runIndexing(ctx.library.addFolderTask(folder)));
    }



    /** Indexing can take minutes: progress bar, live message, Cancel button, other tabs locked meanwhile. */
    private void runIndexing(Task<Void> task) {
        running = task;
        Async.INDEXING.set(true);
        setControlsRunning(true);
        progress.progressProperty().bind(task.progressProperty());
        status.textProperty().bind(task.messageProperty());

        Runnable finish = () -> {
            progress.progressProperty().unbind();
            status.textProperty().unbind();
            progress.setProgress(0);
            Async.INDEXING.set(false);
            setControlsRunning(false);
            running = null;
            refreshList(true);
        };
        task.setOnSucceeded(e -> finish.run());
        task.setOnCancelled(e -> { finish.run(); status.setText("Cancelled."); });
        task.setOnFailed(e -> {
            finish.run();
            status.setText("Failed.");
            ErrorDialogs.show(task.getException());
        });
        AppContext.run(task);
    }

    private void setControlsRunning(boolean on) {
        addSong.setDisable(on);
        addFolder.setDisable(on);
        downloadJamendo.setDisable(on); // NEW: Disable Jamendo button while running
        refresh.setDisable(on);
        cancel.setVisible(on);
        cancel.setManaged(on);
    }

    /** @param quiet true for automatic refreshes: show the inline banner instead of a pop-up. */
    private void refreshList(boolean quiet) {
        Task<List<SongInfo>> task = new Task<>() {
            @Override protected List<SongInfo> call() throws Exception {
                return AppContext.get().repository.listSongs();
            }
        };
        task.setOnSucceeded(e -> {
            banner.setVisible(false);
            banner.setManaged(false);
            table.setItems(FXCollections.observableArrayList(task.getValue()));
            count.setText(task.getValue().size() + " song(s) in the library");
        });
        task.setOnFailed(e -> {
            banner.setText(ErrorDialogs.friendly(task.getException()));
            banner.setVisible(true);
            banner.setManaged(true);
            table.getItems().clear();
            count.setText("");
            if (!quiet) ErrorDialogs.show(task.getException());
        });
        AppContext.run(task);
    }
    //  Method to handle the Jamendo download popup

    private void downloadJamendoSong() {
        TextInputDialog dialog = new TextInputDialog("piano"); // Default search term
        dialog.setTitle("Jamendo Bulk Download");
        dialog.setHeaderText("Download 10 songs from Jamendo");
        dialog.setContentText("Search term (e.g., rock, jazz, acoustic):");

        dialog.showAndWait().ifPresent(query -> {
            String apiKey = "9e0b6442";

            try {
                // Try to get the context
                Task<Void> task = AppContext.get().library.addMultipleJamendoTracksTask(query, apiKey, 10);

                downloadJamendo.setText("Downloading...");

                task.setOnFailed(e -> {
                    Throwable ex = task.getException();
                    Alert alert = new Alert(Alert.AlertType.ERROR);
                    alert.setTitle("Download Error");
                    alert.setHeaderText("Could not download tracks");
                    alert.setContentText(ex != null ? ex.getMessage() : "Unknown error");
                    alert.showAndWait();
                    downloadJamendo.setText("Download Jamendo...");
                });

                task.setOnSucceeded(e -> downloadJamendo.setText("Download Jamendo..."));

                runIndexing(task);

            } catch (DatabaseUnavailableException ex) {
                // If the database is down, show the error popup
                Alert alert = new Alert(Alert.AlertType.ERROR);
                alert.setTitle("Database Error");
                alert.setHeaderText("Cannot reach the database");
                alert.setContentText(ex.getMessage());
                alert.showAndWait();
            }
        });
    }
}