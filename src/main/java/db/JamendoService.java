package db;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

public class JamendoService {
    private final String clientId;

    public JamendoService(String clientId) {
        this.clientId = clientId;
    }

    // Downloads an MP3 and returns a temporary File
    public File downloadTrack(String trackId) throws Exception {
        // 1. Call Jamendo API
        String apiUrl = "https://api.jamendo.com/v3.0/tracks/?client_id=" + clientId
                + "&format=json&id=" + trackId + "&audiodlformat=mp32";

        HttpClient client = HttpClient.newHttpClient();
        HttpRequest request = HttpRequest.newBuilder().uri(URI.create(apiUrl)).build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

        // 2. Parse JSON
        JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
        JsonArray results = json.getAsJsonArray("results");

        if (results.isEmpty()) {
            throw new RuntimeException("Track not found.");
        }

        JsonObject track = results.get(0).getAsJsonObject();
        boolean allowed = track.get("audiodownload_allowed").getAsBoolean();
        String downloadUrl = track.get("audiodownload").getAsString();

        if (!allowed) {
            throw new RuntimeException("Artist does not allow downloads.");
        }

        // 3. Download MP3
        Path tempFile = Files.createTempFile("jamendo_", ".mp3");
        HttpRequest downloadRequest = HttpRequest.newBuilder().uri(URI.create(downloadUrl)).build();
        client.send(downloadRequest, HttpResponse.BodyHandlers.ofFile(tempFile));

        return tempFile.toFile();
    }


    public List<JamendoTrack> searchTracks(String query, int limit) throws Exception {
        String apiUrl = "https://api.jamendo.com/v3.0/tracks/?client_id=" + clientId
                + "&format=json&limit=" + limit + "&search=" + query + "&audiodlformat=mp32";

        HttpClient client = HttpClient.newHttpClient();
        HttpRequest request = HttpRequest.newBuilder().uri(URI.create(apiUrl)).build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

        JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
        JsonArray results = json.getAsJsonArray("results");

        List<JamendoTrack> tracks = new ArrayList<>();
        for (int i = 0; i < results.size(); i++) {
            JsonObject track = results.get(i).getAsJsonObject();
            if (track.get("audiodownload_allowed").getAsBoolean()) {
                tracks.add(new JamendoTrack(
                        track.get("id").getAsString(),
                        track.get("name").getAsString(),
                        track.get("artist_name").getAsString()
                ));
            }
        }
        return tracks;
    }
}
record JamendoTrack(String id, String title, String artist) {}