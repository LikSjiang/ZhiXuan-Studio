package com.zhixuan.studio;

import com.zhixuan.studio.common.error.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class StageAFlowTest {

    private static final String PASSPHRASE = "correct horse battery staple";
    private static final String EMPTY_DOC = "{\"format\":\"zx-canonical\",\"formatVersion\":1,\"blocks\":[]}";

    @LocalServerPort
    int port;

    @Autowired
    JdbcClient jdbcClient;

    RestTestClient client;
    JsonMapper jsonMapper = JsonMapper.builder().build();

    private record Login(String session, String csrf, HttpHeaders headers) {
    }

    @BeforeEach
    void setUp() {
        client = RestTestClient.bindToServer().baseUrl("http://127.0.0.1:" + port).build();
        jdbcClient.sql("update sync_conflict set status = 'resolved', resolved_at = now() where status = 'open'")
                .update();
    }

    @Test
    void editorsSyncOutlineBackupAndRestoreFlow() throws Exception {
        Login login = login("Stage A");
        String idempotency = UUID.randomUUID().toString();
        JsonNode book = postJson("/api/v1/books", login, idempotency, "{\"title\":\"离线长篇\",\"description\":\"阶段 A\"}")
                .expectStatus().isCreated().expectBody(JsonNode.class).returnResult().getResponseBody();
        assertThat(book.get("id").asText()).isNotBlank();
        UUID bookId = UUID.fromString(book.get("id").asText());

        JsonNode replay = postJson("/api/v1/books", login, idempotency, "{\"title\":\"离线长篇\",\"description\":\"阶段 A\"}")
                .expectStatus().isCreated().expectBody(JsonNode.class).returnResult().getResponseBody();
        assertThat(replay.get("id").asText()).isEqualTo(book.get("id").asText());

        postJson("/api/v1/books", login, idempotency, "{\"title\":\"另一个标题\"}")
                .expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.error.code").isEqualTo("IDEMPOTENCY_PAYLOAD_MISMATCH");

        JsonNode chapter = postJson("/api/v1/books/" + bookId + "/chapters", login, null,
                "{\"title\":\"第一章\",\"afterChapterId\":null,\"baseTimelineRevision\":1}")
                .expectStatus().isCreated().expectBody(JsonNode.class).returnResult().getResponseBody();
        UUID chapterId = UUID.fromString(chapter.get("id").asText());

        JsonNode saved = postJson("/api/v1/books/" + bookId + "/chapters/" + chapterId + "/saves", login, null,
                "{\"baseVersion\":1,\"canonicalDoc\":{\"format\":\"zx-canonical\",\"formatVersion\":1,\"blocks\":["
                        + "{\"type\":\"paragraph\",\"level\":null,\"text\":\"第一章正文\",\"marks\":[]}]},"
                        + "\"saveReason\":\"manual\",\"clientSavedAt\":null}")
                .expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody();
        assertThat(saved.get("version").asLong()).isEqualTo(2);

        client.get().uri("/api/v1/books/{bookId}/chapters/{chapterId}", bookId, chapterId)
                .header(HttpHeaders.COOKIE, cookie(login))
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.document.version").isEqualTo(2)
                .jsonPath("$.wordCount").isEqualTo(5);

        postJson("/api/v1/books/" + bookId + "/chapters/" + chapterId + "/saves", login, null,
                "{\"baseVersion\":1,\"canonicalDoc\":" + EMPTY_DOC + ",\"saveReason\":\"autosave\"}")
                .expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.error.code").isEqualTo("VERSION_CONFLICT");

        client.get().uri("/api/v1/books/{bookId}/chapters/{chapterId}/revisions", bookId, chapterId)
                .header(HttpHeaders.COOKIE, cookie(login))
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.items.length()").isEqualTo(1);

        JsonNode outline = postJson("/api/v1/books/" + bookId + "/outline/nodes", login, null,
                "{\"type\":\"overview\",\"title\":\"总纲\",\"parentId\":null,\"baseVersion\":1,"
                        + "\"status\":\"planned\",\"pacingTags\":[\"快\"]}")
                .expectStatus().isCreated().expectBody(JsonNode.class).returnResult().getResponseBody();
        UUID outlineId = UUID.fromString(outline.get("id").asText());
        JsonNode child = postJson("/api/v1/books/" + bookId + "/outline/nodes", login, null,
                "{\"type\":\"arc\",\"title\":\"第一弧\",\"parentId\":\"" + outlineId + "\",\"baseVersion\":2}")
                .expectStatus().isCreated().expectBody(JsonNode.class).returnResult().getResponseBody();
        UUID childId = UUID.fromString(child.get("id").asText());
        client.patch().uri("/api/v1/books/{bookId}/outline/nodes/{nodeId}", bookId, outlineId)
                .header(HttpHeaders.COOKIE, cookie(login))
                .header("X-CSRF-Token", login.csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"baseVersion\":1,\"parentId\":\"" + childId + "\"}")
                .exchange()
                .expectStatus().isEqualTo(422)
                .expectBody().jsonPath("$.error.code").isEqualTo("VALIDATION_ERROR");

        JsonNode pulled = client.get().uri("/api/v1/books/{bookId}/sync/pull", bookId)
                .header(HttpHeaders.COOKIE, cookie(login))
                .exchange().expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody();
        assertThat(pulled.get("changes").size()).isGreaterThan(0);
        String cursor = pulled.get("nextCursor").asText();

        UUID mutationId = UUID.randomUUID();
        String push = "{\"operations\":[{\"mutationId\":\"" + mutationId + "\",\"objectType\":\"document\","
                + "\"objectId\":\"" + saved.get("documentId").asText() + "\",\"operation\":\"update\","
                + "\"baseVersion\":2,\"payload\":{\"chapterId\":\"" + chapterId + "\",\"baseVersion\":2,"
                + "\"canonicalDoc\":{\"format\":\"zx-canonical\",\"formatVersion\":1,\"blocks\":["
                + "{\"type\":\"paragraph\",\"text\":\"离线更新\",\"marks\":[]}]},\"saveReason\":\"autosave\"},"
                + "\"localSequence\":1}]}";
        postJson("/api/v1/books/" + bookId + "/sync/push", login, null, push)
                .expectStatus().isOk()
                .expectBody().jsonPath("$.applied.length()").isEqualTo(1)
                .jsonPath("$.conflicted.length()").isEqualTo(0);

        String conflictPush = "{\"operations\":[{\"mutationId\":\"" + UUID.randomUUID()
                + "\",\"objectType\":\"document\",\"objectId\":\"" + saved.get("documentId").asText()
                + "\",\"operation\":\"update\",\"baseVersion\":2,\"payload\":{\"chapterId\":\"" + chapterId
                + "\",\"baseVersion\":2,\"canonicalDoc\":" + EMPTY_DOC + ",\"saveReason\":\"autosave\"},"
                + "\"localSequence\":1}]}";
        postJson("/api/v1/books/" + bookId + "/sync/push", login, null, conflictPush)
                .expectStatus().isOk()
                .expectBody().jsonPath("$.conflicted.length()").isEqualTo(1)
                .jsonPath("$.conflicted[0].conflictKind").isEqualTo("text");

        String resolvePush = "{\"operations\":[{\"mutationId\":\"" + UUID.randomUUID()
                + "\",\"objectType\":\"document\",\"objectId\":\"" + saved.get("documentId").asText()
                + "\",\"operation\":\"update\",\"baseVersion\":3,\"payload\":{\"chapterId\":\"" + chapterId
                + "\",\"baseVersion\":3,\"canonicalDoc\":{\"format\":\"zx-canonical\",\"formatVersion\":1,\"blocks\":["
                + "{\"type\":\"paragraph\",\"text\":\"冲突已处理\",\"marks\":[]}]},\"saveReason\":\"manual\"},"
                + "\"localSequence\":1}]}";
        postJson("/api/v1/books/" + bookId + "/sync/push", login, null, resolvePush)
                .expectStatus().isOk()
                .expectBody().jsonPath("$.applied.length()").isEqualTo(1)
                .jsonPath("$.conflicted.length()").isEqualTo(0);

        client.get().uri("/api/v1/books/{bookId}/offline-manifest", bookId)
                .header(HttpHeaders.COOKIE, cookie(login))
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.items[?(@.kind == 'document')]").isNotEmpty()
                .jsonPath("$.omissions[?(@.kind == 'attachment')]").isNotEmpty();

        JsonNode backup = postJson("/api/v1/backups", login, UUID.randomUUID().toString(),
                "{\"recoveryPassphrase\":\"" + PASSPHRASE + "\",\"sendEmail\":false,\"retentionDays\":7}")
                .expectStatus().isAccepted().expectBody(JsonNode.class).returnResult().getResponseBody();
        assertThat(backup.get("status").asText()).isEqualTo("ready");
        assertThat(backup.get("package").get("downloadable").asBoolean()).isTrue();
        UUID backupId = UUID.fromString(backup.get("backupId").asText());
        byte[] packageBytes = download("/api/v1/backups/" + backupId + "/download", login);
        assertThat(packageBytes.length).isGreaterThan(100);

        JsonNode wrong = restore(login, packageBytes, "definitely wrong passphrase");
        assertThat(wrong.get("status").asText()).isEqualTo("failed");
        assertThat(wrong.get("verification").get("passphraseValid").asBoolean()).isFalse();

        JsonNode restored = restore(login, packageBytes, PASSPHRASE);
        assertThat(restored.get("status").asText()).isEqualTo("ready");
        assertThat(restored.get("verification").get("integrityValid").asBoolean()).isTrue();
        UUID restoreId = UUID.fromString(restored.get("restoreId").asText());

        JsonNode preview = postJson("/api/v1/restores/" + restoreId + "/switch-previews", login, null, "")
                .expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody();
        String switchBody = "{\"confirmed\":true,\"previewId\":\"" + preview.get("previewId").asText()
                + "\",\"fingerprint\":\"" + preview.get("fingerprint").asText() + "\"}";
        postJson("/api/v1/restores/" + restoreId + "/switch", login, UUID.randomUUID().toString(), switchBody)
                .expectStatus().isOk()
                .expectBody().jsonPath("$.activeWorkspaceId").isEqualTo(restored.get("workspaceCopyId").asText());

        client.get().uri("/api/v1/books")
                .header(HttpHeaders.COOKIE, cookie(login))
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.items[0].title").isEqualTo("离线长篇");
    }

    @Test
    void pushBatchAppliesValidOperationsAndReportsRejectedOnesWithoutRedo() {
        Login login = login("Stage A batch");
        JsonNode book = postJson("/api/v1/books", login, UUID.randomUUID().toString(),
                "{\"title\":\"部分成功批次\",\"description\":\"逐操作回执\"}")
                .expectStatus().isCreated().expectBody(JsonNode.class).returnResult().getResponseBody();
        UUID bookId = UUID.fromString(book.get("id").asText());
        JsonNode chapter = postJson("/api/v1/books/" + bookId + "/chapters", login, null,
                "{\"title\":\"第一章\",\"afterChapterId\":null,\"baseTimelineRevision\":1}")
                .expectStatus().isCreated().expectBody(JsonNode.class).returnResult().getResponseBody();
        UUID chapterId = UUID.fromString(chapter.get("id").asText());
        JsonNode saved = postJson("/api/v1/books/" + bookId + "/chapters/" + chapterId + "/saves", login, null,
                "{\"baseVersion\":1,\"canonicalDoc\":{\"format\":\"zx-canonical\",\"formatVersion\":1,\"blocks\":["
                        + "{\"type\":\"paragraph\",\"level\":null,\"text\":\"初始正文\",\"marks\":[]}]},"
                        + "\"saveReason\":\"manual\",\"clientSavedAt\":null}")
                .expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody();

        UUID appliedMutation = UUID.randomUUID();
        UUID rejectedMutation = UUID.randomUUID();
        String batch = "{\"operations\":["
                + "{\"mutationId\":\"" + appliedMutation + "\",\"objectType\":\"document\","
                + "\"objectId\":\"" + saved.get("documentId").asText() + "\",\"operation\":\"update\","
                + "\"baseVersion\":2,\"payload\":{\"chapterId\":\"" + chapterId + "\",\"baseVersion\":2,"
                + "\"canonicalDoc\":{\"format\":\"zx-canonical\",\"formatVersion\":1,\"blocks\":["
                + "{\"type\":\"paragraph\",\"text\":\"批次内成功\",\"marks\":[]}]},\"saveReason\":\"manual\"},"
                + "\"localSequence\":1},"
                + "{\"mutationId\":\"" + rejectedMutation + "\",\"objectType\":\"mystery\","
                + "\"objectId\":\"" + UUID.randomUUID() + "\",\"operation\":\"update\",\"baseVersion\":1,"
                + "\"payload\":{},\"localSequence\":2}]}";

        postJson("/api/v1/books/" + bookId + "/sync/push", login, null, batch)
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.applied.length()").isEqualTo(1)
                .jsonPath("$.applied[0].mutationId").isEqualTo(appliedMutation.toString())
                .jsonPath("$.rejected.length()").isEqualTo(1)
                .jsonPath("$.rejected[0].mutationId").isEqualTo(rejectedMutation.toString())
                .jsonPath("$.rejected[0].code").isEqualTo("VALIDATION_ERROR");

        postJson("/api/v1/books/" + bookId + "/sync/push", login, null, batch)
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.applied.length()").isEqualTo(1)
                .jsonPath("$.rejected.length()").isEqualTo(1);

        client.get().uri("/api/v1/books/{bookId}/chapters/{chapterId}", bookId, chapterId)
                .header(HttpHeaders.COOKIE, cookie(login))
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.document.version").isEqualTo(3);
    }

    @Test
    void chapterListAndRecycleFlowHandlesOptionalFilters() {
        Login login = login("Stage A recycle");
        JsonNode book = postJson("/api/v1/books", login, UUID.randomUUID().toString(),
                "{\"title\":\"回收站流程\",\"description\":\"列表与恢复\"}")
                .expectStatus().isCreated().expectBody(JsonNode.class).returnResult().getResponseBody();
        UUID bookId = UUID.fromString(book.get("id").asText());

        client.get().uri("/api/v1/books/{bookId}/chapters", bookId)
                .header(HttpHeaders.COOKIE, cookie(login))
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.items.length()").isEqualTo(0);

        JsonNode first = postJson("/api/v1/books/" + bookId + "/chapters", login, null,
                "{\"title\":\"保留章\",\"afterChapterId\":null,\"baseTimelineRevision\":1}")
                .expectStatus().isCreated().expectBody(JsonNode.class).returnResult().getResponseBody();
        JsonNode second = postJson("/api/v1/books/" + bookId + "/chapters", login, null,
                "{\"title\":\"待删章\",\"afterChapterId\":\"" + first.get("id").asText()
                        + "\",\"baseTimelineRevision\":2}")
                .expectStatus().isCreated().expectBody(JsonNode.class).returnResult().getResponseBody();
        UUID secondChapterId = UUID.fromString(second.get("id").asText());

        client.get().uri("/api/v1/books/{bookId}/chapters?includeDeleted=true", bookId)
                .header(HttpHeaders.COOKIE, cookie(login))
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.items.length()").isEqualTo(2);

        JsonNode detail = client.get().uri("/api/v1/books/{bookId}", bookId)
                .header(HttpHeaders.COOKIE, cookie(login))
                .exchange().expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody();
        long timelineRevision = detail.get("timelineRevision").asLong();
        JsonNode preview = postJson("/api/v1/books/" + bookId + "/chapter-delete-previews", login, null,
                "{\"chapterId\":\"" + secondChapterId + "\",\"baseTimelineRevision\":"
                        + timelineRevision + "}")
                .expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody();
        assertThat(preview.get("status").asText()).isEqualTo("READY");

        postJson("/api/v1/books/" + bookId + "/chapter-delete-previews/"
                        + preview.get("previewId").asText() + "/confirm", login, null,
                "{\"confirmed\":true,\"fingerprint\":\"" + preview.get("fingerprint").asText() + "\"}")
                .expectStatus().isOk();

        JsonNode recycle = client.get().uri("/api/v1/books/{bookId}/recycle", bookId)
                .header(HttpHeaders.COOKIE, cookie(login))
                .exchange().expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody();
        assertThat(recycle.get("items").size()).isEqualTo(1);
        UUID recycleEntryId = UUID.fromString(recycle.get("items").get(0).get("id").asText());

        postJson("/api/v1/books/" + bookId + "/recycle/" + recycleEntryId + "/restore", login, null,
                "{\"confirmed\":true,\"acknowledgedConflicts\":[]}")
                .expectStatus().isOk();
        client.get().uri("/api/v1/books/{bookId}/chapters", bookId)
                .header(HttpHeaders.COOKIE, cookie(login))
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.items.length()").isEqualTo(2);
        client.get().uri("/api/v1/books/{bookId}/recycle", bookId)
                .header(HttpHeaders.COOKIE, cookie(login))
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.items.length()").isEqualTo(0);
    }

    private Login login(String deviceName) {
        var result = client.post().uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"username\":\"author\",\"password\":\"e2e-passphrase\",\"deviceName\":\"" + deviceName + "\"}")
                .exchange().expectStatus().isOk().expectBody(String.class).returnResult();
        HttpHeaders headers = result.getResponseHeaders();
        String session = cookieFrom(headers, "zx_session");
        String csrf = cookieFrom(headers, "csrf_token");
        return new Login(session, csrf, headers);
    }

    private RestTestClient.ResponseSpec postJson(String path, Login login, String idempotency, String body) {
        RestTestClient.RequestBodySpec request = client.post().uri(path)
                .header(HttpHeaders.COOKIE, cookie(login))
                .header("X-CSRF-Token", login.csrf())
                .contentType(MediaType.APPLICATION_JSON);
        if (idempotency != null) {
            request.header("Idempotency-Key", idempotency);
        }
        return request.body(body).exchange();
    }

    private byte[] download(String path, Login login) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("Cookie", cookie(login))
                .GET().build();
        HttpResponse<byte[]> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofByteArray());
        assertThat(response.statusCode()).isEqualTo(200);
        return response.body();
    }

    private JsonNode restore(Login login, byte[] packageBytes, String passphrase) throws Exception {
        String boundary = "----zhixuan" + UUID.randomUUID();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"recoveryPassphrase\"\r\n\r\n"
                + passphrase + "\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"verifyOnly\"\r\n\r\nfalse\r\n")
                .getBytes(StandardCharsets.UTF_8));
        body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"backup.zxb\"\r\n"
                + "Content-Type: application/octet-stream\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(packageBytes);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/restores"))
                .header("Cookie", cookie(login))
                .header("X-CSRF-Token", login.csrf())
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
                .build();
        HttpResponse<byte[]> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofByteArray());
        assertThat(response.statusCode()).isEqualTo(202);
        return jsonMapper.readTree(response.body());
    }

    private static String cookie(Login login) {
        return "zx_session=" + login.session() + "; csrf_token=" + login.csrf();
    }

    private static String cookieFrom(HttpHeaders headers, String name) {
        List<String> cookies = headers.getOrEmpty(HttpHeaders.SET_COOKIE);
        return cookies.stream()
                .filter(header -> header.startsWith(name + "="))
                .map(header -> header.substring(name.length() + 1).split(";")[0])
                .findFirst()
                .orElseThrow();
    }
}
