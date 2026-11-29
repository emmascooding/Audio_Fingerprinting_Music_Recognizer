package ui;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.TabPane;
import javafx.stage.Stage;

public class MainApp extends Application {

    @Override
    public void start(Stage stage) {
        // Safety net: an exception nobody caught still ends as a message, not a silent freeze.
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> Platform.runLater(() -> ErrorDialogs.show(e)));

        TabPane tabs = new TabPane();
        LibraryTab library = new LibraryTab(stage);
        RecognizeTab recognize = new RecognizeTab(stage, () -> tabs.getSelectionModel().select(library));
        RobustnessLabTab lab = new RobustnessLabTab(stage);
        tabs.getTabs().addAll(recognize, library, lab);

        Scene scene = new Scene(tabs, 1100, 680);
        scene.getStylesheets().add(Theme.url());
        stage.setTitle("Music Recognizer");
        stage.setMinWidth(900);
        stage.setMinHeight(560);
        Theme.applyIcon(stage);
        stage.setScene(scene);
        stage.show();
    }

    @Override
    public void stop() {
        AppContext.shutdown();           // closes the DB connection and the worker thread
    }

    public static void main(String[] args) {
        launch(args);
    }
}
