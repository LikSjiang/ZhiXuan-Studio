package com.zhixuan.studio.core.workbench;

import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.BackupProject;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.EntityCounts;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.ImportPreview;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.ImportWarning;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.WorkbenchBackup;
import com.zhixuan.studio.api.workbench.model.WorkbenchProjectSummary;
import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class WorkbenchBackupService {

    public static final String BACKUP_FORMAT = "zhixuan-workbench-backup";
    public static final int BACKUP_FORMAT_VERSION = 1;

    private final WorkbenchDocumentValidator validator;
    private final WorkbenchConsistencyChecker consistencyChecker;

    public WorkbenchBackupService(WorkbenchDocumentValidator validator,
                                  WorkbenchConsistencyChecker consistencyChecker) {
        this.validator = validator;
        this.consistencyChecker = consistencyChecker;
    }

    public WorkbenchBackup exportBackup(WorkbenchProjectSummary project, JsonNode document) {
        BackupProject backupProject = new BackupProject(project.title(), project.authorName());
        return new WorkbenchBackup(BACKUP_FORMAT, BACKUP_FORMAT_VERSION, Instant.now(), backupProject,
                JsonCanonicalizer.digest(backupProject, document), document);
    }

    public ImportPreview preview(WorkbenchBackup backup) {
        JsonNode document = validateBackup(backup);
        List<ImportWarning> warnings = consistencyChecker.check(document).stream()
                .map(issue -> new ImportWarning(issue.rule(), issue.message(), issue.path()))
                .toList();
        return new ImportPreview(true, backup.formatVersion(), backup.digestSha256(),
                counts(document), warnings);
    }

    public JsonNode validateBackup(WorkbenchBackup backup) {
        if (backup == null || !BACKUP_FORMAT.equals(backup.format())) {
            throw badRequest("备份格式不正确");
        }
        if (backup.formatVersion() == null || backup.formatVersion() != BACKUP_FORMAT_VERSION) {
            throw badRequest("不支持的备份格式版本");
        }
        if (backup.project() == null || backup.project().title() == null
                || backup.project().title().trim().isBlank() || backup.project().title().trim().length() > 200) {
            throw badRequest("备份缺少有效作品标题");
        }
        if (backup.project().authorName() != null && backup.project().authorName().trim().length() > 128) {
            throw badRequest("备份作者名过长");
        }
        if (backup.document() == null || !backup.document().isObject()) {
            throw unprocessable("备份缺少工作台文档", "/document");
        }
        validator.validateAndMeasure(backup.document());
        String expected = JsonCanonicalizer.digest(backup.project(), backup.document());
        if (backup.digestSha256() == null || !backup.digestSha256().matches("[a-f0-9]{64}")
                || !expected.equals(backup.digestSha256())) {
            throw unprocessable("备份摘要校验失败", "/digestSha256");
        }
        return backup.document();
    }

    private EntityCounts counts(JsonNode document) {
        int chapters = 0;
        for (JsonNode volume : values(document.path("outline").path("volumes"))) {
            for (JsonNode arc : values(volume.path("arcs"))) chapters += values(arc.path("chapters")).size();
        }
        return new EntityCounts(
                values(document.path("world")).size(),
                values(document.path("powerSystem").path("mainLine").path("levels")).size(),
                values(document.path("characters")).size(),
                values(document.path("factions")).size(),
                values(document.path("locations")).size(),
                chapters,
                values(document.path("foreshadowing")).size(),
                values(document.path("glossary")).size());
    }

    private ApiException badRequest(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, message);
    }

    private ApiException unprocessable(String message, String path) {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCode.WORKBENCH_DOCUMENT_INVALID,
                message, Map.of("field", path));
    }

    public String exportMarkdown(WorkbenchProjectSummary project, JsonNode document) {
        StringBuilder out = new StringBuilder();
        out.append("# ").append(text(project.title(), 200)).append("\n\n");
        out.append("作者：").append(text(project.authorName(), 128)).append("\n\n");
        JsonNode master = document.path("master");
        out.append("## 总纲\n\n");
        out.append("- 一句话故事：").append(text(master.path("logline"))).append("\n");
        out.append("- 核心冲突：").append(text(master.path("coreConflict"))).append("\n");
        out.append("- 主题：").append(text(master.path("theme"))).append("\n");
        out.append("- 结局：").append(text(master.path("ending"))).append("\n");
        out.append("- 境界曲线：").append(text(master.path("powerCurve"))).append("\n\n");

        out.append("## 世界观\n\n");
        for (JsonNode item : values(document.path("world"))) {
            out.append("- **").append(text(item.path("title"))).append("**")
                    .append(category(item)).append("：").append(text(item.path("content"))).append("\n");
        }
        out.append("\n## 修炼体系\n\n");
        JsonNode mainLine = document.path("powerSystem").path("mainLine");
        out.append("### ").append(text(mainLine.path("name"))).append("\n\n");
        for (JsonNode level : values(mainLine.path("levels"))) {
            out.append("- ").append(text(level.path("order"))).append(". ")
                    .append(text(level.path("name"))).append("：").append(text(level.path("signature"))).append("\n");
        }
        for (JsonNode resource : values(document.path("powerSystem").path("resources"))) {
            out.append("- 资源「").append(text(resource.path("category"))).append("」：")
                    .append(text(resource.path("note"))).append("\n");
        }

        out.append("\n## 人物\n\n");
        for (JsonNode character : values(document.path("characters"))) {
            out.append("### ").append(text(character.path("name"))).append("\n\n");
            out.append("- 角色：").append(text(character.path("role"))).append("\n");
            out.append("- 目标：").append(text(character.path("goal"))).append("\n");
            out.append("- 秘密：").append(text(character.path("secret"))).append("\n");
            out.append("- 状态：").append(text(character.path("status"))).append("\n\n");
        }

        out.append("## 势力\n\n");
        for (JsonNode faction : values(document.path("factions"))) {
            out.append("### ").append(text(faction.path("name"))).append("\n\n");
            out.append("- 类型：").append(text(faction.path("type"))).append("\n");
            out.append("- 首领：").append(nameOf(document.path("characters"), text(faction.path("leaderId")))).append("\n");
            out.append("- 驻地：").append(nameOf(document.path("locations"), text(faction.path("seatPlaceId")))).append("\n");
            out.append("- 信条：").append(text(faction.path("creed"))).append("\n\n");
        }

        out.append("## 地点\n\n");
        for (JsonNode location : values(document.path("locations"))) {
            out.append("### ").append(text(location.path("name"))).append("\n\n");
            out.append("- 类型：").append(text(location.path("type"))).append("\n");
            out.append("- 说明：").append(text(location.path("desc"))).append("\n");
            out.append("- 归属：").append(nameOf(document.path("factions"), text(location.path("ownerFactionId")))).append("\n\n");
        }

        out.append("## 大纲\n\n");
        for (JsonNode volume : values(document.path("outline").path("volumes"))) {
            out.append("### 第").append(text(volume.path("order"))).append("卷 · ")
                    .append(text(volume.path("title"))).append("\n\n");
            out.append("- 卷目标：").append(text(volume.path("goal"))).append("\n");
            out.append("- 卷高潮：").append(text(volume.path("climax"))).append("\n\n");
            for (JsonNode arc : values(volume.path("arcs"))) {
                out.append("#### 第").append(text(arc.path("order"))).append("篇 · ")
                        .append(text(arc.path("title"))).append("\n\n");
                for (JsonNode chapter : values(arc.path("chapters"))) {
                    out.append("- 第").append(text(chapter.path("order"))).append("章 ")
                            .append(text(chapter.path("title"))).append(" [")
                            .append(text(chapter.path("status"))).append("] ")
                            .append(text(chapter.path("summary"))).append("\n");
                }
                out.append("\n");
            }
        }

        out.append("## 伏笔\n\n");
        for (JsonNode item : values(document.path("foreshadowing"))) {
            out.append("- ").append(text(item.path("title"))).append(" [")
                    .append(text(item.path("status"))).append("]：").append(text(item.path("note"))).append("\n");
        }
        out.append("\n## 时间线\n\n");
        for (JsonNode event : values(document.path("timeline"))) {
            out.append("- ").append(text(event.path("storyTime"))).append(" · ")
                    .append(text(event.path("title"))).append("：").append(text(event.path("desc"))).append("\n");
        }
        out.append("\n## 术语表\n\n");
        for (JsonNode item : values(document.path("glossary"))) {
            out.append("- **").append(text(item.path("term"))).append("**：")
                    .append(text(item.path("definition"))).append("\n");
        }
        return out.toString();
    }

    public String exportOutlineCsv(JsonNode document) {
        StringBuilder out = new StringBuilder("\uFEFF卷,篇,章序,章节名,状态,字数,冲突强度,摘要,出场人物,地点,伏笔\n");
        for (JsonNode volume : values(document.path("outline").path("volumes"))) {
            for (JsonNode arc : values(volume.path("arcs"))) {
                for (JsonNode chapter : values(arc.path("chapters"))) {
                    List<String> characterNames = namesOf(document.path("characters"), chapter.path("characterIds"));
                    List<String> locationNames = namesOf(document.path("locations"), chapter.path("locationIds"));
                    List<String> foreshadowNames = namesOf(document.path("foreshadowing"), chapter.path("foreshadowingIds"));
                    out.append(csv(text(volume.path("title")))).append(',')
                            .append(csv(text(arc.path("title")))).append(',')
                            .append(csv(text(chapter.path("order")))).append(',')
                            .append(csv(text(chapter.path("title")))).append(',')
                            .append(csv(text(chapter.path("status")))).append(',')
                            .append(csv(text(chapter.path("wordCount")))).append(',')
                            .append(csv(text(chapter.path("conflictLevel")))).append(',')
                            .append(csv(text(chapter.path("summary")))).append(',')
                            .append(csv(String.join("、", characterNames))).append(',')
                            .append(csv(String.join("、", locationNames))).append(',')
                            .append(csv(String.join("、", foreshadowNames))).append('\n');
                }
            }
        }
        return out.toString();
    }

    public String exportChapterPack(JsonNode document, String chapterId, String format) {
        ChapterContext context = findChapter(document, chapterId);
        boolean markdown = "markdown".equalsIgnoreCase(format);
        if (!markdown && !"txt".equalsIgnoreCase(format == null ? "txt" : format)) {
            throw badRequest("开章包格式只支持 txt 或 markdown");
        }
        JsonNode chapter = context.chapter();
        StringBuilder out = new StringBuilder();
        if (markdown) {
            out.append("# 第").append(text(chapter.path("order"))).append("章 开章包 · ")
                    .append(text(chapter.path("title"))).append("\n\n");
            out.append("> ").append(text(context.volumeTitle())).append(" / ")
                    .append(text(context.arcTitle())).append(" · ")
                    .append(text(chapter.path("status"))).append("\n\n");
        } else {
            out.append("【第").append(text(chapter.path("order"))).append("章 开章包】")
                    .append(text(chapter.path("title"))).append("\n")
                    .append(text(context.volumeTitle())).append(" / ").append(text(context.arcTitle()))
                    .append(" · ").append(text(chapter.path("status"))).append("\n\n");
        }
        out.append(markdown ? "## 本章目标\n\n" : "本章目标：")
                .append(text(chapter.path("summary"))).append("\n\n");
        out.append(markdown ? "## 节拍\n\n" : "节拍：")
                .append(String.join(" / ", texts(chapter.path("beats")))).append("\n\n");
        String povId = text(chapter.path("povCharacterId"));
        out.append(markdown ? "## 视角\n\n" : "视角：")
                .append(povId.isBlank() ? "未指定" : nameOf(document.path("characters"), povId)).append("\n\n");

        out.append(markdown ? "## 出场人物\n\n" : "出场人物\n");
        List<String> characterIds = texts(chapter.path("characterIds"));
        if (povId.isBlank() || characterIds.contains(povId)) {
            if (characterIds.isEmpty()) out.append(markdown ? "无\n" : "· 无\n");
        }
        for (String characterId : characterIds) {
            JsonNode character = findById(document.path("characters"), characterId);
            if (character == null) {
                out.append(markdown ? "- 未知人物 `" : "· 未知人物 ").append(characterId).append(markdown ? "`\n" : "\n");
                continue;
            }
            if (markdown) {
                out.append("- **").append(text(character.path("name"))).append("** ")
                        .append(text(character.path("role"))).append("\n");
                appendIfPresent(out, "  - 目标：", text(character.path("goal")));
                appendIfPresent(out, "  - 秘密：", text(character.path("secret")));
            } else {
                out.append("· ").append(text(character.path("name"))).append("（")
                        .append(text(character.path("role"))).append("）\n");
                appendIfPresent(out, "  - 目标：", text(character.path("goal")));
                appendIfPresent(out, "  - 秘密：", text(character.path("secret")));
            }
        }
        out.append("\n").append(markdown ? "## 场景\n\n" : "场景\n");
        List<String> locationIds = texts(chapter.path("locationIds"));
        if (locationIds.isEmpty()) out.append(markdown ? "无\n" : "· 无\n");
        for (String locationId : locationIds) {
            JsonNode location = findById(document.path("locations"), locationId);
            if (location == null) {
                out.append(markdown ? "- 未知地点 `" : "· 未知地点 ").append(locationId).append(markdown ? "`\n" : "\n");
            } else {
                out.append(markdown ? "- **" : "· ").append(text(location.path("name")))
                        .append(markdown ? "**：" : "：").append(text(location.path("desc"))).append("\n");
            }
        }

        out.append("\n").append(markdown ? "## 本章伏笔\n\n" : "必收伏笔\n");
        List<String> foreshadowIds = texts(chapter.path("foreshadowingIds"));
        if (foreshadowIds.isEmpty()) out.append(markdown ? "无\n" : "· 无\n");
        for (String foreshadowId : foreshadowIds) {
            JsonNode foreshadow = findById(document.path("foreshadowing"), foreshadowId);
            if (foreshadow == null) {
                out.append(markdown ? "- 未知伏笔 `" : "· 未知伏笔 ").append(foreshadowId).append(markdown ? "`\n" : "\n");
            } else {
                out.append(markdown ? "- **" : "· ").append(text(foreshadow.path("title")))
                        .append(markdown ? "** " : " ").append(text(foreshadow.path("note"))).append("\n");
            }
        }

        out.append("\n").append(markdown ? "## 备注与避免事项\n\n" : "备注与避免事项\n");
        out.append(text(chapter.path("notes"))).append("\n");
        return out.toString();
    }

    private ChapterContext findChapter(JsonNode document, String chapterId) {
        for (JsonNode volume : values(document.path("outline").path("volumes"))) {
            for (JsonNode arc : values(volume.path("arcs"))) {
                for (JsonNode chapter : values(arc.path("chapters"))) {
                    if (chapterId.equals(text(chapter.path("id")))) {
                        return new ChapterContext(text(volume.path("title")), text(arc.path("title")), chapter);
                    }
                }
            }
        }
        throw ApiException.notFound();
    }

    private static void appendIfPresent(StringBuilder out, String prefix, String value) {
        if (value != null && !value.isBlank()) out.append(prefix).append(value).append("\n");
    }

    private static String category(JsonNode item) {
        String category = text(item.path("category"));
        return category.isBlank() ? "" : " [" + category + "]";
    }

    private static String nameOf(JsonNode array, String id) {
        JsonNode item = findById(array, id);
        if (item == null) return id == null || id.isBlank() ? "—" : id;
        String name = text(item.path("name"));
        return name.isBlank() ? text(item.path("title")) : name;
    }

    private static List<String> namesOf(JsonNode array, JsonNode ids) {
        List<String> result = new ArrayList<>();
        for (String id : texts(ids)) result.add(nameOf(array, id));
        return result;
    }

    private static JsonNode findById(JsonNode array, String id) {
        if (id == null || id.isBlank()) return null;
        for (JsonNode item : values(array)) {
            if (id.equals(text(item.path("id")))) return item;
        }
        return null;
    }

    private static String text(String value, int maxLength) {
        String trimmed = text(value);
        return trimmed.length() > maxLength ? trimmed.substring(0, maxLength) : trimmed;
    }

    private static String text(String value) {
        return value == null ? "" : value.trim();
    }

    private static String text(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) return "";
        return node.isTextual() ? node.asText("") : node.asText();
    }

    private static List<String> texts(JsonNode array) {
        List<String> result = new ArrayList<>();
        for (JsonNode item : values(array)) {
            String value = text(item);
            if (!value.isBlank()) result.add(value);
        }
        return result;
    }

    private static List<JsonNode> values(JsonNode array) {
        if (array == null || !array.isArray()) return List.of();
        List<JsonNode> result = new ArrayList<>();
        array.forEach(result::add);
        return result;
    }

    private static String csv(String value) {
        String safe = value == null ? "" : value.replace("\r\n", "\n").replace('\r', '\n');
        if (safe.contains(",") || safe.contains("\"") || safe.contains("\n")) {
            return "\"" + safe.replace("\"", "\"\"") + "\"";
        }
        return safe;
    }

    private record ChapterContext(String volumeTitle, String arcTitle, JsonNode chapter) {
    }
}
