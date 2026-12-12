package com.zhixuan.studio.core.workbench;

import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.ConsistencyIssue;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class WorkbenchConsistencyChecker {

    public List<ConsistencyIssue> check(JsonNode document) {
        if (document == null || !document.isObject()) return List.of();
        Context context = Context.from(document);
        List<ConsistencyIssue> issues = new ArrayList<>();
        if (enabled(document, "referenceIntegrity")) checkReferences(document, context, issues);
        if (enabled(document, "forbiddenVariant")) checkForbiddenVariants(document, issues);
        if (enabled(document, "powerLevelOverLimit")) checkPowerLevelOverLimit(document, context, issues);
        if (enabled(document, "powerLevelRegression")) checkPowerLevelRegression(document, context, issues);
        if (enabled(document, "timelineConflict")) checkTimelineConflicts(document, context, issues);
        if (enabled(document, "foreshadowOverdue")) checkForeshadowOverdue(document, context, issues);
        if (enabled(document, "geographyConflict")) checkGeographyConflicts(document, context, issues);
        if (enabled(document, "characterAbsence")) checkCharacterAbsence(document, context, issues);
        if (enabled(document, "factionIsolation")) checkFactionIsolation(document, context, issues);
        return List.copyOf(issues);
    }

    private void checkReferences(JsonNode document, Context context, List<ConsistencyIssue> issues) {
        int index = 0;
        for (JsonNode character : values(document.path("characters"))) {
            String characterId = id(character);
            String path = "/characters/" + index;
            requireReference(issues, text(character, "factionId"), context.factionIds(), "势力",
                    "character", characterId, null, path + "/factionId");
            requireReference(issues, text(character, "originPlaceId"), context.locationIds(), "地点",
                    "character", characterId, null, path + "/originPlaceId");
            requireReference(issues, text(character, "firstChapterId"), context.chapterIds(), "章节",
                    "character", characterId, null, path + "/firstChapterId");
            int relationIndex = 0;
            for (JsonNode relation : values(character.path("relations"))) {
                requireReference(issues, text(relation, "targetId"), context.characterIds(), "人物",
                        "character", characterId, null, path + "/relations/" + relationIndex + "/targetId");
                relationIndex++;
            }
            int trackIndex = 0;
            for (JsonNode track : values(character.path("powerTrack"))) {
                requireReference(issues, text(track, "chapterId"), context.chapterIds(), "章节",
                        "character", characterId, text(track, "chapterId"), path + "/powerTrack/" + trackIndex + "/chapterId");
                requireReference(issues, text(track, "levelId"), context.levelIds(), "境界",
                        "character", characterId, text(track, "chapterId"), path + "/powerTrack/" + trackIndex + "/levelId");
                trackIndex++;
            }
            index++;
        }

        index = 0;
        for (JsonNode faction : values(document.path("factions"))) {
            String factionId = id(faction);
            String path = "/factions/" + index;
            requireReference(issues, text(faction, "leaderId"), context.characterIds(), "人物",
                    "faction", factionId, null, path + "/leaderId");
            requireReference(issues, text(faction, "seatPlaceId"), context.locationIds(), "地点",
                    "faction", factionId, null, path + "/seatPlaceId");
            requireReference(issues, text(faction, "territoryPolygonId"), context.polygonIds(), "地图疆域",
                    "faction", factionId, null, path + "/territoryPolygonId");
            int enemyIndex = 0;
            for (JsonNode enemyId : values(faction.path("enemyIds"))) {
                requireReference(issues, enemyId.asText(""), context.factionIds(), "势力",
                        "faction", factionId, null, path + "/enemyIds/" + enemyIndex);
                enemyIndex++;
            }
            index++;
        }

        index = 0;
        for (JsonNode location : values(document.path("locations"))) {
            String locationId = id(location);
            String path = "/locations/" + index;
            requireReference(issues, text(location, "parentId"), context.locationIds(), "地点",
                    "location", locationId, null, path + "/parentId");
            requireReference(issues, text(location, "mapId"), context.mapIds(), "地图",
                    "location", locationId, null, path + "/mapId");
            requireReference(issues, text(location, "childMapId"), context.mapIds(), "下钻地图",
                    "location", locationId, null, path + "/childMapId");
            requireReference(issues, text(location, "ownerFactionId"), context.factionIds(), "势力",
                    "location", locationId, null, path + "/ownerFactionId");
            requireReference(issues, text(location, "revealChapterId"), context.chapterIds(), "章节",
                    "location", locationId, text(location, "revealChapterId"), path + "/revealChapterId");
            int eraIndex = 0;
            for (JsonNode era : values(location.path("eraIds"))) {
                requireReference(issues, era.asText(""), context.eraIds(), "纪元",
                        "location", locationId, null, path + "/eraIds/" + eraIndex);
                eraIndex++;
            }
            String mapId = text(location, "mapId");
            String layerId = text(location, "layerId");
            if (!mapId.isBlank() && !layerId.isBlank() && context.mapIds().contains(mapId)) {
                requireReference(issues, layerId, context.layerIdsByMap().getOrDefault(mapId, Set.of()), "地图图层",
                        "location", locationId, null, path + "/layerId");
            }
            index++;
        }

        index = 0;
        for (JsonNode map : values(document.path("maps"))) {
            String mapId = id(map);
            String path = "/maps/" + index;
            requireReference(issues, text(map, "parentId"), context.mapIds(), "上级地图",
                    "map", mapId, null, path + "/parentId");
            int markerIndex = 0;
            for (JsonNode markerId : values(map.path("markers"))) {
                requireReference(issues, markerId.asText(""), context.locationIds(), "地点",
                        "map", mapId, null, path + "/markers/" + markerIndex);
                markerIndex++;
            }
            int polygonIndex = 0;
            for (JsonNode polygon : values(map.path("polygons"))) {
                String polygonPath = path + "/polygons/" + polygonIndex;
                requireReference(issues, text(polygon, "layerId"), context.layerIdsByMap().getOrDefault(mapId, Set.of()),
                        "地图图层", "map", mapId, null, polygonPath + "/layerId");
                requireReference(issues, text(polygon, "factionId"), context.factionIds(), "势力",
                        "map", mapId, null, polygonPath + "/factionId");
                requireReference(issues, text(polygon, "eraId"), context.eraIds(), "纪元",
                        "map", mapId, null, polygonPath + "/eraId");
                polygonIndex++;
            }
            int pathIndex = 0;
            for (JsonNode mapPath : values(map.path("paths"))) {
                String mapPathValue = path + "/paths/" + pathIndex;
                requireReference(issues, text(mapPath, "from"), context.locationIds(), "起点地点",
                        "map", mapId, null, mapPathValue + "/from");
                requireReference(issues, text(mapPath, "to"), context.locationIds(), "终点地点",
                        "map", mapId, null, mapPathValue + "/to");
                requireReference(issues, text(mapPath, "layerId"), context.layerIdsByMap().getOrDefault(mapId, Set.of()),
                        "地图图层", "map", mapId, null, mapPathValue + "/layerId");
                requireReference(issues, text(mapPath, "eraId"), context.eraIds(), "纪元",
                        "map", mapId, null, mapPathValue + "/eraId");
                pathIndex++;
            }
            index++;
        }

        index = 0;
        for (JsonNode event : values(document.path("timeline"))) {
            String eventId = id(event);
            String path = "/timeline/" + index;
            requireReference(issues, text(event, "eraId"), context.eraIds(), "纪元",
                    "timeline", eventId, null, path + "/eraId");
            requireReference(issues, text(event, "revealedInChapterId"), context.chapterIds(), "揭示章节",
                    "timeline", eventId, text(event, "revealedInChapterId"), path + "/revealedInChapterId");
            requireReference(issues, text(event, "occursChapterId"), context.chapterIds(), "发生章节",
                    "timeline", eventId, text(event, "occursChapterId"), path + "/occursChapterId");
            int relatedIndex = 0;
            for (JsonNode relatedId : values(event.path("relatedIds"))) {
                requireReference(issues, relatedId.asText(""), context.allEntityIds(), "关联实体",
                        "timeline", eventId, null, path + "/relatedIds/" + relatedIndex);
                relatedIndex++;
            }
            index++;
        }

        index = 0;
        for (JsonNode volume : values(document.path("outline").path("volumes"))) {
            String volumeId = id(volume);
            requireReference(issues, text(volume, "antagonistId"), context.characterIds(), "卷对手",
                    "volume", volumeId, null, "/outline/volumes/" + index + "/antagonistId");
            int arcIndex = 0;
            for (JsonNode arc : values(volume.path("arcs"))) {
                String arcId = id(arc);
                String arcPath = "/outline/volumes/" + index + "/arcs/" + arcIndex;
                requireReference(issues, text(arc, "maxPowerLevelId"), context.levelIds(), "境界上限",
                        "arc", arcId, null, arcPath + "/maxPowerLevelId");
                int chapterIndex = 0;
                for (JsonNode chapter : values(arc.path("chapters"))) {
                    String chapterId = id(chapter);
                    String chapterPath = arcPath + "/chapters/" + chapterIndex;
                    requireReference(issues, text(chapter, "povCharacterId"), context.characterIds(), "视角人物",
                            "chapter", chapterId, chapterId, chapterPath + "/povCharacterId");
                    int characterIndex = 0;
                    for (JsonNode characterId : values(chapter.path("characterIds"))) {
                        requireReference(issues, characterId.asText(""), context.characterIds(), "人物",
                                "chapter", chapterId, chapterId, chapterPath + "/characterIds/" + characterIndex);
                        characterIndex++;
                    }
                    int locationIndex = 0;
                    for (JsonNode locationId : values(chapter.path("locationIds"))) {
                        requireReference(issues, locationId.asText(""), context.locationIds(), "地点",
                                "chapter", chapterId, chapterId, chapterPath + "/locationIds/" + locationIndex);
                        locationIndex++;
                    }
                    int foreshadowIndex = 0;
                    for (JsonNode foreshadowId : values(chapter.path("foreshadowingIds"))) {
                        requireReference(issues, foreshadowId.asText(""), context.foreshadowingIds(), "伏笔",
                                "chapter", chapterId, chapterId,
                                chapterPath + "/foreshadowingIds/" + foreshadowIndex);
                        foreshadowIndex++;
                    }
                    chapterIndex++;
                }
                arcIndex++;
            }
            index++;
        }

        index = 0;
        for (JsonNode foreshadow : values(document.path("foreshadowing"))) {
            String foreshadowId = id(foreshadow);
            String path = "/foreshadowing/" + index;
            requireReference(issues, text(foreshadow, "plantedChapterId"), context.chapterIds(), "埋设章节",
                    "foreshadowing", foreshadowId, text(foreshadow, "plantedChapterId"), path + "/plantedChapterId");
            requireReference(issues, text(foreshadow, "plannedPayoffChapterId"), context.chapterIds(), "计划回收章节",
                    "foreshadowing", foreshadowId, text(foreshadow, "plannedPayoffChapterId"),
                    path + "/plannedPayoffChapterId");
            requireReference(issues, text(foreshadow, "payoffChapterId"), context.chapterIds(), "实际回收章节",
                    "foreshadowing", foreshadowId, text(foreshadow, "payoffChapterId"), path + "/payoffChapterId");
            int advancedIndex = 0;
            for (JsonNode chapterId : values(foreshadow.path("advancedChapterIds"))) {
                requireReference(issues, chapterId.asText(""), context.chapterIds(), "推进章节",
                        "foreshadowing", foreshadowId, chapterId.asText(""),
                        path + "/advancedChapterIds/" + advancedIndex);
                advancedIndex++;
            }
            index++;
        }
    }

    private void requireReference(List<ConsistencyIssue> issues, String value, Set<String> targetIds,
                                  String label, String entityType, String entityId, String chapterId, String path) {
        if (value == null || value.isBlank() || targetIds.contains(value)) return;
        issues.add(new ConsistencyIssue("REFERENCE_INTEGRITY", "error",
                "引用的" + label + "不存在：" + value, entityType, blankToNull(entityId), blankToNull(chapterId), path));
    }

    private void checkForbiddenVariants(JsonNode document, List<ConsistencyIssue> issues) {
        List<Variant> variants = new ArrayList<>();
        for (JsonNode entry : values(document.path("glossary"))) {
            String term = text(entry, "term");
            for (JsonNode variant : values(entry.path("forbiddenVariants"))) {
                String value = variant.asText("");
                if (!term.isBlank() && !value.isBlank()) variants.add(new Variant(term, value));
            }
        }
        if (variants.isEmpty()) return;
        scanText(document, "", variants, issues);
    }

    private void scanText(JsonNode node, String path, List<Variant> variants, List<ConsistencyIssue> issues) {
        if (path.equals("/glossary") || path.startsWith("/glossary/") || path.startsWith("/settings")) return;
        if (node.isTextual()) {
            String value = node.asText("");
            for (Variant variant : variants) {
                if (value.contains(variant.forbidden())) {
                    issues.add(new ConsistencyIssue("FORBIDDEN_VARIANT", "error",
                            "术语「" + variant.term() + "」出现了禁用写法「" + variant.forbidden() + "」",
                            entityTypeFromPath(path), null, null, path));
                }
            }
            return;
        }
        if (node.isArray()) {
            int index = 0;
            for (JsonNode child : node) {
                scanText(child, path + "/" + index, variants, issues);
                index++;
            }
        } else if (node.isObject()) {
            for (String field : node.propertyNames()) {
                scanText(node.path(field), path + "/" + field, variants, issues);
            }
        }
    }

    private void checkPowerLevelOverLimit(JsonNode document, Context context, List<ConsistencyIssue> issues) {
        Set<String> reported = new HashSet<>();
        for (JsonNode volume : values(document.path("outline").path("volumes"))) {
            for (JsonNode arc : values(volume.path("arcs"))) {
                String maxLevelId = text(arc, "maxPowerLevelId");
                Integer maxLevel = context.levelOrders().get(maxLevelId);
                if (maxLevel == null) continue;
                String arcId = id(arc);
                for (JsonNode chapter : values(arc.path("chapters"))) {
                    Integer chapterOrder = context.chapterOrders().get(id(chapter));
                    if (chapterOrder == null) continue;
                    Set<String> characterIds = new LinkedHashSet<>();
                    addTextValues(characterIds, chapter.path("characterIds"));
                    String povId = text(chapter, "povCharacterId");
                    if (!povId.isBlank()) characterIds.add(povId);
                    for (String characterId : characterIds) {
                        String key = arcId + ":" + characterId;
                        if (reported.contains(key) || !context.characters().containsKey(characterId)) continue;
                        Integer currentLevel = powerLevelAt(context.characters().get(characterId), chapterOrder,
                                context.chapterOrders(), context.levelOrders());
                        if (currentLevel != null && currentLevel > maxLevel) {
                            reported.add(key);
                            issues.add(new ConsistencyIssue("POWER_LEVEL_OVER_LIMIT", "warning",
                                    "人物境界超出本篇上限", "character", characterId, id(chapter),
                                    "/outline/volumes"));
                        }
                    }
                }
            }
        }
    }

    private void checkPowerLevelRegression(JsonNode document, Context context, List<ConsistencyIssue> issues) {
        for (JsonNode character : values(document.path("characters"))) {
            List<TrackPoint> tracks = new ArrayList<>();
            for (JsonNode track : values(character.path("powerTrack"))) {
                Integer chapterOrder = context.chapterOrders().get(text(track, "chapterId"));
                Integer levelOrder = context.levelOrders().get(text(track, "levelId"));
                if (chapterOrder != null && levelOrder != null) {
                    tracks.add(new TrackPoint(chapterOrder, levelOrder, text(track, "chapterId")));
                }
            }
            tracks.sort(java.util.Comparator.comparingInt(TrackPoint::chapterOrder));
            Integer highest = null;
            for (TrackPoint track : tracks) {
                if (highest != null && track.levelOrder() < highest) {
                    issues.add(new ConsistencyIssue("POWER_LEVEL_REGRESSION", "error",
                            "人物境界轨迹倒退回较低境界", "character", id(character), track.chapterId(),
                            "/characters"));
                    break;
                }
                highest = highest == null ? track.levelOrder() : Math.max(highest, track.levelOrder());
            }
        }
    }

    private void checkTimelineConflicts(JsonNode document, Context context, List<ConsistencyIssue> issues) {
        for (JsonNode event : values(document.path("timeline"))) {
            Integer occurs = context.chapterOrders().get(text(event, "occursChapterId"));
            Integer revealed = context.chapterOrders().get(text(event, "revealedInChapterId"));
            if (occurs == null || revealed == null || revealed >= occurs) continue;
            issues.add(new ConsistencyIssue("TIMELINE_CONFLICT", "warning",
                    "事件在故事内发生于第 " + occurs + " 章，却更早在第 " + revealed + " 章揭示",
                    "timeline", id(event), text(event, "revealedInChapterId"), "/timeline"));
        }
    }

    private void checkForeshadowOverdue(JsonNode document, Context context, List<ConsistencyIssue> issues) {
        int threshold = integer(document.path("settings").path("thresholds").path("foreshadowOverdueChapters"), 30);
        int maxOrder = context.maxChapterOrder();
        if (maxOrder == 0) return;
        int index = 0;
        for (JsonNode foreshadow : values(document.path("foreshadowing"))) {
            String status = text(foreshadow, "status");
            if ("paid_off".equals(status) || "abandoned".equals(status)) {
                index++;
                continue;
            }
            Integer planted = context.chapterOrders().get(text(foreshadow, "plantedChapterId"));
            Integer planned = context.chapterOrders().get(text(foreshadow, "plannedPayoffChapterId"));
            String message = null;
            String chapterId = null;
            if (planned != null && maxOrder > planned) {
                message = "已推进到第 " + maxOrder + " 章，超过计划回收章节第 " + planned + " 章";
                chapterId = text(foreshadow, "plannedPayoffChapterId");
            } else if (planned == null && planted != null && maxOrder - planted > threshold) {
                message = "自第 " + planted + " 章埋设后已超过 " + threshold + " 章仍未回收";
                chapterId = text(foreshadow, "plantedChapterId");
            }
            if (message != null) {
                issues.add(new ConsistencyIssue("FORESHADOW_OVERDUE", "warning", message,
                        "foreshadowing", id(foreshadow), chapterId, "/foreshadowing/" + index));
            }
            index++;
        }
    }

    private void checkGeographyConflicts(JsonNode document, Context context, List<ConsistencyIssue> issues) {
        Map<String, JsonNode> locations = context.locations();
        for (JsonNode map : values(document.path("maps"))) {
            String mapId = id(map);
            for (JsonNode polygon : values(map.path("polygons"))) {
                String polygonFactionId = text(polygon, "factionId");
                List<double[]> points = points(polygon.path("points"));
                if (polygonFactionId.isBlank() || points.size() < 3) continue;
                for (Map.Entry<String, JsonNode> entry : locations.entrySet()) {
                    JsonNode location = entry.getValue();
                    if (!mapId.equals(text(location, "mapId"))) continue;
                    String ownerFactionId = text(location, "ownerFactionId");
                    if (ownerFactionId.isBlank() || ownerFactionId.equals(polygonFactionId)) continue;
                    Double x = number(location.path("x"));
                    Double y = number(location.path("y"));
                    if (x == null || y == null || !contains(points, x, y)) continue;
                    issues.add(new ConsistencyIssue("GEOGRAPHY_CONFLICT", "warning",
                            "地点位于其他势力疆域内，但归属势力不同", "location", id(location), null,
                            "/maps"));
                }
            }
        }
    }

    private void checkCharacterAbsence(JsonNode document, Context context, List<ConsistencyIssue> issues) {
        int threshold = integer(document.path("settings").path("thresholds").path("characterAbsenceChapters"), 40);
        int maxOrder = context.maxChapterOrder();
        if (maxOrder == 0 || threshold <= 0) return;
        Map<String, Set<Integer>> appearances = new HashMap<>();
        for (JsonNode chapter : context.chapters().values()) {
            Integer chapterOrder = context.chapterOrders().get(id(chapter));
            if (chapterOrder == null) continue;
            Set<String> ids = new LinkedHashSet<>();
            addTextValues(ids, chapter.path("characterIds"));
            String povId = text(chapter, "povCharacterId");
            if (!povId.isBlank()) ids.add(povId);
            for (String characterId : ids) {
                appearances.computeIfAbsent(characterId, ignored -> new HashSet<>()).add(chapterOrder);
            }
        }
        for (JsonNode character : values(document.path("characters"))) {
            if (!isMajorCharacter(character)) continue;
            String characterId = id(character);
            Integer start = context.chapterOrders().get(text(character, "firstChapterId"));
            if (start == null || start < 1) start = 1;
            List<Integer> orders = new ArrayList<>(appearances.getOrDefault(characterId, Set.of()));
            orders.sort(Integer::compareTo);
            int maxGap = 0;
            int gapStart = start;
            int previous = start - 1;
            for (int order : orders) {
                if (order < start) continue;
                int gap = order - previous - 1;
                if (gap > maxGap) {
                    maxGap = gap;
                    gapStart = previous + 1;
                }
                previous = Math.max(previous, order);
            }
            int trailing = maxOrder - previous;
            if (trailing > maxGap) {
                maxGap = trailing;
                gapStart = previous + 1;
            }
            if (maxGap >= threshold) {
                issues.add(new ConsistencyIssue("CHARACTER_ABSENCE", "warning",
                        "重要角色连续 " + maxGap + " 章未出场，从第 " + gapStart + " 章开始",
                        "character", characterId, null, "/characters"));
            }
        }
    }

    private void checkFactionIsolation(JsonNode document, Context context, List<ConsistencyIssue> issues) {
        int index = 0;
        for (JsonNode faction : values(document.path("factions"))) {
            if (text(faction, "leaderId").isBlank()) {
                issues.add(new ConsistencyIssue("FACTION_ISOLATION", "warning", "势力尚未设置首领",
                        "faction", id(faction), null, "/factions/" + index + "/leaderId"));
            }
            if (text(faction, "seatPlaceId").isBlank()) {
                issues.add(new ConsistencyIssue("FACTION_ISOLATION", "warning", "势力尚未设置驻地",
                        "faction", id(faction), null, "/factions/" + index + "/seatPlaceId"));
            }
            index++;
        }
    }

    private Integer powerLevelAt(JsonNode character, int chapterOrder, Map<String, Integer> chapterOrders,
                                 Map<String, Integer> levelOrders) {
        int selectedChapter = -1;
        Integer selectedLevel = null;
        for (JsonNode track : values(character.path("powerTrack"))) {
            Integer trackChapter = chapterOrders.get(text(track, "chapterId"));
            Integer trackLevel = levelOrders.get(text(track, "levelId"));
            if (trackChapter == null || trackLevel == null || trackChapter > chapterOrder) continue;
            if (trackChapter >= selectedChapter) {
                selectedChapter = trackChapter;
                selectedLevel = trackLevel;
            }
        }
        return selectedLevel;
    }

    private boolean isMajorCharacter(JsonNode character) {
        String role = text(character, "role");
        if (role.contains("主角") || role.contains("重要") || role.contains("核心")) return true;
        for (JsonNode tag : values(character.path("tags"))) {
            String value = tag.asText("");
            if (value.contains("主角") || value.contains("重要") || value.contains("核心")) return true;
        }
        return false;
    }

    private boolean enabled(JsonNode document, String rule) {
        JsonNode value = document.path("settings").path("rules").path(rule);
        return !value.isBoolean() || value.asBoolean();
    }

    private static int integer(JsonNode node, int fallback) {
        return node != null && node.isNumber() ? node.asInt() : fallback;
    }

    private static Double number(JsonNode node) {
        return node != null && node.isNumber() ? node.asDouble() : null;
    }

    private static List<double[]> points(JsonNode node) {
        List<double[]> result = new ArrayList<>();
        for (JsonNode point : values(node)) {
            if (!point.isArray() || point.size() < 2) continue;
            Double x = number(point.get(0));
            Double y = number(point.get(1));
            if (x != null && y != null) result.add(new double[]{x, y});
        }
        return result;
    }

    private static boolean contains(List<double[]> polygon, double x, double y) {
        boolean inside = false;
        for (int current = 0, previous = polygon.size() - 1; current < polygon.size(); previous = current++) {
            double[] a = polygon.get(current);
            double[] b = polygon.get(previous);
            boolean intersects = (a[1] > y) != (b[1] > y)
                    && x < (b[0] - a[0]) * (y - a[1]) / (b[1] - a[1]) + a[0];
            if (intersects) inside = !inside;
        }
        return inside;
    }

    private static void addTextValues(Set<String> target, JsonNode array) {
        for (JsonNode node : values(array)) {
            String value = node.asText("");
            if (!value.isBlank()) target.add(value);
        }
    }

    private static String entityTypeFromPath(String path) {
        String[] parts = path.split("/");
        return parts.length > 1 && !parts[1].isBlank() ? parts[1] : null;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private static String id(JsonNode node) {
        return text(node, "id");
    }

    private static String text(JsonNode node, String field) {
        if (node == null) return "";
        JsonNode value = node.path(field);
        return value.isTextual() ? value.asText() : "";
    }

    private static List<JsonNode> values(JsonNode array) {
        if (array == null || !array.isArray()) return List.of();
        List<JsonNode> result = new ArrayList<>();
        array.forEach(result::add);
        return result;
    }

    private static Map<String, JsonNode> index(JsonNode array) {
        Map<String, JsonNode> result = new LinkedHashMap<>();
        for (JsonNode item : values(array)) {
            String id = id(item);
            if (!id.isBlank()) result.put(id, item);
        }
        return result;
    }

    private record Variant(String term, String forbidden) {
    }

    private record TrackPoint(int chapterOrder, int levelOrder, String chapterId) {
    }

    private record Context(
            Map<String, JsonNode> characters,
            Map<String, JsonNode> factions,
            Map<String, JsonNode> locations,
            Map<String, JsonNode> maps,
            Map<String, JsonNode> chapters,
            Map<String, Integer> chapterOrders,
            Map<String, Integer> levelOrders,
            Map<String, Set<String>> layerIdsByMap,
            Set<String> characterIds,
            Set<String> factionIds,
            Set<String> locationIds,
            Set<String> mapIds,
            Set<String> chapterIds,
            Set<String> eraIds,
            Set<String> foreshadowingIds,
            Set<String> levelIds,
            Set<String> polygonIds,
            Set<String> allEntityIds
    ) {
        static Context from(JsonNode document) {
            Map<String, JsonNode> characters = index(document.path("characters"));
            Map<String, JsonNode> factions = index(document.path("factions"));
            Map<String, JsonNode> locations = index(document.path("locations"));
            Map<String, JsonNode> maps = index(document.path("maps"));
            Map<String, JsonNode> chapters = new LinkedHashMap<>();
            Map<String, Integer> chapterOrders = new LinkedHashMap<>();
            for (JsonNode volume : values(document.path("outline").path("volumes"))) {
                for (JsonNode arc : values(volume.path("arcs"))) {
                    for (JsonNode chapter : values(arc.path("chapters"))) {
                        String chapterId = id(chapter);
                        if (!chapterId.isBlank()) {
                            chapters.put(chapterId, chapter);
                            chapterOrders.put(chapterId, integer(chapter.path("order"), chapters.size() + 1));
                        }
                    }
                }
            }
            Map<String, Integer> levelOrders = new LinkedHashMap<>();
            Set<String> levelIds = new LinkedHashSet<>();
            JsonNode levels = document.path("powerSystem").path("mainLine").path("levels");
            int levelIndex = 0;
            for (JsonNode level : values(levels)) {
                String levelId = id(level);
                if (!levelId.isBlank()) {
                    levelIds.add(levelId);
                    levelOrders.put(levelId, integer(level.path("order"), ++levelIndex));
                }
            }
            Map<String, Set<String>> layerIdsByMap = new LinkedHashMap<>();
            Set<String> polygonIds = new LinkedHashSet<>();
            Set<String> allEntityIds = new LinkedHashSet<>();
            for (Map.Entry<String, JsonNode> entry : maps.entrySet()) {
                Set<String> layerIds = new LinkedHashSet<>();
                for (JsonNode layer : values(entry.getValue().path("layers"))) {
                    String layerId = id(layer);
                    if (!layerId.isBlank()) layerIds.add(layerId);
                }
                layerIdsByMap.put(entry.getKey(), layerIds);
                for (JsonNode polygon : values(entry.getValue().path("polygons"))) {
                    String polygonId = id(polygon);
                    if (!polygonId.isBlank()) polygonIds.add(polygonId);
                }
            }
            addIds(allEntityIds, document.path("world"));
            addIds(allEntityIds, document.path("characters"));
            addIds(allEntityIds, document.path("factions"));
            addIds(allEntityIds, document.path("locations"));
            addIds(allEntityIds, document.path("maps"));
            addIds(allEntityIds, document.path("eras"));
            addIds(allEntityIds, document.path("timeline"));
            addIds(allEntityIds, document.path("foreshadowing"));
            addIds(allEntityIds, document.path("glossary"));
            addIds(allEntityIds, document.path("inbox"));
            addIds(allEntityIds, document.path("powerSystem").path("mainLine").path("levels"));
            addIds(allEntityIds, document.path("powerSystem").path("branches"));
            addIds(allEntityIds, document.path("powerSystem").path("resources"));
            return new Context(characters, factions, locations, maps, chapters, chapterOrders, levelOrders,
                    layerIdsByMap, characters.keySet(), factions.keySet(), locations.keySet(), maps.keySet(),
                    chapters.keySet(), index(document.path("eras")).keySet(), index(document.path("foreshadowing")).keySet(),
                    levelIds, polygonIds, allEntityIds);
        }

        private static void addIds(Set<String> target, JsonNode array) {
            for (JsonNode item : values(array)) {
                String id = id(item);
                if (!id.isBlank()) target.add(id);
            }
        }

        int maxChapterOrder() {
            return chapterOrders.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        }
    }
}
