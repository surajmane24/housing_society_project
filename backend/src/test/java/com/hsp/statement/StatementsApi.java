package com.hsp.statement;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.billing.PaymentsApi;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Test helper of the bank statements: files, and the calls with a file, through the real API. Every text is made up. */
public class StatementsApi extends PaymentsApi {

    public static final String API = "/api/v1/bank-statements";
    public static final String LINES = "/api/v1/bank-statement-lines";
    public static final String RUNS = "/api/v1/bank-statement-record-runs";
    /** The headings of {@link #csv}. */
    public static final String HEADINGS = "Txn Date,Narration,Chq/Ref No,Withdrawal Amt,Deposit Amt";
    static final JsonMapper JSON = JsonMapper.builder().build();

    public StatementsApi(MockMvc mvc) {
        super(mvc);
    }

    public ResultActions patch(LoggedIn who, String path, String body) throws Exception {
        return mvc().perform(MockMvcRequestBuilders.patch(path).header("Authorization", who.bearer()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    /** @param key null leaves the {@code Idempotency-Key} out */
    public ResultActions post(LoggedIn who, String path, String key, String body) throws Exception {
        MockHttpServletRequestBuilder b = MockMvcRequestBuilders.post(path).header("Authorization", who.bearer()).contentType(MediaType.APPLICATION_JSON).content(body);
        return mvc().perform(key == null ? b : b.header("Idempotency-Key", key));
    }

    /** Each row: date, bank text, reference, money in; {@code |} divides them. */
    public static byte[] csv(String... rows) {
        StringBuilder out = new StringBuilder(HEADINGS).append('\n');
        for (String row : rows) {
            String[] c = row.split("\\|", -1);
            out.append(c[0]).append(",\"").append(c[1]).append("\",").append(c[2]).append(",,").append(c[3]).append('\n');
        }
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }

    public static byte[] sample(String type) throws IOException {
        return Files.readAllBytes(Path.of("../packages/shared/test-fixtures/bank-statement/made-up-statement." + type));
    }

    public String account(LoggedIn who, String name) throws Exception {
        return read(post(who, "/api/v1/bank-accounts", "{\"name\":\"" + name + "\",\"last4\":\"4321\"}").andExpect(status().isCreated()), "$.id");
    }

    public ResultActions preview(LoggedIn who, String account, byte[] file, String layout) throws Exception {
        MockMultipartHttpServletRequestBuilder b = multipart(API + "/preview").file(new MockMultipartFile("file", "statement.bin", "application/octet-stream", file));
        b.param("bankAccountId", account).header("Authorization", who.bearer());
        if (layout != null) {
            b.param("layout", layout);
        }
        return mvc().perform(b);
    }

    /** What the screen sends to save a file; a value of null leaves the field out. */
    public static Map<String, String> form(String account, String hash, String layout) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("bankAccountId", account);
        m.put("fileHash", hash);
        m.put("layout", layout);
        return m;
    }

    public ResultActions save(LoggedIn who, String key, byte[] file, String fileName, Map<String, String> form) throws Exception {
        MockMultipartHttpServletRequestBuilder b = multipart(API).file(new MockMultipartFile("file", fileName, "application/octet-stream", file));
        b.header("Authorization", who.bearer());
        if (key != null) {
            b.header("Idempotency-Key", key);
        }
        form.forEach((k, v) -> {
            if (v != null) {
                b.param(k, v);
            }
        });
        return mvc().perform(b);
    }

    public static Map<String, String> confirmed(String account, JsonNode preview) {
        return form(account, preview.get("fileHash").asString(), preview.get("layout").toString());
    }

    public JsonNode seen(LoggedIn who, String account, byte[] file) throws Exception {
        return body(preview(who, account, file, null).andExpect(status().isOk()));
    }

    /** Looks at the file and saves it with the columns HSP found. */
    public JsonNode upload(LoggedIn who, String account, byte[] file) throws Exception {
        return body(save(who, UUID.randomUUID().toString(), file, "statement.csv", confirmed(account, seen(who, account, file))).andExpect(status().isCreated()));
    }

    public static JsonNode body(ResultActions result) throws Exception {
        return JSON.readTree(result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
    }
}
