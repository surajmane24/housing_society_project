package com.hsp.server;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.web.JsonLimitProperties;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.util.unit.DataSize;
import org.yaml.snakeyaml.Yaml;

/** B-004, ADR-019: the files of {@code infra/server} say the same as the settings of HSP, and keep the promises of the design that need no running server. */
class ProxyDefinitionTest {

    private static final Path SERVER = Path.of("..", "infra", "server");

    private static StandardEnvironment settings() throws IOException {
        StandardEnvironment env = new StandardEnvironment();
        env.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        new YamlPropertySourceLoader().load("application.yml", new ClassPathResource("application.yml")).forEach(env.getPropertySources()::addLast);
        return env;
    }

    private static String caddyfile() throws IOException {
        return Files.readString(SERVER.resolve("Caddyfile"));
    }

    private static List<String> all(String pattern, String text) {
        List<String> out = new ArrayList<>();
        Matcher m = Pattern.compile(pattern).matcher(text);
        while (m.find()) {
            out.add(m.group(1));
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Map<String, Object>> services() throws IOException {
        Map<String, Object> compose = new Yaml().load(Files.readString(SERVER.resolve("compose.yaml")));
        return (Map<String, Map<String, Object>>) compose.get("services");
    }

    /** AC-B004.18: the sizes of the proxy are the ones of HSP, for the same addresses. */
    @Test
    void theSizesAndTheLargeAddressesAreTheOnesOfTheApplication() throws IOException {
        StandardEnvironment env = settings();
        JsonLimitProperties json = Binder.get(env).bind("hsp.web", JsonLimitProperties.class).get();
        String text = caddyfile();
        assertThat(all("@large \\{\\s*method POST PUT PATCH DELETE\\s*path (.+)", text)).singleElement().asString().satisfies(p -> assertThat(p.split(" ")).containsExactlyElementsOf(json.jsonLargePaths()));
        long file = DataSize.parse(env.getRequiredProperty("spring.servlet.multipart.max-file-size")).toBytes() + 256 * 1024;
        assertThat(file).isLessThan(DataSize.parse(env.getRequiredProperty("spring.servlet.multipart.max-request-size")).toBytes());
        assertThat(all("handle (@file|@large|)\\s*\\{\\s*import size", text)).containsExactly("@file", "@large", "");
        assertThat(all("import size (\\d+)", text)).containsExactly(String.valueOf(file), String.valueOf(json.jsonLargeMaxBytes()), String.valueOf(json.jsonMaxBytes()));
    }

    /** SEC-G1-1: a body that is held at the proxy is held whole, and files and downloads together leave most threads of the API free. */
    @Test
    @SuppressWarnings("unchecked")
    void slowCallersWaitAtTheProxyOrInAFewPlaces() throws IOException {
        StandardEnvironment env = settings();
        String text = caddyfile();
        long json = Binder.get(env).bind("hsp.web", JsonLimitProperties.class).get().jsonMaxBytes();
        assertThat(all("import whole (\\d+)", text)).as("one byte more, or the end of the largest body is waited for in the API").containsExactly(String.valueOf(json + 1));
        assertThat(all("request_buffers (\\S+)", text)).containsExactly("{args[0]}");
        List<String> names = all("import places \\{\\$\\w+:([\\w-]+):8080}", text);
        assertThat(names).containsExactlyInAnyOrder("api-files", "api-files", "api-downloads");
        Map<String, Map<String, Object>> networks = (Map<String, Map<String, Object>>) services().get("api").get("networks");
        assertThat((List<String>) networks.get("front").get("aliases")).containsExactlyInAnyOrder("api-files", "api-downloads");
        int places = Integer.parseInt(all("unhealthy_request_count (\\d+)", text).getFirst());
        assertThat(2 * places).isLessThanOrEqualTo(env.getProperty("server.tomcat.threads.max", Integer.class, 200) / 2);
    }

    /** AC-B004.15: the proxy waits longer than the longest export and the wait for its place. */
    @Test
    void theProxyWaitsLongerThanAnExport() throws IOException {
        StandardEnvironment env = settings();
        Duration export = DurationStyle.detectAndParse(env.getRequiredProperty("hsp.export.time-limit"));
        Duration place = DurationStyle.detectAndParse(env.getRequiredProperty("hsp.export.slot-wait"));
        assertThat(export).isEqualTo(Duration.ofSeconds(120));
        List<String> defaults = all("HSP_PROXY_TIMEOUT:-?(\\w+)}", caddyfile() + Files.readString(SERVER.resolve("compose.yaml")));
        assertThat(defaults).hasSize(2).allSatisfy(d -> assertThat(DurationStyle.detectAndParse(d)).isGreaterThan(export.plus(place)));
    }

    /** B-115 (AC-B115.4): an ordinary stop has the time for the requests, for the messages that are being sent and 10 seconds to end, before Docker ends the program. */
    @Test
    void anOrdinaryStopHasEnoughTime() throws IOException {
        StandardEnvironment env = settings();
        assertThat(env.getProperty("server.shutdown")).isEqualTo("graceful");
        Duration requests = DurationStyle.detectAndParse(env.getRequiredProperty("spring.lifecycle.timeout-per-shutdown-phase"));
        Duration sends = DurationStyle.detectAndParse(env.getRequiredProperty("hsp.notification.stop-wait"));
        assertThat(sends).isLessThan(requests); // the wait for the sends is a phase, too
        assertThat(DurationStyle.detectAndParse((String) services().get("api").get("stop_grace_period"))).isGreaterThanOrEqualTo(requests.plus(sends).plusSeconds(10));
        assertThat(Files.readString(SERVER.resolve("backend.Dockerfile"))).as("the stop signal reaches Java itself, not a shell").contains("ENTRYPOINT [\"java\"");
    }

    /** AC-B004.12, .16, .17, B-030: what the compose file promises. {@code smoke.sh} reads the same from the running containers. */
    @Test
    @SuppressWarnings("unchecked")
    void onlyTheProxyIsReachableAndTheApplicationHasNoOwner() throws IOException {
        Map<String, Map<String, Object>> services = services();
        assertThat(services).containsOnlyKeys("proxy", "api", "migrate", "web", "db", "scan");
        services.forEach((name, service) -> assertThat(service.containsKey("ports")).as(name).isEqualTo(name.equals("proxy")));
        Map<String, Object> api = (Map<String, Object>) services.get("api").get("environment");
        assertThat(api.keySet()).noneMatch(k -> k.contains("OWNER"));
        assertThat(api.toString()).doesNotContain("OWNER");
        assertThat(api).containsEntry("HSP_DB_MIGRATE_AT_START", "false").containsEntry("MALLOC_ARENA_MAX", "2");
        assertThat(api.get("SERVER_TOMCAT_REMOTEIP_INTERNAL_PROXIES"))
                .isEqualTo(((Map<String, Map<String, Object>>) services.get("proxy").get("networks")).get("front").get("ipv4_address"));
        String text = Files.readString(SERVER.resolve("compose.yaml"));
        int heap = Integer.parseInt(all("-Xmx\\$\\{HSP_API_HEAP_MB:-(\\d+)}m", text).getFirst());
        assertThat(all("HSP_API_MEMORY_MB:-(\\d+)}m", text)).hasSize(2).containsOnly(String.valueOf(heap + 1200));
        assertThat(services.get("api").get("restart")).isEqualTo("unless-stopped");
        assertThat((List<String>) services.get("db").get("command")).contains("log_error_verbosity=terse");
    }

    /** B-065: the virus check is reachable by the application only, starts only with its profile, and the application does not wait for it. */
    @Test
    @SuppressWarnings("unchecked")
    void onlyTheApplicationReachesTheVirusCheck() throws IOException {
        Map<String, Map<String, Object>> services = services();
        Map<String, Object> scan = services.get("scan");
        assertThat(scan).doesNotContainKeys("ports", "expose", "network_mode").containsEntry("networks", List.of("scan")).containsEntry("profiles", List.of("scan"))
                .containsEntry("mem_limit", "2048m").containsEntry("memswap_limit", "2048m").containsEntry("user", "clamav");
        services.forEach((name, service) -> assertThat(String.valueOf(service.get("networks")).contains("scan")).as(name).isEqualTo(List.of("scan", "api").contains(name)));
        assertThat(services.get("api").get("depends_on").toString()).doesNotContain("scan");
        assertThat((Map<String, Object>) services.get("api").get("environment")).containsEntry("HSP_SCAN_HOST", "${HSP_SCAN_HOST:?set HSP_SCAN_HOST}").doesNotContainKey("HSP_SCAN_MODE");
        assertThat(Files.readAllLines(SERVER.resolve("clamav/clamd.conf"))).contains("ConcurrentDatabaseReload no", "AlertExceedsMax yes", "MaxScanTime 30000");
    }

    /** The repository is public. */
    @Test
    void noSecretAndNoDomainIsInTheDefinition() throws IOException {
        for (String line : Files.readAllLines(SERVER.resolve(".env.example"))) {
            if (line.matches("[A-Z0-9_]*(PASSWORD|SECRET|KEY|HOST|FROM|EMAIL|ENDPOINT)[A-Z0-9_]*=.*")) {
                assertThat(line).endsWith("=");
            }
        }
        assertThat(caddyfile()).doesNotContain("trusted_proxies {").doesNotContainPattern("https?://[a-z]+\\.");
    }
}
