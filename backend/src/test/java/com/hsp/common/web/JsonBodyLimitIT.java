package com.hsp.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.billing.ChargesApi;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.notice.service.NoticeRules;
import com.jayway.jsonpath.JsonPath;
import jakarta.validation.constraints.Size;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStreamReader;
import java.lang.reflect.RecordComponent;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** AC-B004.5, .6 on the real server (Tomcat, security, Jackson): the size of a request without a file, and of one text in it. */
class JsonBodyLimitIT extends AbstractIntegrationTest {

    private static final int LIMIT = 65_536;
    private static final int LARGE = 1_048_576;
    private static final String OTP = "/api/v1/auth/otp";
    private static final String JSON = "application/json";

    @Autowired TestLogin login;
    @Autowired JsonLimitProperties limits;
    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping addresses;
    @LocalServerPort int port;

    private HttpResponse<String> send(String method, String path, String bearer, String type, byte[] body, boolean chunked, String language) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).header("Content-Type", type).header("Accept-Language", language)
                .method(method, chunked ? HttpRequest.BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(body)) : HttpRequest.BodyPublishers.ofByteArray(body));
        if (bearer != null) {
            b.header("Authorization", bearer);
        }
        try (HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
            return client.send(b.build(), HttpResponse.BodyHandlers.ofString());
        }
    }

    private HttpResponse<String> send(String method, String path, String bearer, String body) throws Exception {
        return send(method, path, bearer, JSON, body.getBytes(StandardCharsets.UTF_8), false, "en");
    }

    /** A request for a code, filled with spaces to this many bytes; the number is wrong, so an accepted one is 400. */
    private static byte[] code(int bytes) {
        String json = "{\"mobile\":\"12\"}";
        return (json + " ".repeat(bytes - json.length())).getBytes(StandardCharsets.UTF_8);
    }

    private static void tooLarge(HttpResponse<String> r) {
        assertThat(r.statusCode()).isEqualTo(413);
        assertThat((String) JsonPath.read(r.body(), "$.code")).isEqualTo("REQUEST_TOO_LARGE");
        assertThat((String) JsonPath.read(r.body(), "$.requestId")).isNotBlank();
    }

    @Test
    void oneByteMoreThanTheLimitIsRefusedWithAndWithoutALength() throws Exception {
        assertThat(limits.jsonMaxBytes()).isEqualTo(LIMIT);
        for (boolean chunked : new boolean[] {false, true}) {
            assertThat(send("POST", OTP, null, JSON, code(LIMIT), chunked, "en").statusCode()).as("chunked " + chunked).isEqualTo(400);
            Map<String, String> texts = Map.of("en", "The request is too large. Shorten the text and try again.", "hi", "अनुरोध बहुत बड़ा है। पाठ छोटा करके फिर कोशिश करें।", "mr",
                    "विनंती खूप मोठी आहे. मजकूर लहान करून पुन्हा प्रयत्न करा.");
            for (var text : texts.entrySet()) {
                HttpResponse<String> r = send("POST", OTP, null, JSON, code(LIMIT + 1), chunked, text.getKey());
                tooLarge(r);
                assertThat((String) JsonPath.read(r.body(), "$.detail")).isEqualTo(text.getValue());
            }
        }
    }

    /** The answer is there although the client has sent the head of the request only: nothing of the body was waited for. */
    @Test
    void theBodyIsNotRead() throws Exception {
        try (Socket socket = new Socket("localhost", port)) {
            socket.setSoTimeout(5_000);
            socket.getOutputStream().write(("POST " + OTP + " HTTP/1.1\r\nHost: localhost\r\nContent-Type: application/json\r\nContent-Length: 500000000\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            socket.getOutputStream().flush();
            assertThat(new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8)).readLine()).startsWith("HTTP/1.1 413");
        }
    }

    /** Only the type of an upload has the limits of an upload, and an address without a file does not take one. */
    @Test
    void anotherContentTypeIsNoWayRound() throws Exception {
        for (String type : List.of("text/plain", "multipart/mixed; boundary=x", "application/x-www-form-urlencoded")) {
            tooLarge(send("POST", OTP, null, type, code(LIMIT + 1), false, "en"));
        }
        HttpResponse<String> r = send("POST", OTP, null, "multipart/form-data; boundary=x", ("--x\r\nContent-Disposition: form-data; name=\"a\"\r\n\r\n" + "b".repeat(LIMIT) + "\r\n--x--\r\n")
                .getBytes(StandardCharsets.UTF_8), false, "en");
        assertThat(r.statusCode()).isEqualTo(415);
    }

    @Test
    void oneTextAboveTheLongestTextIs400AtItsField() throws Exception {
        String bearer = login.active(Set.of(Role.SOCIETY_ADMIN)).bearer();
        String at = "{\"mobile\":\"%s\"}";
        HttpResponse<String> fits = send("POST", OTP, null, at.formatted("9".repeat(20_000)));
        assertThat(fits.statusCode()).isEqualTo(400);
        assertThat(fits.body()).as("the rules of the field looked at it").doesNotContain("textTooLong");
        HttpResponse<String> over = send("POST", OTP, null, at.formatted("9".repeat(20_001)));
        assertThat(over.statusCode()).isEqualTo(400);
        assertThat((String) JsonPath.read(over.body(), "$.code")).isEqualTo("VALIDATION_FAILED");
        assertThat((String) JsonPath.read(over.body(), "$.fieldErrors[0].field")).isEqualTo("mobile");
        assertThat((String) JsonPath.read(over.body(), "$.fieldErrors[0].messageKey")).isEqualTo("validation.textTooLong");
        assertThat((String) JsonPath.read(over.body(), "$.fieldErrors[0].message")).isEqualTo("This text is too long");
        assertThat(over.body()).hasSizeLessThan(1_000);
        // deep in a list, on an address with the large limit
        HttpResponse<String> deep = send("PUT", "/api/v1/opening-balances", bearer, "{\"rows\":[{\"flatId\":\"" + UUID.randomUUID() + "\"},{\"flatId\":\"" + "x".repeat(20_001) + "\"}]}");
        assertThat((String) JsonPath.read(deep.body(), "$.fieldErrors[0].field")).isEqualTo("rows[1].flatId");
    }

    // ---- the addresses with one row for every flat

    private static String rows(int count) {
        return IntStream.range(0, count).mapToObj(i -> "{\"flatId\":\"" + UUID.randomUUID() + "\",\"owes\":\"9999999.99\",\"advance\":\"9999999.99\",\"version\":1000000}").collect(Collectors.joining(","));
    }

    private static String ids(int count) {
        return Stream.generate(() -> "\"" + UUID.randomUUID() + "\"").limit(count).collect(Collectors.joining(","));
    }

    private static String charge(int flats) {
        return ChargesApi.form("Lift repair", "REPAIRS", null, "FIXED_PER_FLAT", "\"10.00\"", "SELECTED_FLATS", List.of(), LocalDate.now().plusDays(15)).replace("\"flatIds\":[]",
                "\"flatIds\":[" + ids(flats) + "]");
    }

    /** The flats do not exist, so an accepted request is 400 or 404 and never 413. The same lists with real flats: {@code HeavyListRequestIT}, {@code OpeningBalanceTimingIT}. */
    @Test
    void aRowForEveryFlatFits() throws Exception {
        String bearer = login.active(Set.of(Role.SOCIETY_ADMIN)).bearer();
        Map<String, String> bodies = Map.of(
                "PUT /api/v1/opening-balances", "{\"asOn\":\"2026-04-01\",\"setupVersion\":1000000,\"rows\":[" + rows(5_000) + "]}",
                "POST /api/v1/one-time-charges/preview", charge(5_000),
                "POST /api/v1/one-time-charges", ChargesApi.issueBody(charge(5_000), "0".repeat(64)),
                "PUT /api/v1/charge-heads/" + UUID.randomUUID() + "/flats",
                "{\"version\":0,\"flats\":[" + IntStream.range(0, 5_000).mapToObj(i -> "{\"flatId\":\"" + UUID.randomUUID() + "\",\"units\":99}").collect(Collectors.joining(",")) + "]}");
        for (var b : bodies.entrySet()) {
            String[] request = b.getKey().split(" ");
            int bytes = b.getValue().length();
            int status = send(request[0], request[1], bearer, b.getValue()).statusCode();
            System.out.println("JsonBodyLimitIT " + b.getKey().replaceAll("[0-9a-f-]{36}", "{id}") + ", 5,000 flats: " + bytes + " bytes, " + status);
            assertThat(bytes).as(b.getKey()).isGreaterThan(LIMIT).isLessThan(LARGE);
            assertThat(status).as(b.getKey()).isIn(400, 404, 409, 422);
            tooLarge(send(request[0], request[1], bearer, b.getValue() + " ".repeat(LARGE + 1 - bytes)));
        }
        // every other address has the usual limit, also a neighbour of a large one
        tooLarge(send("POST", "/api/v1/one-time-charges/" + UUID.randomUUID() + "/cancel", bearer, "{\"reason\":\"" + "x".repeat(LIMIT) + "\"}"));
    }

    /** What the figures are based on: every request body of the API is looked at, so a new long list or a new long text makes this red and not a user. */
    @Test
    void theListOfLargeAddressesAndTheLongestTextFitTheRequestsOfTheApi() {
        Set<String> withLongLists = new TreeSet<>();
        int[] longestText = {0};
        for (var address : addresses.getHandlerMethods().entrySet()) {
            HandlerMethod method = address.getValue();
            for (MethodParameter p : method.getMethodParameters()) {
                if (p.hasParameterAnnotation(RequestBody.class) && look(p.getParameterType(), longestText, new HashSet<>())) {
                    withLongLists.addAll(address.getKey().getPatternValues());
                }
            }
        }
        assertThat(withLongLists).containsExactlyInAnyOrderElementsOf(limits.jsonLargePaths().stream().map(p -> p.replace("*", "{id}")).toList());
        System.out.println("JsonBodyLimitIT: the largest @Size of a text is " + longestText[0] + ", the longest text without one " + NoticeRules.TEXT_MAX);
        assertThat(limits.jsonMaxString()).isGreaterThanOrEqualTo(2 * Math.max(longestText[0], NoticeRules.TEXT_MAX)); // twice: an emoji is two characters
    }

    /** True when the type may hold a list of more than 200 elements; collects the largest {@code @Size} of a text. */
    private static boolean look(Class<?> type, int[] longestText, Set<Class<?>> seen) {
        if (!type.isRecord() || !seen.add(type)) {
            return false;
        }
        boolean longList = false;
        for (RecordComponent c : type.getRecordComponents()) {
            Size size = sizeOf(type, c);
            if (Collection.class.isAssignableFrom(c.getType())) {
                longList |= size != null && size.max() > RequestListGuard.MAX_WITHOUT_SIZE;
                for (Class<?> element : elementsOf(c)) {
                    longList |= look(element, longestText, seen);
                }
            } else if (c.getType() == String.class && size != null) {
                longestText[0] = Math.max(longestText[0], size.max());
            } else {
                longList |= look(c.getType(), longestText, seen);
            }
        }
        return longList;
    }

    private static Size sizeOf(Class<?> type, RecordComponent c) {
        try {
            return type.getDeclaredField(c.getName()).getAnnotation(Size.class);
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(e);
        }
    }

    private static List<Class<?>> elementsOf(RecordComponent c) {
        return c.getGenericType() instanceof java.lang.reflect.ParameterizedType p
                ? Arrays.stream(p.getActualTypeArguments()).filter(a -> a instanceof Class<?>).<Class<?>>map(a -> (Class<?>) a).toList() : List.of();
    }

    // ---- uploads keep their own limit

    @Test
    void anUploadOf5MbPassesAndALargerOneIsAFileThatIsTooLarge() throws Exception {
        String bearer = login.active(Set.of(Role.SOCIETY_ADMIN)).bearer();
        assertThat(upload(bearer, 5 * 1024 * 1024).statusCode()).isEqualTo(201);
        HttpResponse<String> over = upload(bearer, 5 * 1024 * 1024 + 1);
        assertThat(over.statusCode()).isEqualTo(413);
        assertThat((String) JsonPath.read(over.body(), "$.code")).isEqualTo("FILE_TOO_LARGE");
    }

    private HttpResponse<String> upload(String bearer, int bytes) throws Exception {
        byte[] start = "%PDF-1.4\n".getBytes(StandardCharsets.US_ASCII);
        byte[] end = "\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes("--hspfile\r\nContent-Disposition: form-data; name=\"file\"; filename=\"bill.pdf\"\r\nContent-Type: application/pdf\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
        out.writeBytes(start);
        out.writeBytes(new byte[bytes - start.length - end.length]);
        out.writeBytes(end);
        out.writeBytes("\r\n--hspfile--\r\n".getBytes(StandardCharsets.US_ASCII));
        return send("POST", "/api/v1/expense-files", bearer, "multipart/form-data; boundary=hspfile", out.toByteArray(), false, "en");
    }
}
