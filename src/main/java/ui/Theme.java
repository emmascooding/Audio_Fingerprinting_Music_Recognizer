package ui;

import javafx.scene.image.Image;
import javafx.stage.Stage;

/** Loads style.css and the icon once, so every window and dialog looks the same. */
final class Theme {

    private Theme() { }

    static String url() {
        return Theme.class.getResource("/style.css").toExternalForm();
    }

    static void applyIcon(Stage stage) {
        var in = Theme.class.getResourceAsStream("/icon.png");
        if (in != null) stage.getIcons().add(new Image(in));
    }
}
