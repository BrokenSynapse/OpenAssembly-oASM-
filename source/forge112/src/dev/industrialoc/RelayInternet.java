package dev.industrialoc;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.Proxy;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import javax.net.ssl.HttpsURLConnection;
import li.cil.oc.Settings;
import li.cil.oc.server.component.InternetCard;
import net.minecraftforge.common.config.Configuration;
import org.apache.logging.log4j.LogManager;

final class RelayInternet {
   private static final int BODY_LIMIT = 1048576;
   private static final String PASTE_BASE = "https://pastebin.com/raw/";
   private static final String LEGACY_INDEX = "https://pastebin.com/raw/Nmm6eix0";
   private static final String GITHUB_BASE = "https://raw.githubusercontent.com/";
   private static final String DEFAULT_INDEX = "https://raw.githubusercontent.com/BrokenSynapse/OpenAssembly-oASM-/main/packages/index.json";
   private static final String PACKAGE_PREFIX = "oasmPkg";
   private static URI configuredIndex;
   private static final long STREAM_LIFETIME = TimeUnit.MINUTES.toNanos(2L);
   private static final ExecutorService HTTP = new ThreadPoolExecutor(2, 2, 30L, TimeUnit.SECONDS, new ArrayBlockingQueue<>(8), task -> {
      Thread thread = new Thread(task, "oASM Satellite Relay HTTP");
      thread.setDaemon(true);
      return thread;
   });
   final Map<String, RelayInternet.Stream> streams = new HashMap<>();
   private final Map<String, Map<String, RelayInternet.Installer>> packages = new ConcurrentHashMap<>();
   ApcStream apcData;

   void discover(Map<String, PeripheralCalls.Endpoint> devices, final Supplier<PatchLinks.End> route) {
      devices.values().removeIf(endpoint -> "internet".equals(endpoint.type()));
      final PatchLinks.End relay = route.get();
      this.streams.values().removeIf(stream -> {
         if (relay != null && relay.same(stream.relay) && System.nanoTime() - stream.created < STREAM_LIFETIME) {
            return false;
         } else {
            stream.future.cancel(true);
            return true;
         }
      });
      if (relay != null && enabled()) {
         devices.put(relay.id.toString(), new PeripheralCalls.Endpoint() {
            {
               Objects.requireNonNull(RelayInternet.this);
            }

            @Override
            public String type() {
               return "internet";
            }

            @Override
            public Collection<String> methods() {
               return List.of("request", "iocStream", "isHttpEnabled", "repoIndex", "apcIndex");
            }

            @Override
            public Object[] call(String method, Object[] args) throws Exception {
               PatchLinks.End current = route.get();
               if (current != null && current.same(relay) && RelayInternet.enabled()) {
                  return switch (method) {
                     case "request" -> RelayInternet.this.request(current, args);
                     case "repoIndex" -> RelayInternet.this.repoIndex(current, args);
                     case "apcIndex" -> RelayInternet.this.apcIndex(current, args);
                     case "iocStream" -> RelayInternet.this.operate(current, args);
                     case "isHttpEnabled" -> new Object[]{true};
                     default -> RelayInternet.error("Unsupported Satellite Internet Relay operation");
                  };
               } else {
                  return RelayInternet.error("Satellite Internet Relay unavailable");
               }
            }
         });
      }
   }

   void clear() {
      this.streams.values().forEach(stream -> stream.future.cancel(true));
      this.streams.clear();
      this.packages.clear();
   }

   static void configure(Configuration config) {
      String source = config.getString(
         "githubPackageIndex",
         "network",
         "https://raw.githubusercontent.com/BrokenSynapse/OpenAssembly-oASM-/main/packages/index.json",
         "Public raw.githubusercontent.com URL for the oASM package index. Blank uses the legacy Pastebin index. Restart to apply."
      );
      configuredIndex = null;
      if (!source.isBlank()) {
         try {
            configuredIndex = githubUri(source.strip());
         } catch (IOException var3) {
            LogManager.getLogger("industrialoc").warn("Invalid githubPackageIndex; using the legacy package index.");
         }
      }
   }

   private static boolean enabled() {
      return !IndustrialOC.HAS_OC || Settings.get().httpEnabled() && Settings.get().internetAccessAllowed();
   }

   static URI pasteUri(String url) throws IOException {
      if (LocalGames.local(url)) {
         return URI.create(url);
      } else if (!url.matches("https://pastebin\\.com/raw/[A-Za-z0-9]{1,64}")) {
         throw new IOException("Satellite Internet Relay accepts raw Pastebin HTTPS URLs");
      } else {
         return URI.create(url);
      }
   }

   static URI githubUri(String url) throws IOException {
      if (url.length() <= 240 && url.startsWith("https://raw.githubusercontent.com/")) {
         String[] path = url.substring("https://raw.githubusercontent.com/".length()).split("/", -1);
         if (path.length < 4) {
            throw new IOException("Expected a GitHub owner, repository, ref, and file");
         } else {
            for (String segment : path) {
               if (!segment.matches("[A-Za-z0-9_.-]{1,100}") || segment.equals(".") || segment.equals("..")) {
                  throw new IOException("Invalid raw GitHub path");
               }
            }

            return URI.create(url);
         }
      } else {
         throw new IOException("Expected a raw GitHub HTTPS URL");
      }
   }

   private static String githubScope(URI index) {
      String[] path = index.getRawPath().split("/");
      return "/" + path[1] + "/" + path[2] + "/" + path[3] + "/";
   }

   Object[] requestOne(PatchLinks.End relay, Object[] args) throws IOException {
      if (args.length != 0 && (args.length <= 1 || args[1] == null)) {
         String url = string(args[0]);
         String aliasPrefix = "https://pastebin.com/raw/oasmPkg";
         if (url.startsWith(aliasPrefix) && url.substring(aliasPrefix.length()).matches("[a-f0-9]{32}")) {
            String alias = url.substring("https://pastebin.com/raw/".length());
            RelayInternet.Installer installer = this.packages
               .values()
               .stream()
               .map(index -> index.get(alias))
               .filter(Objects::nonNull)
               .findFirst()
               .orElse(null);
            return installer == null ? error("Unknown package link; run pkg refresh") : this.submit(relay, () -> fetchInstaller(installer));
         } else {
            URI uri;
            if (configuredIndex != null && url.startsWith("https://raw.githubusercontent.com/")) {
               uri = githubUri(url);
               if (!uri.getRawPath().startsWith(githubScope(configuredIndex))) {
                  return error("GitHub URL is outside the configured package repository");
               }
            } else {
               uri = pasteUri(url);
            }

            return this.submit(relay, () -> fetch(uri));
         }
      } else {
         return error("Expected an HTTPS GET request");
      }
   }

   private Object[] repoIndex(PatchLinks.End relay, Object[] args) throws IOException {
      if (args.length != 1) {
         return error("Expected a guest OS");
      } else {
         String guest = string(args[0]);
         return !"cerberus".equals(guest) ? error("Unknown guest OS") : this.submit(relay, () -> {
            URI index = configuredIndex;
            RelayInternet.Reply reply = fetch(index == null ? pasteUri("https://pastebin.com/raw/Nmm6eix0") : index);
            if (reply.status != 200) {
               return reply;
            } else if (index == null) {
               return new RelayInternet.Reply(200, packageEntries(reply.body, guest));
            } else {
               Map<String, RelayInternet.Installer> routes = new HashMap<>();
               byte[] rows = packageEntries(reply.body, guest, index, routes);
               this.packages.put(guest, Map.copyOf(routes));
               return new RelayInternet.Reply(200, rows);
            }
         });
      }
   }

   private Object[] apcIndex(PatchLinks.End relay, Object[] args) throws IOException {
      if (args.length == 1 && string(args[0]).equals("cerberus")) {
         URI index = configuredIndex;
         return index == null ? error("APC requires a GitHub package index") : this.submit(relay, () -> {
            RelayInternet.Reply response = fetch(index);
            return response.status == 200 ? new RelayInternet.Reply(200, apcEntries(response.body, index)) : response;
         });
      } else {
         return error("APC requires Cerberus");
      }
   }

   static byte[] apcEntries(byte[] body, URI index) throws IOException {
      if (body.length > 65536) {
         throw new IOException("Package index too large");
      } else {
         StringBuilder rows = new StringBuilder();
         Set<String> seen = new HashSet<>();

         try {
            JsonObject catalog = new JsonParser().parse(new String(body, StandardCharsets.UTF_8)).getAsJsonObject();

            for (Entry<String, JsonElement> item : catalog.entrySet()) {
               String name = item.getKey();
               if (!name.matches("[a-z0-9][a-z0-9_.-]{0,39}")) {
                  throw new IOException("Invalid package name");
               }

               JsonArray versions = item.getValue().getAsJsonObject().getAsJsonArray("apc");
               if (versions != null) {
                  for (JsonElement element : versions) {
                     JsonObject release = element.getAsJsonObject();
                     String version = release.get("version").getAsString();
                     if (!version.matches("[0-9]{1,6}(\\.[0-9]{1,6}){0,3}") || seen.size() == 128 || !seen.add(name + "@" + version)) {
                        throw new IOException("Invalid APC release");
                     }

                     URI bundle = githubFile(index, release.get("file").getAsString(), ".apc");
                     rows.append(name).append('\t').append(version).append('\t').append(bundle).append('\n');
                  }
               }
            }
         } catch (RuntimeException var14) {
            throw new IOException("Invalid APC package index", var14);
         }

         return LocalGames.catalog(rows.toString().getBytes(StandardCharsets.US_ASCII));
      }
   }

   private static URI githubFile(URI index, String file, String extension) throws IOException {
      if (file.matches("[A-Za-z0-9_.-]+(?:/[A-Za-z0-9_.-]+)*") && file.endsWith(extension)) {
         for (String part : file.split("/")) {
            if (part.equals(".") || part.equals("..")) {
               throw new IOException("Invalid GitHub installer path");
            }
         }

         return githubUri(index.resolve(file).toString());
      } else {
         throw new IOException("Invalid GitHub installer file");
      }
   }

   static byte[] packageEntries(byte[] body, String guest) throws IOException {
      return packageEntries(body, guest, null, null);
   }

   private static byte[] packageEntries(byte[] body, String guest, URI indexUri, Map<String, RelayInternet.Installer> routes) throws IOException {
      if (body.length > 65536) {
         throw new IOException("Package index too large");
      } else {
         try {
            JsonObject index = new JsonParser().parse(new String(body, StandardCharsets.UTF_8)).getAsJsonObject();
            if (index.entrySet().size() > 128) {
               throw new IOException("Too many repository packages");
            } else {
               StringBuilder rows = new StringBuilder();
               TreeSet<String> names = new TreeSet<>();
               index.entrySet().forEach(entryx -> names.add((String)entryx.getKey()));

               for (String name : names) {
                  JsonObject entry = index.getAsJsonObject(name);
                  JsonObject installer = entry.getAsJsonObject("installers").getAsJsonObject(guest);
                  if (installer != null) {
                     String version = entry.get("version").getAsString();
                     if (!name.matches("[a-z0-9][a-z0-9_.-]{0,39}") || !version.matches("[A-Za-z0-9][A-Za-z0-9_.+-]{0,39}")) {
                        throw new IOException("Invalid package entry");
                     }

                     String id;
                     if (indexUri == null) {
                        id = installer.get("paste").getAsString();
                        if (!id.matches("[A-Za-z0-9]{1,64}")) {
                           throw new IOException("Invalid Pastebin ID");
                        }
                     } else {
                        String file = installer.get("file").getAsString();

                        String extension = switch (guest) {
                           case "cerberus" -> ".wasm";
                           case "selene" -> ".lua";
                           default -> ".py";
                        };
                        URI binary = githubFile(indexUri, file, extension);
                        id = "oasmPkg" + UUID.nameUUIDFromBytes((guest + "\n" + binary).getBytes(StandardCharsets.UTF_8)).toString().replace("-", "");
                        routes.put(id, new RelayInternet.Installer(binary, guest.equals("cerberus")));
                     }

                     rows.append(name).append('\t').append(version).append('\t').append(id).append('\n');
                  }
               }

               return rows.toString().getBytes(StandardCharsets.US_ASCII);
            }
         } catch (RuntimeException var17) {
            throw new IOException("Invalid package index", var17);
         }
      }
   }

   private static RelayInternet.Reply fetchInstaller(RelayInternet.Installer installer) throws IOException {
      RelayInternet.Reply response = fetch(installer.uri);
      return installer.wasm && response.status == 200 ? new RelayInternet.Reply(200, cerberusInstallerBody(response.body)) : response;
   }

   static byte[] cerberusInstallerBody(byte[] data) throws IOException {
      if (data.length < 8 || data[0] != 0 || data[1] != 97 || data[2] != 115 || data[3] != 109) {
         throw new IOException("GitHub installer is not WebAssembly");
      } else if (data.length > 786432) {
         throw new IOException("Cerberus installer exceeds the guest transport limit");
      } else {
         return Base64.getEncoder().encode(data);
      }
   }

   private Object[] submit(PatchLinks.End relay, Callable<RelayInternet.Reply> work) {
      if (this.streams.size() >= 4) {
         return error("Too many open Satellite Internet Relay requests");
      } else {
         String token = UUID.randomUUID().toString();

         try {
            this.streams.put(token, new RelayInternet.Stream(relay, HTTP.submit(work)));
         } catch (RejectedExecutionException var5) {
            return error("Satellite Internet Relay is busy");
         }

         return new Object[]{token};
      }
   }

   Object[] operateOne(PatchLinks.End relay, Object[] args) throws Exception {
      if (args.length < 2) {
         return error("Expected stream token and operation");
      } else {
         String token = string(args[0]);
         String operation = string(args[1]);
         RelayInternet.Stream stream = this.streams.get(token);
         if (stream == null || !relay.same(stream.relay)) {
            return error("Internet connection closed or interrupted");
         } else if ("close".equals(operation)) {
            this.streams.remove(token);
            stream.future.cancel(true);
            return new Object[0];
         } else if (!stream.future.isDone()) {
            return "finishConnect".equals(operation) ? new Object[]{false} : new Object[0];
         } else {
            RelayInternet.Reply reply;
            try {
               reply = stream.future.get();
            } catch (CancellationException | ExecutionException var12) {
               this.streams.remove(token);
               return error("Satellite Internet Relay request failed");
            }
            return switch (operation) {
               case "finishConnect" -> new Object[]{true};
               case "response" -> new Object[]{reply.status, "", Map.of()};
               case "read" -> {
                  int length = args.length > 2 && args[2] instanceof Number n ? Math.clamp((long)n.intValue(), 0, 4096) : 4096;
                  int end = Math.min(stream.offset + length, reply.body.length);
                  if (stream.offset == reply.body.length) {
                     yield new Object[0];
                  } else {
                     byte[] chunk = Arrays.copyOfRange(reply.body, stream.offset, end);
                     stream.offset = end;
                     yield new Object[]{chunk};
                  }
               }
               default -> error("Unknown internet stream operation");
            };
         }
      }
   }

   static String string(Object value) throws IOException {
      if (value instanceof byte[] bytes) {
         return new String(bytes, StandardCharsets.UTF_8);
      } else if (value instanceof String text) {
         return text;
      } else {
         throw new IOException("Expected a string");
      }
   }

   private static Object[] error(String message) {
      return new Object[]{null, message};
   }

   private static RelayInternet.Reply fetch(URI uri) throws IOException {
      if (LocalGames.local(uri.toString())) {
         return new RelayInternet.Reply(200, LocalGames.load(uri));
      } else {
         if (IndustrialOC.HAS_OC) {
            for (InetAddress address : InetAddress.getAllByName(uri.getHost())) {
               InternetCard.checkLists(address, uri.getHost());
            }
         }

         HttpsURLConnection connection = (HttpsURLConnection)uri.toURL().openConnection(Proxy.NO_PROXY);
         connection.setInstanceFollowRedirects(false);
         connection.setConnectTimeout(5000);
         connection.setReadTimeout(5000);

         RelayInternet.Reply var15;
         try {
            int status = connection.getResponseCode();
            if (status == 200) {
               try (InputStream input = connection.getInputStream()) {
                  byte[] body = input.readNBytes(1048577);
                  if (body.length > 1048576) {
                     throw new IOException("Download exceeds 1 MiB");
                  }

                  return new RelayInternet.Reply(status, body);
               }
            }

            var15 = new RelayInternet.Reply(status, new byte[0]);
         } finally {
            connection.disconnect();
         }

         return var15;
      }
   }

   private Object[] request(PatchLinks.End var1, Object[] var2) throws Exception {
      return ApcStream.request(this, var1, var2);
   }

   private Object[] operate(PatchLinks.End var1, Object[] var2) throws Exception {
      return ApcStream.operate(this, var1, var2);
   }

   private record Installer(URI uri, boolean wasm) {
   }

   private record Reply(int status, byte[] body) {
   }

   private static final class Stream {
      final PatchLinks.End relay;
      final Future<RelayInternet.Reply> future;
      final long created = System.nanoTime();
      int offset;

      Stream(PatchLinks.End relay, Future<RelayInternet.Reply> future) {
         this.relay = relay;
         this.future = future;
      }
   }
}
