package dev.industrialoc;

import com.google.gson.*;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;
import javax.net.ssl.HttpsURLConnection;

final class RelayInternet {
    private static final int BODY_LIMIT = 1024 * 1024;
    private static final String PASTE_BASE = "https://pastebin.com/raw/";
    private static final String LEGACY_INDEX = PASTE_BASE + "Nmm6eix0";
    private static final String GITHUB_BASE = "https://raw.githubusercontent.com/";
    private static final String DEFAULT_INDEX = GITHUB_BASE + "BrokenSynapse/OpenAssembly-oASM-/main/packages/index.json";
    private static final String PACKAGE_PREFIX = "oasmPkg";
    private static URI configuredIndex;
    private static final long STREAM_LIFETIME = TimeUnit.MINUTES.toNanos(2);
    private static final ExecutorService HTTP = new ThreadPoolExecutor(2, 2, 30, TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(8), task -> {
            Thread thread = new Thread(task, "oASM Satellite Relay HTTP");
            thread.setDaemon(true);
            return thread;
        });
    private final Map<String, Stream> streams = new HashMap<>();
    private final Map<String, Map<String, Installer>> packages = new ConcurrentHashMap<>();

    private record Reply(int status, byte[] body) {}
    private record Installer(URI uri, boolean wasm) {}

    private static final class Stream {
        final PatchLinks.End relay;
        final Future<Reply> future;
        final long created = System.nanoTime();
        int offset;

        Stream(PatchLinks.End relay, Future<Reply> future) {
            this.relay = relay;
            this.future = future;
        }
    }

    void discover(Map<String, PeripheralCalls.Endpoint> devices, Supplier<PatchLinks.End> route) {
        devices.values().removeIf(endpoint -> "internet".equals(endpoint.type()));
        PatchLinks.End relay = route.get();
        streams.values().removeIf(stream -> {
            if (relay != null && relay.same(stream.relay) && System.nanoTime() - stream.created < STREAM_LIFETIME) return false;
            stream.future.cancel(true);
            return true;
        });
        if (relay == null || !enabled()) return;
        devices.put(relay.id.toString(), new PeripheralCalls.Endpoint() {
            public String type() { return "internet"; }
            public Collection<String> methods() { return List.of("request", "iocStream", "isHttpEnabled", "repoIndex", "apcIndex"); }
            public Object[] call(String method, Object[] args) throws Exception {
                PatchLinks.End current = route.get();
                if (current == null || !current.same(relay) || !enabled()) return error("Satellite Internet Relay unavailable");
                return switch (method) {
                    case "request" -> request(current, args);
                    case "repoIndex" -> repoIndex(current, args);
                    case "apcIndex" -> apcIndex(current, args);
                    case "iocStream" -> operate(current, args);
                    case "isHttpEnabled" -> new Object[]{true};
                    default -> error("Unsupported Satellite Internet Relay operation");
                };
            }
        });
    }

    void clear() {
        streams.values().forEach(stream -> stream.future.cancel(true));
        streams.clear();
        packages.clear();
    }

    static void configure(net.minecraftforge.common.config.Configuration config) {
        String source = config.getString("githubPackageIndex", "network", DEFAULT_INDEX,
                "Public raw.githubusercontent.com URL for the oASM package index. Blank uses the legacy Pastebin index. Restart to apply.");
        configuredIndex = null;
        if (source.isBlank()) return;
        try {
            configuredIndex = githubUri(source.strip());
        } catch (IOException invalid) {
            org.apache.logging.log4j.LogManager.getLogger("industrialoc")
                    .warn("Invalid githubPackageIndex; using the legacy package index.");
        }
    }

    private static boolean enabled() {
        return !IndustrialOC.HAS_OC || (li.cil.oc.Settings.get().httpEnabled() &&
            li.cil.oc.Settings.get().internetAccessAllowed());
    }

    static URI pasteUri(String url) throws IOException {
        if (!url.matches("https://pastebin\\.com/raw/[A-Za-z0-9]{1,64}"))
            throw new IOException("Satellite Internet Relay accepts raw Pastebin HTTPS URLs");
        return URI.create(url);
    }

    static URI githubUri(String url) throws IOException {
        if (url.length() > 240 || !url.startsWith(GITHUB_BASE)) throw new IOException("Expected a raw GitHub HTTPS URL");
        String[] path = url.substring(GITHUB_BASE.length()).split("/", -1);
        if (path.length < 4) throw new IOException("Expected a GitHub owner, repository, ref, and file");
        for (String segment : path) {
            if (!segment.matches("[A-Za-z0-9_.-]{1,100}") || segment.equals(".") || segment.equals(".."))
                throw new IOException("Invalid raw GitHub path");
        }
        return URI.create(url);
    }

    private static String githubScope(URI index) {
        String[] path = index.getRawPath().split("/");
        return "/" + path[1] + "/" + path[2] + "/" + path[3] + "/";
    }

    private Object[] request(PatchLinks.End relay, Object[] args) throws IOException {
        if (args.length == 0 || (args.length > 1 && args[1] != null)) return error("Expected an HTTPS GET request");
        String url = string(args[0]);
        String aliasPrefix = PASTE_BASE + PACKAGE_PREFIX;
        if (url.startsWith(aliasPrefix) && url.substring(aliasPrefix.length()).matches("[a-f0-9]{32}")) {
            // Stock shells request an opaque package identifier through the legacy
            // GET shape. Resolve these identifiers locally, never at Pastebin.
            String alias = url.substring(PASTE_BASE.length());
            Installer installer = packages.values().stream().map(index -> index.get(alias))
                    .filter(Objects::nonNull).findFirst().orElse(null);
            if (installer == null) return error("Unknown package link; run pkg refresh");
            return submit(relay, () -> fetchInstaller(installer));
        }
        URI uri;
        if (configuredIndex != null && url.startsWith(GITHUB_BASE)) {
            uri = githubUri(url);
            if (!uri.getRawPath().startsWith(githubScope(configuredIndex)))
                return error("GitHub URL is outside the configured package repository");
        } else {
            uri = pasteUri(url);
        }
        return submit(relay, () -> fetch(uri));
    }

    private Object[] repoIndex(PatchLinks.End relay, Object[] args) throws IOException {
        if (args.length != 1) return error("Expected a guest OS");
        String guest = string(args[0]);
        if (!List.of("cerberus", "selene", "burmese").contains(guest)) return error("Unknown guest OS");
        return submit(relay, () -> {
            URI index = configuredIndex;
            Reply reply = fetch(index == null ? pasteUri(LEGACY_INDEX) : index);
            if (reply.status != 200) return reply;
            if (index == null) return new Reply(200, packageEntries(reply.body, guest));
            Map<String, Installer> routes = new HashMap<>();
            byte[] rows = packageEntries(reply.body, guest, index, routes);
            packages.put(guest, Map.copyOf(routes));
            return new Reply(200, rows);
        });
    }

    private Object[] apcIndex(PatchLinks.End relay, Object[] args) throws IOException {
        if (args.length != 1 || !string(args[0]).equals("cerberus")) return error("APC requires Cerberus");
        URI index = configuredIndex;
        if (index == null) return error("APC requires a GitHub package index");
        return submit(relay, () -> {
            Reply response = fetch(index);
            return response.status == 200 ? new Reply(200, apcEntries(response.body, index)) : response;
        });
    }

    static byte[] apcEntries(byte[] body, URI index) throws IOException {
        if (body.length > 65536) throw new IOException("Package index too large");
        StringBuilder rows = new StringBuilder();
        Set<String> seen = new HashSet<>();
        try {
            JsonObject catalog = new JsonParser().parse(new String(body, StandardCharsets.UTF_8)).getAsJsonObject();
            for (var item : catalog.entrySet()) {
                String name = item.getKey();
                if (!name.matches("[a-z0-9][a-z0-9_.-]{0,39}")) throw new IOException("Invalid package name");
                JsonArray versions = item.getValue().getAsJsonObject().getAsJsonArray("apc");
                if (versions == null) continue;
                for (JsonElement element : versions) {
                    JsonObject release = element.getAsJsonObject();
                    String version = release.get("version").getAsString();
                    if (!version.matches("[0-9]{1,6}(\\.[0-9]{1,6}){0,3}") || seen.size() == 128
                            || !seen.add(name + "@" + version)) throw new IOException("Invalid APC release");
                    URI bundle = githubFile(index, release.get("file").getAsString(), ".apc");
                    rows.append(name).append('\t').append(version).append('\t').append(bundle).append('\n');
                }
            }
        } catch (RuntimeException invalid) {
            throw new IOException("Invalid APC package index", invalid);
        }
        return rows.toString().getBytes(StandardCharsets.US_ASCII);
    }

    private static URI githubFile(URI index, String file, String extension) throws IOException {
        if (!file.matches("[A-Za-z0-9_.-]+(?:/[A-Za-z0-9_.-]+)*") || !file.endsWith(extension))
            throw new IOException("Invalid GitHub installer file");
        for (String part : file.split("/")) {
            if (part.equals(".") || part.equals("..")) throw new IOException("Invalid GitHub installer path");
        }
        return githubUri(index.resolve(file).toString());
    }

    static byte[] packageEntries(byte[] body, String guest) throws IOException {
        return packageEntries(body, guest, null, null);
    }

    private static byte[] packageEntries(byte[] body, String guest, URI indexUri, Map<String, Installer> routes) throws IOException {
        if (body.length > 65536) throw new IOException("Package index too large");
        try {
            JsonObject index = new JsonParser().parse(new String(body, StandardCharsets.UTF_8)).getAsJsonObject();
            if (index.entrySet().size() > 128) throw new IOException("Too many repository packages");
            StringBuilder rows = new StringBuilder();
            TreeSet<String> names = new TreeSet<>();
            index.entrySet().forEach(entry -> names.add(entry.getKey()));
            for (String name : names) {
                JsonObject entry = index.getAsJsonObject(name);
                JsonObject installer = entry.getAsJsonObject("installers").getAsJsonObject(guest);
                if (installer == null) continue;
                String version = entry.get("version").getAsString();
                if (!name.matches("[a-z0-9][a-z0-9_.-]{0,39}") ||
                    !version.matches("[A-Za-z0-9][A-Za-z0-9_.+-]{0,39}"))
                    throw new IOException("Invalid package entry");
                String id;
                if (indexUri == null) {
                    id = installer.get("paste").getAsString();
                    if (!id.matches("[A-Za-z0-9]{1,64}")) throw new IOException("Invalid Pastebin ID");
                } else {
                    String file = installer.get("file").getAsString();
                    String extension = switch (guest) { case "cerberus" -> ".wasm"; case "selene" -> ".lua"; default -> ".py"; };
                    URI binary = githubFile(indexUri, file, extension);
                    id = PACKAGE_PREFIX + UUID.nameUUIDFromBytes((guest + "\n" + binary)
                            .getBytes(StandardCharsets.UTF_8)).toString().replace("-", "");
                    routes.put(id, new Installer(binary, guest.equals("cerberus")));
                }
                rows.append(name).append('\t').append(version).append('\t').append(id).append('\n');
            }
            return rows.toString().getBytes(StandardCharsets.US_ASCII);
        } catch (RuntimeException badJson) {
            throw new IOException("Invalid package index", badJson);
        }
    }

    private static Reply fetchInstaller(Installer installer) throws IOException {
        Reply response = fetch(installer.uri);
        if (!installer.wasm || response.status != 200) return response;
        return new Reply(200, cerberusInstallerBody(response.body));
    }

    static byte[] cerberusInstallerBody(byte[] data) throws IOException {
        if (data.length < 8 || data[0] != 0 || data[1] != 'a' || data[2] != 's' || data[3] != 'm')
            throw new IOException("GitHub installer is not WebAssembly");
        // Devices running the existing Cerberus shell expect Base64 on this
        // internal transfer. The hosted file is the original binary.
        if (data.length > BODY_LIMIT / 4 * 3) throw new IOException("Cerberus installer exceeds the guest transport limit");
        return Base64.getEncoder().encode(data);
    }

    private Object[] submit(PatchLinks.End relay, Callable<Reply> work) {
        if (streams.size() >= 4) return error("Too many open Satellite Internet Relay requests");
        String token = UUID.randomUUID().toString();
        try {
            streams.put(token, new Stream(relay, HTTP.submit(work)));
        } catch (RejectedExecutionException full) {
            return error("Satellite Internet Relay is busy");
        }
        return new Object[]{token};
    }

    private Object[] operate(PatchLinks.End relay, Object[] args) throws Exception {
        if (args.length < 2) return error("Expected stream token and operation");
        String token = string(args[0]), operation = string(args[1]);
        Stream stream = streams.get(token);
        if (stream == null || !relay.same(stream.relay)) return error("Internet connection closed or interrupted");
        if ("close".equals(operation)) {
            streams.remove(token);
            stream.future.cancel(true);
            return new Object[0];
        }
        if (!stream.future.isDone()) return "finishConnect".equals(operation) ? new Object[]{false} : new Object[0];
        Reply reply;
        try {
            reply = stream.future.get();
        } catch (ExecutionException | CancellationException failure) {
            streams.remove(token);
            return error("Satellite Internet Relay request failed");
        }
        return switch (operation) {
            case "finishConnect" -> new Object[]{true};
            case "response" -> new Object[]{reply.status, "", Map.of()};
            case "read" -> {
                int length = args.length > 2 && args[2] instanceof Number n ? Math.clamp(n.intValue(), 0, 4096) : 4096;
                int end = Math.min(stream.offset + length, reply.body.length);
                if (stream.offset == reply.body.length) yield new Object[0];
                byte[] chunk = Arrays.copyOfRange(reply.body, stream.offset, end);
                stream.offset = end;
                yield new Object[]{chunk};
            }
            default -> error("Unknown internet stream operation");
        };
    }

    private static String string(Object value) throws IOException {
        if (value instanceof byte[] bytes) return new String(bytes, StandardCharsets.UTF_8);
        if (value instanceof String text) return text;
        throw new IOException("Expected a string");
    }

    private static Object[] error(String message) { return new Object[]{null, message}; }

    private static Reply fetch(URI uri) throws IOException {
        if (IndustrialOC.HAS_OC) {
            for (InetAddress address : InetAddress.getAllByName(uri.getHost()))
                li.cil.oc.server.component.InternetCard.checkLists(address, uri.getHost());
        }
        HttpsURLConnection connection = (HttpsURLConnection) uri.toURL().openConnection(java.net.Proxy.NO_PROXY);
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        try {
            int status = connection.getResponseCode();
            if (status != 200) return new Reply(status, new byte[0]);
            try (InputStream input = connection.getInputStream()) {
                byte[] body = input.readNBytes(BODY_LIMIT + 1);
                if (body.length > BODY_LIMIT) throw new IOException("Download exceeds 1 MiB");
                return new Reply(status, body);
            }
        } finally {
            connection.disconnect();
        }
    }
}
