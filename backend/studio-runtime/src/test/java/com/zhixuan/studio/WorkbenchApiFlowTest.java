package com.zhixuan.studio;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class WorkbenchApiFlowTest {

    @LocalServerPort
    int port;

    @Autowired
    JsonMapper objectMapper;

    @Autowired
    JdbcClient jdbcClient;

    RestTestClient client;

    @BeforeEach
    void setUp() {
        client = RestTestClient.bindToServer().baseUrl("http://127.0.0.1:" + port).build();
    }

    @Test
    void createsProjectAndReturnsInitialDocument() {
        LoginResult login = login();
        CreatedProject project = createProject(login, UUID.randomUUID(), "测试作品");

        assertThat(project.revision()).isEqualTo(1);
        client.get().uri("/api/v2/projects")
                .header(HttpHeaders.COOKIE, login.cookie())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.items").isNotEmpty();

        client.get().uri("/api/v2/projects/{id}", project.id())
                .header(HttpHeaders.COOKIE, login.cookie())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.title").isEqualTo("测试作品")
                .jsonPath("$.status").isEqualTo("active")
                .jsonPath("$.revision").isEqualTo(1);

        client.get().uri("/api/v2/projects/{id}/document", project.id())
                .header(HttpHeaders.COOKIE, login.cookie())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.projectId").isEqualTo(project.id().toString())
                .jsonPath("$.revision").isEqualTo(1)
                .jsonPath("$.document.meta.schemaVersion").isEqualTo(1)
                .jsonPath("$.document.maps").isEmpty();
    }

    @Test
    void savesDocumentAndRejectsStaleRevision() {
        LoginResult login = login();
        CreatedProject project = createProject(login, UUID.randomUUID(), "冲突测试");

        String firstDocument = validDocument().replace(
                "\"characters\": []",
                "\"characters\": [{\"id\":\"ch_01\",\"name\":\"林砚\"}]"
        );
        saveDocument(login, project.id(), UUID.randomUUID(), 1, firstDocument)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.revision").isEqualTo(2);

        client.get().uri("/api/v2/projects/{id}/document", project.id())
                .header(HttpHeaders.COOKIE, login.cookie())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.revision").isEqualTo(2)
                .jsonPath("$.document.characters[0].name").isEqualTo("林砚");

        saveDocument(login, project.id(), UUID.randomUUID(), 1, firstDocument)
                .exchange()
                .expectStatus().isEqualTo(409)
                .expectBody()
                .jsonPath("$.error.code").isEqualTo("VERSION_CONFLICT")
                .jsonPath("$.error.details.currentRevision").isEqualTo(2);
    }

    @Test
    void replaysIdempotentCreateAndRejectsPayloadMismatch() {
        LoginResult login = login();
        UUID key = UUID.randomUUID();
        CreatedProject first = createProject(login, key, "幂等作品");
        CreatedProject replay = createProject(login, key, "幂等作品");

        assertThat(replay.id()).isEqualTo(first.id());
        assertThat(replay.revision()).isEqualTo(first.revision());

        createProjectRaw(login, key, "不同载荷")
                .exchange()
                .expectStatus().isEqualTo(409)
                .expectBody()
                .jsonPath("$.error.code").isEqualTo("IDEMPOTENCY_PAYLOAD_MISMATCH");
    }

    @Test
    void updatesProjectMetadataWithRevisionGuard() {
        LoginResult login = login();
        CreatedProject project = createProject(login, UUID.randomUUID(), "原名");

        client.patch().uri("/api/v2/projects/{id}", project.id())
                .header(HttpHeaders.COOKIE, login.cookie())
                .header("X-CSRF-Token", login.csrf())
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"baseRevision\":1,\"title\":\"新名\"}")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.title").isEqualTo("新名")
                .jsonPath("$.revision").isEqualTo(2);

        client.patch().uri("/api/v2/projects/{id}", project.id())
                .header(HttpHeaders.COOKIE, login.cookie())
                .header("X-CSRF-Token", login.csrf())
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"baseRevision\":1,\"title\":\"旧版本改名\"}")
                .exchange()
                .expectStatus().isEqualTo(409)
                .expectBody()
                .jsonPath("$.error.code").isEqualTo("VERSION_CONFLICT")
                .jsonPath("$.error.details.currentRevision").isEqualTo(2);
    }

    @Test
    void archiveBlocksDocumentWrites() {
        LoginResult login = login();
        CreatedProject project = createProject(login, UUID.randomUUID(), "归档测试");

        client.delete().uri("/api/v2/projects/{id}", project.id())
                .header(HttpHeaders.COOKIE, login.cookie())
                .header("X-CSRF-Token", login.csrf())
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .exchange()
                .expectStatus().isNoContent();

        saveDocument(login, project.id(), UUID.randomUUID(), 1, validDocument())
                .exchange()
                .expectStatus().isEqualTo(409)
                .expectBody()
                .jsonPath("$.error.code").isEqualTo("PROJECT_ARCHIVED");

        client.get().uri("/api/v2/projects/{id}", project.id())
                .header(HttpHeaders.COOKIE, login.cookie())
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.status").isEqualTo("archived");
    }

    @Test
    void requiresCsrfAndIdempotencyForWrites() {
        LoginResult login = login();

        client.post().uri("/api/v2/projects")
                .header(HttpHeaders.COOKIE, login.cookie())
                .contentType(MediaType.APPLICATION_JSON)
                .body(createBody("缺少 CSRF"))
                .exchange()
                .expectStatus().isForbidden()
                .expectBody().jsonPath("$.error.code").isEqualTo("CSRF_TOKEN_MISMATCH");

        client.post().uri("/api/v2/projects")
                .header(HttpHeaders.COOKIE, login.cookie())
                .header("X-CSRF-Token", login.csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .body(createBody("缺少幂等键"))
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.error.code").isEqualTo("VALIDATION_ERROR");
    }

    @Test
    void rejectsInvalidWorkbenchDocument() {
        LoginResult login = login();
        CreatedProject project = createProject(login, UUID.randomUUID(), "非法文档");

        saveDocument(login, project.id(), UUID.randomUUID(), 1, "{\"meta\":{\"schemaVersion\":1}}")
                .exchange()
                .expectStatus().isEqualTo(422)
                .expectBody().jsonPath("$.error.code").isEqualTo("WORKBENCH_DOCUMENT_INVALID");
    }

    @Test
    void runsConsistencyChecksAgainstSavedDocument() {
        LoginResult login = login();
        CreatedProject project = createProject(login, UUID.randomUUID(), "一致性检查");
        String inconsistent = validDocument().replace(
                "\"characters\": []",
                "\"characters\": [{\"id\":\"ch_01\",\"name\":\"林砚\",\"factionId\":\"missing\"}]"
        );
        saveDocument(login, project.id(), UUID.randomUUID(), 1, inconsistent)
                .exchange()
                .expectStatus().isOk();

        client.post().uri("/api/v2/projects/{id}/consistency-checks", project.id())
                .header(HttpHeaders.COOKIE, login.cookie())
                .header("X-CSRF-Token", login.csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .body("{}")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.revision").isEqualTo(2)
                .jsonPath("$.errorCount").isEqualTo(1)
                .jsonPath("$.issues[0].rule").isEqualTo("REFERENCE_INTEGRITY");
    }

    @Test
    void createsSnapshotsAndRestoresThemWithVersioning() {
        LoginResult login = login();
        CreatedProject project = createProject(login, UUID.randomUUID(), "快照测试");
        String first = withCharacter("林砚");
        String second = withCharacter("沈鹤");

        saveDocument(login, project.id(), UUID.randomUUID(), 1, first)
                .exchange()
                .expectStatus().isOk();
        var snapshotResult = client.post().uri("/api/v2/projects/{id}/snapshots", project.id())
                .header(HttpHeaders.COOKIE, login.cookie())
                .header("X-CSRF-Token", login.csrf())
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"label\":\"林砚基线\"}")
                .exchange()
                .expectStatus().isCreated()
                .expectBody(String.class)
                .returnResult();
        JsonNode snapshot = read(snapshotResult.getResponseBody());
        assertThat(snapshot.path("projectRevision").asLong()).isEqualTo(2);

        saveDocument(login, project.id(), UUID.randomUUID(), 2, second)
                .exchange()
                .expectStatus().isOk();
        client.post().uri("/api/v2/projects/{id}/snapshots/{snapshotId}/restore", project.id(), snapshot.path("id").asText())
                .header(HttpHeaders.COOKIE, login.cookie())
                .header("X-CSRF-Token", login.csrf())
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"baseRevision\":3}")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.revision").isEqualTo(4);

        client.get().uri("/api/v2/projects/{id}/document", project.id())
                .header(HttpHeaders.COOKIE, login.cookie())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.revision").isEqualTo(4)
                .jsonPath("$.document.characters[0].name").isEqualTo("林砚");
        client.get().uri("/api/v2/projects/{id}/snapshots", project.id())
                .header(HttpHeaders.COOKIE, login.cookie())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.items[0].reason").exists();
    }

    @Test
    void exportsJsonAndImportsItAsANewProject() {
        LoginResult login = login();
        CreatedProject project = createProject(login, UUID.randomUUID(), "原始作品");
        String document = withCharacter("林砚");
        saveDocument(login, project.id(), UUID.randomUUID(), 1, document)
                .exchange()
                .expectStatus().isOk();

        var exportResult = client.get().uri("/api/v2/projects/{id}/exports/json", project.id())
                .header(HttpHeaders.COOKIE, login.cookie())
                .exchange()
                .expectStatus().isOk()
                .expectHeader().contentType(MediaType.APPLICATION_JSON)
                .expectHeader().valueMatches(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"workbench-backup.json\"")
                .expectBody(String.class)
                .returnResult();
        String backup = exportResult.getResponseBody();
        assertThat(read(backup).path("digestSha256").asText()).hasSize(64);

        client.post().uri("/api/v2/project-imports/preview")
                .header(HttpHeaders.COOKIE, login.cookie())
                .header("X-CSRF-Token", login.csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .body(backup)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.valid").isEqualTo(true)
                .jsonPath("$.counts.characters").isEqualTo(1);

        client.post().uri("/api/v2/project-imports")
                .header(HttpHeaders.COOKIE, login.cookie())
                .header("X-CSRF-Token", login.csrf())
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(backup)
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.title").isEqualTo("原始作品")
                .jsonPath("$.revision").isEqualTo(1);
    }

    @Test
    void exportsChapterPackAndOutlineCsv() {
        LoginResult login = login();
        CreatedProject project = createProject(login, UUID.randomUUID(), "导出测试");
        String document = withChapter();
        saveDocument(login, project.id(), UUID.randomUUID(), 1, document)
                .exchange()
                .expectStatus().isOk();

        client.get().uri("/api/v2/projects/{id}/exports/chapter-packs/cap1?format=markdown", project.id())
                .header(HttpHeaders.COOKIE, login.cookie())
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .value(body -> assertThat(body).contains("第一章", "林砚", "问剑峰"));
        client.get().uri("/api/v2/projects/{id}/exports/outline.csv", project.id())
                .header(HttpHeaders.COOKIE, login.cookie())
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .value(body -> assertThat(body).startsWith("\uFEFF卷,篇,章序"));
    }

    private String withCharacter(String name) {
        return validDocument().replace("\"characters\": []",
                "\"characters\": [{\"id\":\"ch_01\",\"name\":\"" + name + "\",\"relations\":[],\"powerTrack\":[],\"tags\":[]}]");
    }

    private String withChapter() {
        return withCharacter("林砚").replace(
                "\"locations\": []",
                "\"locations\": [{\"id\":\"loc_01\",\"name\":\"问剑峰\",\"type\":\"sect\"}]"
        ).replace(
                "\"outline\": { \"volumes\": [] }",
                "\"outline\": {\"volumes\":[{\"id\":\"vol_01\",\"order\":1,\"title\":\"第一卷\",\"arcs\":[{\"id\":\"arc_01\",\"order\":1,\"title\":\"第一篇\",\"chapters\":[{\"id\":\"cap1\",\"order\":1,\"title\":\"第一章\",\"summary\":\"试剑\",\"beats\":[],\"povCharacterId\":\"ch_01\",\"locationIds\":[\"loc_01\"],\"characterIds\":[\"ch_01\"],\"foreshadowingIds\":[],\"status\":\"pending\",\"wordCount\":0,\"conflictLevel\":0,\"notes\":\"\"}]}]}]}"
        );
    }

    @Test
    void persistsLoginSessionInPostgres() {
        LoginResult login = login();

        Long count = jdbcClient.sql("select count(*) from auth_session where author_id = :authorId")
                .param("authorId", login.authorId())
                .query(Long.class)
                .single();

        assertThat(count).isGreaterThan(0);
    }

    @Test
    void unknownProjectReturnsNotFound() {
        LoginResult login = login();
        client.get().uri("/api/v2/projects/{id}", UUID.randomUUID())
                .header(HttpHeaders.COOKIE, login.cookie())
                .exchange()
                .expectStatus().isNotFound()
                .expectBody().jsonPath("$.error.code").isEqualTo("NOT_FOUND");
    }

    private LoginResult login() {
        var result = client.post().uri("/api/v2/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"username\":\"author\",\"password\":\"e2e-passphrase\",\"deviceName\":\"Workbench API Test\"}")
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .returnResult();
        HttpHeaders headers = result.getResponseHeaders();
        String session = cookieFrom(headers, "zx_session");
        String csrf = cookieFrom(headers, "csrf_token");
        JsonNode body = read(result.getResponseBody());
        return new LoginResult(session, csrf, UUID.fromString(body.path("authorId").asText()),
                "zx_session=" + session + "; csrf_token=" + csrf);
    }

    private CreatedProject createProject(LoginResult login, UUID key, String title) {
        var result = createProjectRaw(login, key, title)
                .exchange()
                .expectStatus().isCreated()
                .expectBody(String.class)
                .returnResult();
        JsonNode body = read(result.getResponseBody());
        return new CreatedProject(UUID.fromString(body.path("id").asText()), body.path("revision").asLong());
    }

    private RestTestClient.RequestHeadersSpec<?> createProjectRaw(LoginResult login, UUID key, String title) {
        return client.post().uri("/api/v2/projects")
                .header(HttpHeaders.COOKIE, login.cookie())
                .header("X-CSRF-Token", login.csrf())
                .header("Idempotency-Key", key.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(createBody(title));
    }

    private RestTestClient.RequestHeadersSpec<?> saveDocument(LoginResult login, UUID projectId, UUID key,
                                                               long baseRevision, String document) {
        return client.put().uri("/api/v2/projects/{id}/document", projectId)
                .header(HttpHeaders.COOKIE, login.cookie())
                .header("X-CSRF-Token", login.csrf())
                .header("Idempotency-Key", key.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"baseRevision\":" + baseRevision + ",\"document\":" + document + "}");
    }
    private String createBody(String title) {
        return "{\"title\":\"" + title + "\",\"authorName\":\"作者\",\"template\":\"blank\"}";
    }

    private JsonNode read(String json) {
        return objectMapper.readTree(json);
    }

    private static String cookieFrom(HttpHeaders headers, String name) {
        List<String> cookies = headers.getOrEmpty(HttpHeaders.SET_COOKIE);
        return cookies.stream()
                .filter(header -> header.startsWith(name + "="))
                .map(header -> header.substring(name.length() + 1).split(";")[0])
                .findFirst()
                .orElse("");
    }

    private static String validDocument() {
        return """
                {
                  "meta": { "schemaVersion": 1 },
                  "master": {
                    "logline": "", "coreConflict": "", "theme": "", "ending": "", "powerCurve": ""
                  },
                  "world": [],
                  "powerSystem": {
                    "mainLine": { "name": "境界体系", "levels": [] },
                    "branches": [],
                    "resources": []
                  },
                  "characters": [],
                  "factions": [],
                  "locations": [],
                  "maps": [],
                  "eras": [],
                  "timeline": [],
                  "outline": { "volumes": [] },
                  "foreshadowing": [],
                  "glossary": [],
                  "inbox": [],
                  "settings": {
                    "automaticChecks": true,
                    "rules": {
                      "referenceIntegrity": true,
                      "forbiddenVariant": true,
                      "powerLevelOverLimit": true,
                      "powerLevelRegression": true,
                      "timelineConflict": true,
                      "foreshadowOverdue": true,
                      "geographyConflict": true,
                      "characterAbsence": true,
                      "factionIsolation": true
                    },
                    "thresholds": {
                      "foreshadowOverdueChapters": 30,
                      "characterAbsenceChapters": 40
                    }
                  }
                }
                """;
    }

    private record LoginResult(String session, String csrf, UUID authorId, String cookie) {
    }

    private record CreatedProject(UUID id, long revision) {
    }
}
