package com.acme.voting.app.web;

import com.acme.voting.domain.model.Candidate;
import com.acme.voting.domain.service.ResultsService;
import com.acme.voting.domain.service.VotingService;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;

/**
 * Servidor HTTP do painel de apuração, usando só o servidor embutido do JDK.
 *
 * <pre>
 * GET  /api/municipios?cadeiras=9        resumo de todos os municípios (mapa)
 * GET  /api/municipios/{nome}?cadeiras=9 resultado completo de um município
 * POST /api/votos                        {"numero":10001,"municipio":"Gramado","votos":120}
 * GET  /                                 painel (arquivos estáticos de /web)
 * </pre>
 *
 * As requisições são atendidas uma por vez (executor padrão do
 * {@link HttpServer}), então os repositórios em memória não precisam de
 * sincronização.
 */
public final class WebServer {

    static final int DEFAULT_SEATS = 9;
    static final int MAX_SEATS = 55;
    static final int MAX_VOTES_PER_REQUEST = 1_000_000;
    private static final int MAX_BODY_BYTES = 4 * 1024;
    private static final String MUNICIPALITIES = "/api/municipios";

    private static final Map<String, String> STATIC_FILES = Map.of(
            "/", "index.html",
            "/index.html", "index.html",
            "/app.js", "app.js",
            "/styles.css", "styles.css",
            "/rs-municipios.json", "rs-municipios.json");

    private static final Logger log = LoggerFactory.getLogger(WebServer.class);

    private final HttpServer server;
    private final VotingService votingService;
    private final ResultsService resultsService;

    private WebServer(HttpServer server, VotingService votingService, ResultsService resultsService) {
        this.server = server;
        this.votingService = votingService;
        this.resultsService = resultsService;
        server.createContext("/api/", this::handleApi);
        server.createContext("/", this::handleStatic);
    }

    /** Sobe o servidor na porta informada (0 escolhe uma porta livre). */
    public static WebServer start(int port, VotingService votingService, ResultsService resultsService)
            throws IOException {
        HttpServer http = HttpServer.create(new InetSocketAddress(port), 0);
        WebServer web = new WebServer(http, votingService, resultsService);
        http.start();
        log.info("Painel disponível em http://localhost:{}/", web.port());
        return web;
    }

    public int port() {
        return server.getAddress().getPort();
    }

    public void stop() {
        server.stop(0);
    }

    private void handleApi(HttpExchange exchange) throws IOException {
        try {
            String path = exchange.getRequestURI().getPath();
            String method = exchange.getRequestMethod();
            if (path.equals(MUNICIPALITIES) || path.equals(MUNICIPALITIES + "/")) {
                requireMethod(method, "GET");
                int seats = seats(exchange);
                sendJson(exchange, 200, ResultsJson.summaries(resultsService.allResults(seats)));
            } else if (path.startsWith(MUNICIPALITIES + "/")) {
                requireMethod(method, "GET");
                String name = path.substring(MUNICIPALITIES.length() + 1);
                sendMunicipality(exchange, 200, name, seats(exchange));
            } else if (path.equals("/api/votos")) {
                requireMethod(method, "POST");
                addVotes(exchange);
            } else {
                throw new ApiError(404, "Rota não encontrada.");
            }
        } catch (ApiError e) {
            sendError(exchange, e.status, e.getMessage());
        } catch (RuntimeException e) {
            log.error("Erro inesperado em {}", exchange.getRequestURI(), e);
            sendError(exchange, 500, "Erro interno.");
        } finally {
            exchange.close();
        }
    }

    private void addVotes(HttpExchange exchange) throws IOException {
        Map<String, String> body;
        try {
            body = Json.parseFlatObject(readBody(exchange));
        } catch (IllegalArgumentException e) {
            throw new ApiError(400, "JSON inválido: " + e.getMessage());
        }

        int number = intField(body, "numero", 1, Integer.MAX_VALUE);
        int votes = intField(body, "votos", 1, MAX_VOTES_PER_REQUEST);
        String municipality = Optional.ofNullable(body.get("municipio")).map(String::strip).orElse("");
        if (municipality.isEmpty() || municipality.length() > 100) {
            throw new ApiError(400, "Campo 'municipio' é obrigatório (até 100 caracteres).");
        }

        Candidate candidate = votingService.getCandidateByNumberAndMunicipality(number, municipality)
                .orElseThrow(() -> new ApiError(404,
                        "Candidato " + number + " não encontrado em " + municipality + "."));
        votingService.addVotes(candidate.getNumber(), candidate.getMunicipality(), votes);
        log.info("+{} votos para {} ({})", votes, candidate.getName(), municipality);
        sendMunicipality(exchange, 200, municipality, seats(exchange));
    }

    private void sendMunicipality(HttpExchange exchange, int status, String name, int seats) throws IOException {
        String json = resultsService.resultFor(name, seats)
                .map(ResultsJson::detail)
                .orElseThrow(() -> new ApiError(404, "Município " + name + " não encontrado."));
        sendJson(exchange, status, json);
    }

    private void handleStatic(HttpExchange exchange) throws IOException {
        try {
            String file = STATIC_FILES.get(exchange.getRequestURI().getPath());
            if (!exchange.getRequestMethod().equals("GET") || file == null) {
                sendText(exchange, 404, "text/plain; charset=utf-8", "Não encontrado.");
                return;
            }
            try (InputStream in = WebServer.class.getResourceAsStream("/web/" + file)) {
                if (in == null) {
                    sendText(exchange, 404, "text/plain; charset=utf-8", "Não encontrado.");
                    return;
                }
                exchange.getResponseHeaders().set("Cache-Control", "no-cache");
                send(exchange, 200, contentType(file), in.readAllBytes());
            }
        } finally {
            exchange.close();
        }
    }

    private static String readBody(HttpExchange exchange) throws IOException {
        try (InputStream in = exchange.getRequestBody()) {
            byte[] bytes = in.readNBytes(MAX_BODY_BYTES + 1);
            if (bytes.length > MAX_BODY_BYTES) throw new ApiError(413, "Corpo da requisição muito grande.");
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    private static int seats(HttpExchange exchange) {
        String query = exchange.getRequestURI().getRawQuery();
        if (query == null) return DEFAULT_SEATS;
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && pair.substring(0, eq).equals("cadeiras")) {
                String value = URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
                return parseInt("cadeiras", value, 1, MAX_SEATS);
            }
        }
        return DEFAULT_SEATS;
    }

    private static int intField(Map<String, String> body, String field, int min, int max) {
        String value = body.get(field);
        if (value == null) throw new ApiError(400, "Campo '" + field + "' é obrigatório.");
        return parseInt(field, value, min, max);
    }

    private static int parseInt(String field, String value, int min, int max) {
        try {
            int parsed = Integer.parseInt(value.strip());
            if (parsed >= min && parsed <= max) return parsed;
        } catch (NumberFormatException ignored) {
            // cai na mensagem abaixo
        }
        throw new ApiError(400, "Campo '" + field + "' deve ser um inteiro entre " + min + " e " + max + ".");
    }

    private static void requireMethod(String actual, String expected) {
        if (!actual.equals(expected)) throw new ApiError(405, "Use " + expected + " nesta rota.");
    }

    private static String contentType(String file) {
        if (file.endsWith(".html")) return "text/html; charset=utf-8";
        if (file.endsWith(".css")) return "text/css; charset=utf-8";
        if (file.endsWith(".js")) return "text/javascript; charset=utf-8";
        return "application/json; charset=utf-8";
    }

    private static void sendError(HttpExchange exchange, int status, String message) throws IOException {
        sendJson(exchange, status, "{\"erro\":" + Json.quote(message) + "}");
    }

    private static void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        sendText(exchange, status, "application/json; charset=utf-8", json);
    }

    private static void sendText(HttpExchange exchange, int status, String type, String body) throws IOException {
        send(exchange, status, type, body.getBytes(StandardCharsets.UTF_8));
    }

    private static void send(HttpExchange exchange, int status, String type, byte[] body) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", type);
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.sendResponseHeaders(status, body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }

    /** Erro de requisição com status HTTP; vira {@code {"erro": "..."}}. */
    private static final class ApiError extends RuntimeException {
        private static final long serialVersionUID = 1L;
        private final int status;

        ApiError(int status, String message) {
            super(message);
            this.status = status;
        }
    }
}
