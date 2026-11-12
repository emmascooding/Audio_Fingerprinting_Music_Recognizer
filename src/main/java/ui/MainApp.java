package ui;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

public class MainApp extends Application {

    @Override
    public void start(Stage stage) {
        TabPane tabs = new TabPane(
                tab("Recognize"),
                tab("Library"),
                tab("Robustness Lab"));

        stage.setTitle("Music Recognizer");
        stage.setScene(new Scene(tabs, 960, 560));
        stage.show();
    }

    private Tab tab(String title) {
        Tab t = new Tab(title, new StackPane(new Label(title + " (coming soon)")));
        t.setClosable(false);
        return t;
    }

    public static void main(String[] args) {
        launch(args);
    }
}