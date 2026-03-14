package ru.practicum.moviehub.http;

import com.google.gson.Gson;
import ru.practicum.moviehub.http.ListOfMoviesTypeToken;
import org.junit.jupiter.api.*;
import ru.practicum.moviehub.model.Movie;
import ru.practicum.moviehub.store.MoviesStore;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class MoviesApiTest {

    private static MoviesServer server;
    private static MoviesStore store;
    private static HttpClient client;
    private static final Gson gson = new Gson();

    @BeforeAll
    static void beforeAll() {
        store = new MoviesStore();
        server = new MoviesServer(store, 8080);
        server.start();

        client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .build();
    }

    @BeforeEach
    void beforeEach() {
        store.clear();
    }

    @AfterAll
    static void afterAll() {
        server.stop();
    }

    private HttpResponse<String> send(HttpRequest request) throws Exception {
        return client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private Movie addMovie(String title, int year) throws Exception {

        String json = gson.toJson(new Movie(0, title, year));

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:8080/movies"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();

        HttpResponse<String> response = send(request);

        assertEquals(201, response.statusCode());

        return gson.fromJson(response.body(), Movie.class);
    }

    // GET /movies пустой список
    @Test
    void getMovies_whenEmpty_returnsEmptyArray() throws Exception {

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:8080/movies"))
                .GET()
                .build();

        HttpResponse<String> response = send(request);

        assertEquals(200, response.statusCode());
        assertEquals("application/json; charset=UTF-8",
                response.headers().firstValue("Content-Type").orElse(""));

        List<Movie> movies = gson.fromJson(response.body(),
                new ListOfMoviesTypeToken().getType());

        assertTrue(movies.isEmpty());
    }

    // GET /movies со списком
    @Test
    void getMovies_whenMoviesExist_returnsList() throws Exception {

        addMovie("Matrix", 1999);
        addMovie("Avatar", 2009);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:8080/movies"))
                .GET()
                .build();

        HttpResponse<String> response = send(request);

        List<Movie> movies = gson.fromJson(response.body(),
                new ListOfMoviesTypeToken().getType());

        assertEquals(2, movies.size());
    }

    // POST /movies успешный
    @Test
    void postMovies_whenValid_returns201() throws Exception {

        Movie created = addMovie("Interstellar", 2014);

        assertEquals("Interstellar", created.getTitle());
        assertEquals(2014, created.getYear());
        assertTrue(created.getId() > 0);
    }

    // POST /movies пустой title
    @Test
    void postMovies_whenTitleEmpty_returns422() throws Exception {

        String json = "{\"title\":\"\",\"year\":2000}";

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:8080/movies"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();

        HttpResponse<String> response = send(request);

        assertEquals(422, response.statusCode());
        assertTrue(response.body().contains("название не должно быть пустым"));
    }

    // POST длинный title
    @Test
    void postMovies_whenTitleTooLong_returns422() throws Exception {

        String longTitle = "A".repeat(101);

        String json = gson.toJson(new Movie(0, longTitle, 2000));

        HttpResponse<String> response = send(HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:8080/movies"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build());

        assertEquals(422, response.statusCode());
    }

    // POST неверный год
    @Test
    void postMovies_whenYearInvalid_returns422() throws Exception {

        String json = gson.toJson(new Movie(0, "Film", 1800));

        HttpResponse<String> response = send(HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:8080/movies"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build());

        assertEquals(422, response.statusCode());
        assertTrue(response.body().contains("год должен быть"));
    }

    // POST неверный Content-Type
    @Test
    void postMovies_whenContentTypeInvalid_returns415() throws Exception {

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:8080/movies"))
                .header("Content-Type", "text/plain")
                .POST(HttpRequest.BodyPublishers.ofString("test"))
                .build();

        HttpResponse<String> response = send(request);

        assertEquals(415, response.statusCode());
    }

    // POST некорректный JSON
    @Test
    void postMovies_whenJsonInvalid_returns422() throws Exception {

        String json = "{invalid json}";

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:8080/movies"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();

        HttpResponse<String> response = send(request);

        assertEquals(422, response.statusCode());
    }

    // GET movie по id
    @Test
    void getMovieById_whenExists_returnsMovie() throws Exception {

        Movie created = addMovie("Matrix", 1999);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:8080/movies/" + created.getId()))
                .GET()
                .build();

        HttpResponse<String> response = send(request);

        Movie movie = gson.fromJson(response.body(), Movie.class);

        assertEquals(200, response.statusCode());
        assertEquals(created.getId(), movie.getId());
    }

    // GET movie не найден
    @Test
    void getMovieById_whenNotFound_returns404() throws Exception {

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:8080/movies/999"))
                .GET()
                .build();

        HttpResponse<String> response = send(request);

        assertEquals(404, response.statusCode());
    }

    // GET id не число
    @Test
    void getMovieById_whenIdNotNumber_returns400() throws Exception {

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:8080/movies/abc"))
                .GET()
                .build();

        HttpResponse<String> response = send(request);

        assertEquals(400, response.statusCode());
    }

    // DELETE успешный
    @Test
    void deleteMovie_whenExists_returns204() throws Exception {

        Movie created = addMovie("Avatar", 2009);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:8080/movies/" + created.getId()))
                .DELETE()
                .build();

        HttpResponse<String> response = send(request);

        assertEquals(204, response.statusCode());
    }

    // DELETE не найден
    @Test
    void deleteMovie_whenNotFound_returns404() throws Exception {

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:8080/movies/999"))
                .DELETE()
                .build();

        HttpResponse<String> response = send(request);

        assertEquals(404, response.statusCode());
    }

    // DELETE id не число
    @Test
    void deleteMovie_whenIdInvalid_returns400() throws Exception {

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:8080/movies/abc"))
                .DELETE()
                .build();

        HttpResponse<String> response = send(request);

        assertEquals(400, response.statusCode());
    }

    // фильтр по году
    @Test
    void getMoviesByYear_whenExists_returnsMovies() throws Exception {

        addMovie("Film1", 2020);
        addMovie("Film2", 2020);
        addMovie("Film3", 2021);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:8080/movies?year=2020"))
                .GET()
                .build();

        HttpResponse<String> response = send(request);

        List<Movie> movies = gson.fromJson(response.body(),
                new ListOfMoviesTypeToken().getType());

        assertEquals(2, movies.size());
    }

    // фильтр пустой
    @Test
    void getMoviesByYear_whenNoMovies_returnsEmptyList() throws Exception {

        addMovie("Film1", 2020);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:8080/movies?year=1999"))
                .GET()
                .build();

        HttpResponse<String> response = send(request);

        List<Movie> movies = gson.fromJson(response.body(),
                new ListOfMoviesTypeToken().getType());

        assertTrue(movies.isEmpty());
    }

    // фильтр неверный год
    @Test
    void getMoviesByYear_whenInvalidYear_returns400() throws Exception {

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:8080/movies?year=abc"))
                .GET()
                .build();

        HttpResponse<String> response = send(request);

        assertEquals(400, response.statusCode());
    }

    // неподдерживаемый метод
    @Test
    void unsupportedMethod_returns405() throws Exception {

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:8080/movies"))
                .method("PUT", HttpRequest.BodyPublishers.noBody())
                .build();

        HttpResponse<String> response = send(request);

        assertEquals(405, response.statusCode());
    }
}