package ru.practicum.moviehub.http;

import com.sun.net.httpserver.HttpExchange;
import ru.practicum.moviehub.api.ErrorResponse;
import ru.practicum.moviehub.model.Movie;
import ru.practicum.moviehub.store.MoviesStore;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Year;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class MoviesHandler extends BaseHttpHandler {

    private final MoviesStore store;

    public MoviesHandler(MoviesStore store) {
        this.store = store;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        String httpMethod = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();

        if (path.equals("/movies")) {

            switch (httpMethod) {

                case "GET":
                    handleGetAll(exchange);
                    break;

                case "POST":
                    handleAdd(exchange);
                    break;

                default:
                    sendError(exchange, 405, "Метод не разрешён");
            }

            return;
        }

        if (path.startsWith("/movies/")) {

            String idPart = path.substring("/movies/".length());

            int id;

            try {
                id = Integer.parseInt(idPart);
            } catch (NumberFormatException e) {
                sendError(exchange, 400, "Некорректный ID");
                return;
            }

            switch (httpMethod) {

                case "GET":
                    handleGetById(exchange, id);
                    break;

                case "DELETE":
                    handleDelete(exchange, id);
                    break;

                default:
                    sendError(exchange, 405, "Метод не разрешён");
            }

            return;
        }

        sendError(exchange, 404, "Ресурс не найден");
    }

    private void handleGetAll(HttpExchange exchange) throws IOException {

        String query = exchange.getRequestURI().getQuery();

        if (query != null) {
            String[] params = query.split("&");
            for (String param : params) {
                if (param.startsWith("year=")) {
                    String value = param.substring("year=".length());
                    int year;
                    try {
                        year = Integer.parseInt(value);
                    } catch (NumberFormatException e) {
                        sendError(exchange, 400, "Некорректный параметр запроса — 'year'");
                        return;
                    }

                    sendJson(exchange, 200, store.getByYear(year));
                    return;
                }
            }
        }

        sendJson(exchange, 200, store.getAll());
    }

    private void handleAdd(HttpExchange exchange) throws IOException {

        String contentType = exchange.getRequestHeaders().getFirst("Content-Type");

        if (contentType == null || !contentType.contains("application/json")) {
            sendError(exchange, 415, "Неподдерживаемый тип содержимого");
            return;
        }

        Movie movie;

        try {

            movie = gson.fromJson(
                    new InputStreamReader(exchange.getRequestBody(), StandardCharsets.UTF_8),
                    Movie.class
            );

            if (movie == null) {
                sendError(exchange, 422, "Ошибка валидации");
                return;
            }

        } catch (Exception e) {

            sendError(exchange, 422, "Ошибка валидации");
            return;
        }

        List<String> errors = validate(movie);

        if (!errors.isEmpty()) {

            sendError(exchange, 422,
                    new ErrorResponse("Ошибка валидации", errors));

            return;
        }

        Movie created = store.add(movie);

        sendJson(exchange, 201, created);
    }

    private void handleGetById(HttpExchange exchange, int id) throws IOException {

        Optional<Movie> movie = store.getById(id);

        if (movie.isEmpty()) {
            sendError(exchange, 404, String.format("Фильм c id=%d не найден", id));
            return;
        }

        sendJson(exchange, 200, movie.get());
    }

    private void handleDelete(HttpExchange exchange, int id) throws IOException {

        boolean deleted = store.delete(id);

        if (!deleted) {
            sendError(exchange, 404, String.format("Фильм c id=%d не найден", id));
            return;
        }

        sendNoContent(exchange);
    }

    private List<String> validate(Movie movie) {
        List<String> errors = new ArrayList<>();
        String title = movie.getTitle();

        if (title == null || title.trim().isEmpty()) {
            errors.add("название не должно быть пустым");
        } else if (title.length() > 100) {
            errors.add("название не должно быть длиннее 100 символов");
        }

        int currentYear = Year.now().getValue();
        if (movie.getYear() < 1888 || movie.getYear() > currentYear + 1) {
            errors.add(String.format("год должен быть между 1888 и %d", currentYear + 1));
        }

        return errors;
    }
}