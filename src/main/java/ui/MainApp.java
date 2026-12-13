package ui;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.TabPane;
import javafx.stage.Stage;

public class MainApp extends Application {

    @Override
    public void start(Stage stage) {
        TabPane tabs = new TabPane();
        LibraryTab library = new LibraryTab(stage);
        RecognizeTab recognize = new RecognizeTab(stage,
                () -> tabs.getSelectionModel().select(library));
        tabs.getTabs().addAll(recognize, library, new RobustnessLabTab(stage));

        Scene scene = new Scene(tabs, 1100, 700);
        scene.getStylesheets().add(Theme.url());
        Theme.applyIcon(stage);
        stage.setTitle("Music Recognizer");
        stage.setScene(scene);
        stage.show();
    }

    @Override
    public void stop() {
        AppContext.shutdown();
    }

    public static void main(String[] args) {
        launch(args);
    }
}