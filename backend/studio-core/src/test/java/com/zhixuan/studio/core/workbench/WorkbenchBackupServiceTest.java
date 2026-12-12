package com.zhixuan.studio.core.workbench;

import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.WorkbenchBackup;
import com.zhixuan.studio.api.workbench.model.WorkbenchProjectSummary;
import com.zhixuan.studio.common.error.ApiException;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkbenchBackupServiceTest {

    private final JsonMapper objectMapper = JsonMapper.builder().build();
    private final WorkbenchDocumentValidator validator = new WorkbenchDocumentValidator(objectMapper);
    private final WorkbenchBackupService service = new WorkbenchBackupService(
            validator, new WorkbenchConsistencyChecker());

    @Test
    void exportsAndPreviewsCompleteBackup() {
        JsonNode document = document();
        WorkbenchProjectSummary project = new WorkbenchProjectSummary(
                UUID.randomUUID(), UUID.randomUUID(), "霜刃问天录", "作者", "active", 3, 1,
                Instant.now(), Instant.now());

        WorkbenchBackup backup = service.exportBackup(project, document);
        assertThat(backup.format()).isEqualTo(WorkbenchBackupService.BACKUP_FORMAT);
        assertThat(backup.digestSha256()).hasSize(64);
        assertThat(service.preview(backup).counts().chapters()).isEqualTo(1);
        assertThat(service.exportMarkdown(project, document)).contains("霜刃问天录", "第一章");
        assertThat(service.exportOutlineCsv(document)).startsWith("\uFEFF卷,篇,章序");
        assertThat(service.exportChapterPack(document, "cap1", "markdown")).contains("开章包", "林砚");
    }

    @Test
    void rejectsTamperedBackupDigest() {
        WorkbenchProjectSummary project = new WorkbenchProjectSummary(
                UUID.randomUUID(), UUID.randomUUID(), "测试作品", "作者", "active", 1, 1,
                Instant.now(), Instant.now());
        WorkbenchBackup original = service.exportBackup(project, document());
        WorkbenchBackup tampered = new WorkbenchBackup(original.format(), original.formatVersion(),
                original.exportedAt(), original.project(), "0".repeat(64), original.document());

        assertThatThrownBy(() -> service.preview(tampered))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).status().value()).isEqualTo(422));
    }

    private JsonNode document() {
        return objectMapper.readTree("""
                {
                  "meta": {"schemaVersion": 1},
                  "master": {"logline":"少年寻找断剑","coreConflict":"","theme":"","ending":"","powerCurve":""},
                  "world": [],
                  "powerSystem": {"mainLine":{"name":"境界","levels":[]},"branches":[],"resources":[]},
                  "characters": [{"id":"ch1","name":"林砚","role":"主角","relations":[],"powerTrack":[],"tags":[]}],
                  "factions": [],
                  "locations": [{"id":"loc1","name":"问剑峰","type":"sect","mapId":null,"eraIds":[],"parentId":null,"childMapId":null,"layerId":null,"x":null,"y":null,"scaleHint":"","desc":"剑峰","ownerFactionId":null,"revealChapterId":null}],
                  "maps": [],
                  "eras": [],
                  "timeline": [],
                  "outline": {"volumes":[{"id":"v1","order":1,"title":"第一卷","goal":"","antagonistId":null,"climax":"","wordTarget":1000,"arcs":[{"id":"a1","order":1,"title":"第一篇","goal":"","maxPowerLevelId":null,"chapters":[{"id":"cap1","order":1,"title":"第一章","summary":"试剑","beats":["起","承"],"povCharacterId":"ch1","locationIds":["loc1"],"characterIds":["ch1"],"foreshadowingIds":[],"status":"pending","wordCount":0,"conflictLevel":3,"notes":"不要提前揭示"}] }]}]},
                  "foreshadowing": [],
                  "glossary": [],
                  "inbox": [],
                  "settings": {"automaticChecks":true,"rules":{"referenceIntegrity":true,"forbiddenVariant":true,"powerLevelOverLimit":true,"powerLevelRegression":true,"timelineConflict":true,"foreshadowOverdue":true,"geographyConflict":true,"characterAbsence":true,"factionIsolation":true},"thresholds":{"foreshadowOverdueChapters":30,"characterAbsenceChapters":40}}
                }
                """);
    }
}
