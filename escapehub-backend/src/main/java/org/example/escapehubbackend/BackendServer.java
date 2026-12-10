 package org.example.escapehubbackend;

import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
// NEW imports
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import org.example.escapehubbackend.mission.MissionDefinition;
import org.example.escapehubbackend.mission.MissionDefinitionLoader;
import tools.jackson.databind.json.JsonMapper;


public class BackendServer {

    private static final Path FRONTEND_FOLDER = findFrontendFolder();

    private static Path findFrontendFolder() {
        Path workingDirectory = Path.of("").toAbsolutePath().normalize();

        Path[] possibleFolders = {
                workingDirectory.resolve("src/main/resources/static"),
                workingDirectory.resolve("escapehub-backend/src/main/resources/static"),
                Path.of("C:/Users/jarof/IdeaProjects/escapehub/escapehub-backend/src/main/resources/static")
        };

        for (Path folder : possibleFolders) {
            if (Files.isDirectory(folder)) {
                return folder.toAbsolutePath().normalize();
            }
        }

        throw new IllegalStateException(
                "Frontend folder not found! Checked: "
                        + java.util.Arrays.toString(possibleFolders)
        );
    }

    private static final Path PROJECT_FOLDER = Path.of(
            "C:/Users/jarof/IdeaProjects/escapehub"
    );

    // NEW fields (in-memory data, lost on restart)
    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final MissionDefinitionLoader LOADER = new MissionDefinitionLoader(MAPPER);
    private static final Map<String, Map<String, Object>> USERS = new LinkedHashMap<>(), TEAMS = new LinkedHashMap<>(), SESSIONS = new LinkedHashMap<>();
    private static final List<Map<String, Object>> DIARY = new ArrayList<>();
    private static long nextId = 1;

    public static void main(String[] args) throws IOException {

        // Create one server
        HttpServer server = HttpServer.create(
                new InetSocketAddress(8080), 0
        );

        // Frontend
        server.createContext("/", exchange -> {

            String path = exchange.getRequestURI().getPath();

            if (path.equals("/")) {
                path = "/index.html";
            }

            Path file = FRONTEND_FOLDER.resolve(
                    path.substring(1)
            ).normalize();

            if (!file.startsWith(FRONTEND_FOLDER)
                    || !Files.exists(file)
                    || Files.isDirectory(file)) {

                sendResponse(exchange, 404,
                        "File not found", "text/plain");
                return;
            }

            String type = "text/plain";

            if (path.endsWith(".html")) {
                type = "text/html";
            } else if (path.endsWith(".css")) {
                type = "text/css";
            } else if (path.endsWith(".js")) {
                type = "text/javascript";
            }

            byte[] content = Files.readAllBytes(file);

            exchange.getResponseHeaders().set(
                    "Content-Type", type + "; charset=UTF-8"
            );

            exchange.sendResponseHeaders(200, content.length);

            try (OutputStream output = exchange.getResponseBody()) {
                output.write(content);
            }
        });

        // Backend test
        server.createContext("/api/test", exchange -> {

            if (!handleCors(exchange)) return;

            String response =
                    "{\"status\":\"success\",\"message\":\"Backend connected!\"}";

            sendResponse(exchange, 200, response, "application/json");
        });

        // Search
        server.createContext("/api/search", exchange -> {

            if (!handleCors(exchange)) return;

            String query = "";
            String request = exchange.getRequestURI().getRawQuery();

            if (request != null && request.startsWith("query=")) {
                query = URLDecoder.decode(
                        request.substring(6),
                        StandardCharsets.UTF_8
                );
            }

            String response =
                    "{\"message\":\"Escape Hub search is ready.\"}";

            sendResponse(exchange, 200, response, "application/json");
        });

        // Git information
        server.createContext("/actuator/info", exchange -> {

            if (!handleCors(exchange)) return;

            String version = getGitInfo(
                    "rev-parse", "--short", "HEAD"
            );

            String branch = getGitInfo(
                    "branch", "--show-current"
            );

            String message = getGitInfo(
                    "log", "-1", "--pretty=%s"
            );

            String date = getGitInfo(
                    "log", "-1", "--date=short", "--pretty=%cd"
            );

            String response =
                    "{\"app\":{" +
                            "\"version\":\"" + escapeJson(version) + "\"," +
                            "\"commit\":\"" + escapeJson(branch) + "\"," +
                            "\"message\":\"" + escapeJson(message) + "\"," +
                            "\"date\":\"" + escapeJson(date) + "\"" +
                            "}}";

            sendResponse(exchange, 200, response, "application/json");
        });

        // NEW: Missions: /api/missions and /api/missions/{id}/puzzles
        server.createContext("/api/missions", exchange -> {
            if (!handleCors(exchange)) return;
            String[] p = exchange.getRequestURI().getPath().split("/");
            List<Object> out = new ArrayList<>();
            for (MissionDefinition m : LOADER.findAll()) {
                if (p.length == 3) {
                    out.add(obj("id", m.missionId(), "title", m.title(), "description", Objects.toString(m.description(), "")));
                } else if (p.length == 5 && p[3].equals(String.valueOf(m.missionId()))) {
                    List<MissionDefinition.EvidenceDefinition> ev = m.evidence() != null ? m.evidence() : List.of();
                    Map<String, String> rewards = new HashMap<>(), evidenceMap = new LinkedHashMap<>();
                    m.puzzles().forEach(pz -> { if (pz.rewardEvidenceId() != null) rewards.put(pz.id(), pz.rewardEvidenceId()); });
                    ev.forEach(e -> evidenceMap.put(e.id(), e.content()));
                    for (var pz : m.puzzles()) {
                        List<String> req = new ArrayList<>();
                        if (pz.unlockRule() != null && pz.unlockRule().requiredSolvedPuzzles() != null)
                            pz.unlockRule().requiredSolvedPuzzles().forEach(r -> { if (rewards.containsKey(r)) req.add(rewards.get(r)); });
                        out.add(obj("id", pz.id(), "code", pz.id(), "title", Objects.toString(pz.title(), pz.id()),
                                "type", Objects.toString(pz.type(), "EXTERNAL_API").toUpperCase(),
                                "prompt", Objects.toString(pz.prompt(), ""), "requiredClues", req,
                                "clues", ev.stream().filter(e -> e.unlockedByDefault() && Objects.equals(e.pathId(), pz.pathId()))
                                        .map(MissionDefinition.EvidenceDefinition::content).toList(),
                                "evidenceMap", evidenceMap, "mode", "SOLO", "teamSize", 1));
                    }
                }
            }
            reply(exchange, 200, out);
        });

        // NEW: auth, teams, sessions, puzzle attempts and diary
        server.createContext("/api", BackendServer::api);

        // Start server
        server.start();

        System.out.println("Escape Hub is running!");
        System.out.println("Frontend: http://localhost:8080");
        System.out.println("Backend: http://localhost:8080/api/test");
        System.out.println("Search: http://localhost:8080/api/search?query=test");
        System.out.println("Git information: http://localhost:8080/actuator/info");
    }

    // NEW: one handler for everything else under /api (same origin as the frontend, so no CORS needed)
    @SuppressWarnings("unchecked")
    private static synchronized void api(HttpExchange ex) throws IOException {
        try {
            String path = ex.getRequestURI().getPath(), method = ex.getRequestMethod();
            String[] p = path.split("/");
            Map<String, Object> b = new HashMap<>();
            if (method.equals("POST")) b = MAPPER.readValue(ex.getRequestBody(), Map.class);
            // POST /api/auth/login and /api/auth/register
            if (path.matches("/api/auth/(login|register)")) {
                boolean reg = path.endsWith("register");
                String name = text(b, reg ? "name" : "email");
                Map<String, Object> u = USERS.get(name.toLowerCase());
                if (reg ? u != null : u == null || !u.get("pass").equals(text(b, "pass"))) {
                    reply(ex, 401, obj("message", reg ? "Username already taken." : "Wrong username or password."));
                    return;
                }
                if (reg) USERS.put(name.toLowerCase(), u = obj("userId", nextId++, "username", name, "email", name, "pass", text(b, "pass")));
                reply(ex, 200, obj("userId", u.get("userId"), "username", u.get("username"), "email", u.get("email")));
                return;
            }
            // POST /api/teams/create and /api/teams/join-by-name
            if (path.matches("/api/teams/(create|join-by-name)")) {
                boolean create = path.endsWith("create");
                String name = text(b, create ? "name" : "teamName");
                Object uid = b.get(create ? "creatorId" : "userId");
                Map<String, Object> team = TEAMS.get(name.toLowerCase());
                if (create == (team != null)) {
                    reply(ex, 409, obj("message", create ? "Team name already taken." : "Team not found."));
                    return;
                }
                if (create) TEAMS.put(name.toLowerCase(), team = obj("id", nextId++, "name", name, "members", new ArrayList<Map<String, Object>>()));
                List<Map<String, Object>> members = (List<Map<String, Object>>) team.get("members");
                if (members.stream().noneMatch(m -> m.get("userId").toString().equals(uid.toString())))
                    members.add(obj("userId", uid, "role", "MEMBER", "username", USERS.values().stream()
                            .filter(u -> u.get("userId").toString().equals(uid.toString()))
                            .map(u -> (String) u.get("username")).findFirst().orElse("Player " + uid)));
                reply(ex, 200, team);
                return;
            }
            // POST /api/sessions/start
            if (path.equals("/api/sessions/start")) {
                Object tid = b.get("teamId"), mid = b.get("missionId");
                Map<String, Object> s = SESSIONS.values().stream()
                        .filter(x -> x.get("teamId").equals(tid) && x.get("missionId").equals(mid)).findFirst().orElse(null);
                if (s == null) SESSIONS.put(String.valueOf(nextId), s = obj("id", nextId++, "teamId", tid, "missionId", mid,
                        "status", "IN_PROGRESS", "solvedPuzzles", new ArrayList<String>(), "unlockedEvidence", new ArrayList<String>(),
                        "collaborativeContributions", new ArrayList<String>(), "startedAt", Instant.now().toString(),
                        "completedAt", null, "completionTimeSeconds", null));
                reply(ex, 200, s);
                return;
            }
            // GET /api/sessions/{id} and POST /api/sessions/{id}/puzzles/{pid}/attempt
            if (p.length >= 4 && p[2].equals("sessions") && SESSIONS.containsKey(p[3])) {
                Map<String, Object> s = SESSIONS.get(p[3]);
                if (p.length == 4) {
                    reply(ex, 200, s);
                    return;
                }
                MissionDefinition m = LOADER.findByMissionId(Long.valueOf(s.get("missionId").toString())).orElseThrow();
                var pz = m.puzzles().stream().filter(x -> x.id().equals(p[5])).findFirst().orElseThrow();
                List<String> solved = (List<String>) s.get("solvedPuzzles");
                List<String> req = pz.unlockRule() != null && pz.unlockRule().requiredSolvedPuzzles() != null
                        ? pz.unlockRule().requiredSolvedPuzzles() : List.of();
                String rule = Objects.toString(pz.validationRule(), "");
                if (solved.contains(pz.id())) {
                    reply(ex, 200, obj("solved", true, "alreadySolved", true));
                } else if (!solved.containsAll(req)) {
                    reply(ex, 403, obj("message", "This puzzle is locked. Solve the required stages first."));
                } else if (!text(b, "answer").equalsIgnoreCase(rule.substring(rule.indexOf(':') + 1).trim())) {
                    reply(ex, 200, obj("solved", false, "message", "Incorrect answer. Try again."));
                } else {
                    solved.add(pz.id());
                    if (pz.rewardEvidenceId() != null) ((List<String>) s.get("unlockedEvidence")).add(pz.rewardEvidenceId());
                    boolean done = pz.id().equals(m.escapeCondition().finalPuzzleId());
                    if (done) {
                        s.put("status", "COMPLETED");
                        s.put("completedAt", Instant.now().toString());
                        s.put("completionTimeSeconds", Duration.between(Instant.parse((String) s.get("startedAt")), Instant.now()).getSeconds());
                    }
                    reply(ex, 200, obj("solved", true, "revealedClue", pz.rewardEvidenceId(), "missionComplete", done));
                }
                return;
            }
            // GET /api/diary/team/{id}, POST /api/diary, DELETE /api/diary/{id}
            if (p.length >= 3 && p[2].equals("diary")) {
                if (method.equals("POST")) DIARY.add(obj("id", nextId++, "teamId", b.get("teamId"), "authorName", text(b, "authorName"),
                        "content", text(b, "content"), "createdAt", Instant.now().toString()));
                if (method.equals("DELETE")) DIARY.removeIf(d -> d.get("id").toString().equals(p[3]));
                reply(ex, 200, method.equals("GET")
                        ? DIARY.stream().filter(d -> d.get("teamId").toString().equals(p[4])).toList() : obj("ok", true));
                return;
            }
            // GET /api/books/investigate?query=... (Open Library)
            if (path.equals("/api/books/investigate")) {
                String rq = ex.getRequestURI().getRawQuery();
                String q = rq != null && rq.startsWith("query=") ? URLDecoder.decode(rq.substring(6), StandardCharsets.UTF_8) : "";
                HttpResponse<String> r = HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(
                                "https://openlibrary.org/search.json?limit=1&q=" + URLEncoder.encode(q, StandardCharsets.UTF_8))).build(),
                        HttpResponse.BodyHandlers.ofString());
                Map<String, Object> res = MAPPER.readValue(r.body(), Map.class);
                List<Map<String, Object>> docs = (List<Map<String, Object>>) res.get("docs");
                if (docs == null || docs.isEmpty()) {
                    reply(ex, 200, obj("found", false, "message", "No results found."));
                } else {
                    Map<String, Object> d = docs.get(0);
                    reply(ex, 200, obj("found", true, "source", "Open Library", "book", obj("title", d.get("title"),
                            "firstPublishYear", d.get("first_publish_year"), "authorNames", d.get("author_name"))));
                }
                return;
            }
            reply(ex, 404, obj("message", "Unknown endpoint."));
        } catch (Exception e) {
            e.printStackTrace();
            reply(ex, 500, obj("message", "Server error: " + e));
        }
    }

    // NEW: JSON helpers (obj allows null values, unlike Map.of)
    private static Map<String, Object> obj(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    private static String text(Map<String, Object> b, String key) {
        return Objects.toString(b.get(key), "").trim();
    }

    private static void reply(HttpExchange ex, int status, Object data) throws IOException {
        sendResponse(ex, status, MAPPER.writeValueAsString(data), "application/json");
    }

    // Get Git information
    private static String getGitInfo(String... command) {

        try {
            String[] fullCommand = new String[command.length + 3];

            fullCommand[0] = "git";
            fullCommand[1] = "-C";
            fullCommand[2] = PROJECT_FOLDER.toString();

            System.arraycopy(command, 0, fullCommand, 3, command.length);

            Process process = new ProcessBuilder(fullCommand)
                    .redirectErrorStream(true)
                    .start();

            boolean finished = process.waitFor(5, TimeUnit.SECONDS);

            if (!finished) {
                process.destroyForcibly();
                return "unknown";
            }

            String result = new String(
                    process.getInputStream().readAllBytes(),
                    StandardCharsets.UTF_8
            ).trim();

            if (process.exitValue() != 0 || result.isEmpty()) {
                return "unknown";
            }

            return result;

        } catch (Exception e) {
            return "unknown";
        }
    }

    // Make text safe for JSON
    private static String escapeJson(String text) {

        return text.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }

    // Handle frontend/backend communication
    private static boolean handleCors(HttpExchange exchange)
            throws IOException {

        String origin = exchange.getRequestHeaders().getFirst("Origin");

        if ("http://localhost:8080".equals(origin)
                || "http://127.0.0.1:8080".equals(origin)) {

            exchange.getResponseHeaders().set(
                    "Access-Control-Allow-Origin", origin
            );
        }

        exchange.getResponseHeaders().set(
                "Access-Control-Allow-Methods", "GET, OPTIONS"
        );

        exchange.getResponseHeaders().set(
                "Access-Control-Allow-Headers", "Content-Type"
        );

        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(204, -1);
            return false;
        }

        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendResponse(exchange, 405,
                    "{\"error\":\"Method not allowed\"}",
                    "application/json");
            return false;
        }

        return true;
    }

    // Send response
    private static void sendResponse(
            HttpExchange exchange,
            int status,
            String response,
            String contentType) throws IOException {

        exchange.getResponseHeaders().set(
                "Content-Type", contentType + "; charset=UTF-8"
        );

        byte[] responseBytes =
                response.getBytes(StandardCharsets.UTF_8);

        exchange.sendResponseHeaders(status, responseBytes.length);

        try (OutputStream output = exchange.getResponseBody()) {
            output.write(responseBytes);
        }
    }
}
 