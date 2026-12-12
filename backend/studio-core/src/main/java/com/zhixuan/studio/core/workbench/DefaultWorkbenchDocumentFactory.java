package com.zhixuan.studio.core.workbench;

import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.Set;

@Component
public class DefaultWorkbenchDocumentFactory {

    private static final Set<String> TEMPLATES = Set.of("fantasy_default", "blank");

    private static final String BASE_DOCUMENT = """
            {
              "meta": { "schemaVersion": 1 },
              "master": {
                "logline": "",
                "coreConflict": "",
                "theme": "",
                "ending": "",
                "powerCurve": ""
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

    private static final String DEFAULT_ERAS = """
            [
              { "id": "era_01", "name": "上古", "order": 1, "span": "", "summary": "" },
              { "id": "era_02", "name": "远古", "order": 2, "span": "", "summary": "" },
              { "id": "era_03", "name": "近古", "order": 3, "span": "", "summary": "" },
              { "id": "era_04", "name": "当代", "order": 4, "span": "", "summary": "" }
            ]
            """;

    private static final String DEFAULT_MAPS = """
            [
              {
                "id": "map_main",
                "name": "主世界",
                "parentId": null,
                "background": { "mode": "generated", "assetId": null },
                "scale": { "width": 120000, "unit": "li" },
                "presentation3d": { "mode": "auto" },
                "layers": [
                  { "id": "lyr_bg", "name": "底图", "visible": true, "locked": true },
                  { "id": "lyr_power", "name": "势力疆域", "visible": true, "locked": false },
                  { "id": "lyr_place", "name": "地点", "visible": true, "locked": false },
                  { "id": "lyr_vein", "name": "灵脉", "visible": true, "locked": false },
                  { "id": "lyr_route", "name": "路线", "visible": true, "locked": false },
                  { "id": "lyr_plot", "name": "剧情", "visible": true, "locked": false }
                ],
                "markers": [],
                "polygons": [],
                "paths": []
              }
            ]
            """;

    private final JsonMapper objectMapper;

    public DefaultWorkbenchDocumentFactory(JsonMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public JsonNode create(String requestedTemplate) {
        String template = requestedTemplate == null || requestedTemplate.isBlank()
                ? "fantasy_default"
                : requestedTemplate.trim();
        if (!TEMPLATES.contains(template)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCode.VALIDATION_ERROR,
                    "Unknown project template: " + template);
        }
        String json = BASE_DOCUMENT;
        if ("fantasy_default".equals(template)) {
            json = json.replace("\"maps\": []", "\"maps\": " + DEFAULT_MAPS.trim())
                    .replace("\"eras\": []", "\"eras\": " + DEFAULT_ERAS.trim());
        }
        try {
            return objectMapper.readTree(json);
        } catch (Exception ex) {
            throw new IllegalStateException("Default workbench document is invalid", ex);
        }
    }
}
