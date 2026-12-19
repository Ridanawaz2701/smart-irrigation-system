package irrigation.ui;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import irrigation.dsl.Ast;
import irrigation.dsl.ParseResult;
import irrigation.dsl.PolicyLoader;
import irrigation.engine.RuleEvaluator;
import irrigation.model.ActionLog;
import irrigation.model.TelemetryRecord;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The web dashboard: serves one page and a few JSON addresses, using only the HTTP server
 * that comes with the JDK. All decisions (parsing, evaluating, irrigating) are made by the
 * same classes as in the console program; the page only shows the results.
 *
 * <pre>
 *   GET  /api/policies                          names of the files in the rules folder
 *   GET  /api/policy?name=farm.rules            text of one of them
 *   POST /api/check?moisture=25&amp;temperature=42  body = policy text; parses and evaluates it
 *   POST /api/start?tank=100&amp;readings=8&amp;...     body = policy text; starts a new run
 *   POST /api/stop                              ends the current run
 *   GET  /api/state?from=12                     the farm now, with the events from number 12 on
 * </pre>
 *
 * <p>Only this computer can connect, because the server listens on the loopback address.
 *
 * <p>Thread safety: requests are handled by several threads. The only mutable fields,
 * {@code session} and {@code runNumber}, are used while holding this object's lock.
 */
public final class DashboardServer {

    private static final int MAX_POLICY_BYTES = 100_000;
    private static final Pattern ERROR_LINE = Pattern.compile("^(?:syntax error|invalid rule) at line (\\d+)(?::\\d+)? - ");
    private static final Map<String, String> CONTENT_TYPES = Map.of(
            "html", "text/html; charset=utf-8",
            "css", "text/css; charset=utf-8",
            "js", "text/javascript; charset=utf-8",
            "woff2", "font/woff2");

    private final HttpServer server;
    private final ExecutorService executor = Executors.newFixedThreadPool(4);
    private final Path rulesFolder;
    private final ActionLog log;
    private FarmSession session;
    private int runNumber;

    /**
     * Creates a server; it does not answer until {@link #start()}.
     *
     * @param port        port to listen on, or 0 for any free port
     * @param rulesFolder folder with the {@code .rules} files to offer
     * @param log         receives the engine's text messages
     * @throws IOException if the port is already in use
     */
    public DashboardServer(int port, Path rulesFolder, ActionLog log) throws IOException {
        this.rulesFolder = Objects.requireNonNull(rulesFolder);
        this.log = Objects.requireNonNull(log);
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0);
        server.setExecutor(executor);
        server.createContext("/", this::handle);
    }

    /** Starts answering requests. */
    public void start() {
        server.start();
    }

    /** Stops the current run and the server. */
    public void close() {
        stopSession();
        server.stop(0);
        executor.shutdownNow();
    }

    /**
     * Returns the port this server listens on.
     *
     * @return the port, 1..65535
     */
    public int getPort() {
        return server.getAddress().getPort();
    }

    // ---------------- requests ----------------

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            try {
                String path = exchange.getRequestURI().getPath();
                Map<String, String> query = parseQuery(exchange.getRequestURI().getQuery());
                switch (exchange.getRequestMethod() + " " + path) {
                    case "GET /api/policies" -> sendJson(exchange, 200, listPolicies());
                    case "GET /api/policy" -> sendJson(exchange, 200, readPolicy(query.get("name")));
                    case "POST /api/check" -> sendJson(exchange, 200, check(readBody(exchange), query));
                    case "POST /api/start" -> sendJson(exchange, 200, startSession(readBody(exchange), query));
                    case "POST /api/stop" -> {
                        stopSession();
                        sendJson(exchange, 200, Map.of());
                    }
                    case "GET /api/state" -> sendJson(exchange, 200, state(number(query, "from", 0)));
                    default -> sendFile(exchange, path.equals("/") ? "/index.html" : path);
                }
            } catch (IllegalArgumentException e) {
                sendJson(exchange, 400, Map.of("error", String.valueOf(e.getMessage())));
            }
        }
    }

    private List<String> listPolicies() throws IOException {
        if (!Files.isDirectory(rulesFolder)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(rulesFolder)) {
            return files.map(f -> f.getFileName().toString()).filter(n -> n.endsWith(".rules")).sorted().toList();
        }
    }

    private Map<String, Object> readPolicy(String name) throws IOException {
        // Only names from the listing are accepted, so no file outside the folder can be read.
        if (name == null || !listPolicies().contains(name)) {
            throw new IllegalArgumentException("There is no policy file called '" + name + "'.");
        }
        return Map.of("name", name, "text", Files.readString(rulesFolder.resolve(name)));
    }

    private Map<String, Object> check(String policy, Map<String, String> query) {
        TelemetryRecord reading = new TelemetryRecord("test",
                number(query, "moisture", 50), number(query, "temperature", 25), 0);
        ParseResult result = PolicyLoader.parse(policy);
        List<Object> rules = new ArrayList<>();
        for (Ast.Rule rule : result.rules()) {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("line", rule.line());
            r.put("action", rule.action().toString());
            r.put("fires", RuleEvaluator.evaluate(rule.condition(), reading));
            r.put("tree", tree(rule.condition(), reading));
            rules.add(r);
        }
        return Map.of("rules", rules, "errors", result.errors().stream().map(DashboardServer::error).toList());
    }

    /**
     * Describes a condition tree and the value of each node for the reading. Recursive like
     * {@link RuleEvaluator#evaluate}: a Comparison is the base case, And / Or describe their
     * two children, which are smaller trees, so the recursion ends.
     */
    private static Map<String, Object> tree(Ast.Condition condition, TelemetryRecord reading) {
        Map<String, Object> node = new LinkedHashMap<>();
        node.put("value", RuleEvaluator.evaluate(condition, reading));
        if (condition instanceof Ast.And a) {
            node.put("label", "AND");
            node.put("children", List.of(tree(a.left(), reading), tree(a.right(), reading)));
        } else if (condition instanceof Ast.Or o) {
            node.put("label", "OR");
            node.put("children", List.of(tree(o.left(), reading), tree(o.right(), reading)));
        } else {
            node.put("label", condition.toString());
            node.put("children", List.of());
        }
        return node;
    }

    private static Map<String, Object> error(String message) {
        Matcher m = ERROR_LINE.matcher(message);
        return m.find()
                ? Map.of("line", Integer.parseInt(m.group(1)), "message", message.substring(m.end()))
                : Map.of("line", 0, "message", message);
    }

    private synchronized Map<String, Object> startSession(String policy, Map<String, String> query) {
        FarmSettings settings = new FarmSettings(number(query, "tank", 100), number(query, "readings", 8),
                number(query, "delay", 1000), number(query, "seed", (int) FarmSettings.CONSOLE_SEED));
        FarmSession next = new FarmSession(PolicyLoader.parse(policy).rules(), settings, log);
        if (session != null) {
            session.stop();
        }
        session = next;
        runNumber++;
        next.start();
        return Map.of("run", runNumber);
    }

    private synchronized void stopSession() {
        if (session != null) {
            session.stop();
        }
    }

    private Map<String, Object> state(int from) {
        FarmSession current;
        Map<String, Object> out = new LinkedHashMap<>();
        synchronized (this) {
            current = session;
            out.put("run", runNumber);
        }
        if (current == null) {
            out.put("status", FarmSnapshot.Status.READY.name());
            return out;
        }
        FarmSnapshot snapshot = current.snapshot();
        out.put("status", snapshot.status().name());
        out.put("tankLevel", snapshot.tankLevel());
        out.put("tankCapacity", snapshot.tankCapacity());
        out.put("drawn", snapshot.litersDrawn());
        out.put("delivered", snapshot.litersDelivered());
        out.put("zones", snapshot.zones().stream().map(z -> Map.of("id", z.id(), "moisture", z.moisture(),
                "liters", z.totalLiters(), "history", z.history())).toList());
        List<FarmEvent> events = snapshot.events();
        int first = Math.min(Math.max(from, 0), events.size());
        out.put("from", first);
        out.put("events", events.subList(first, events.size()).stream().map(DashboardServer::event).toList());
        return out;
    }

    private static Map<String, Object> event(FarmEvent e) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("time", e.reading().timestampMillis());
        out.put("zone", e.reading().zoneId());
        out.put("moisture", e.reading().moisture());
        out.put("temperature", e.reading().temperature());
        out.put("thread", e.threadName());
        if (e.isRule()) {
            out.put("line", e.rule().line());
            out.put("outcome", e.outcome().name());
            if (e.rule().action() instanceof Ast.Irrigate irrigate) {
                out.put("liters", irrigate.liters());
            } else if (e.rule().action() instanceof Ast.Alert alert) {
                out.put("message", alert.message());
            }
        }
        return out;
    }

    // ---------------- HTTP helpers ----------------

    private static Map<String, String> parseQuery(String query) {
        Map<String, String> result = new LinkedHashMap<>();
        if (query != null) {
            for (String part : query.split("&")) {
                int eq = part.indexOf('=');
                if (eq > 0) {
                    result.put(part.substring(0, eq), part.substring(eq + 1));
                }
            }
        }
        return result;
    }

    private static int number(Map<String, String> query, String name, int defaultValue) {
        String text = query.get(name);
        if (text == null) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("'" + name + "' must be a whole number.");
        }
    }

    private static String readBody(HttpExchange exchange) throws IOException {
        byte[] body = exchange.getRequestBody().readNBytes(MAX_POLICY_BYTES + 1);
        if (body.length > MAX_POLICY_BYTES) {
            throw new IllegalArgumentException("The policy text is too long.");
        }
        return new String(body, StandardCharsets.UTF_8);
    }

    private static void sendJson(HttpExchange exchange, int status, Object value) throws IOException {
        send(exchange, status, "application/json; charset=utf-8", Json.write(value).getBytes(StandardCharsets.UTF_8));
    }

    private static void sendFile(HttpExchange exchange, String path) throws IOException {
        String type = CONTENT_TYPES.get(path.substring(path.lastIndexOf('.') + 1));
        InputStream in = type == null || path.contains("..")
                ? null : DashboardServer.class.getResourceAsStream("/web" + path);
        if (in == null) {
            send(exchange, 404, "text/plain; charset=utf-8", "Not found".getBytes(StandardCharsets.UTF_8));
            return;
        }
        try (in) {
            send(exchange, 200, type, in.readAllBytes());
        }
    }

    private static void send(HttpExchange exchange, int status, String type, byte[] body) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", type);
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
        exchange.getResponseBody().write(body);
    }
}
