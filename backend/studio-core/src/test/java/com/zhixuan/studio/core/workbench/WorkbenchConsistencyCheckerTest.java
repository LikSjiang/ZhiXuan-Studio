package com.zhixuan.studio.core.workbench;

import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.ConsistencyIssue;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class WorkbenchConsistencyCheckerTest {

    private final JsonMapper objectMapper = JsonMapper.builder().build();
    private final WorkbenchConsistencyChecker checker = new WorkbenchConsistencyChecker();

    @Test
    void reportsAllConfiguredConsistencyRules() {
        JsonNode document = objectMapper.readTree(document());

        List<ConsistencyIssue> issues = checker.check(document);
        Set<String> rules = issues.stream().map(ConsistencyIssue::rule).collect(Collectors.toSet());

        assertThat(rules).contains(
                "REFERENCE_INTEGRITY",
                "FORBIDDEN_VARIANT",
                "POWER_LEVEL_OVER_LIMIT",
                "POWER_LEVEL_REGRESSION",
                "TIMELINE_CONFLICT",
                "FORESHADOW_OVERDUE",
                "GEOGRAPHY_CONFLICT",
                "CHARACTER_ABSENCE",
                "FACTION_ISOLATION"
        );
    }

    @Test
    void respectsDisabledRules() {
        String json = document().replace("\"forbiddenVariant\": true", "\"forbiddenVariant\": false");
        JsonNode document = objectMapper.readTree(json);

        assertThat(checker.check(document))
                .noneMatch(issue -> issue.rule().equals("FORBIDDEN_VARIANT"));
    }

    private String document() {
        return """
                {
                  "meta": {"schemaVersion": 1},
                  "master": {"logline":"知悬", "coreConflict":"", "theme":"", "ending":"", "powerCurve":""},
                  "world": [],
                  "powerSystem": {
                    "mainLine": {"name":"境界", "levels":[
                      {"id":"lv1","name":"炼气","order":1},
                      {"id":"lv2","name":"筑基","order":2}
                    ]},
                    "branches": [], "resources": []
                  },
                  "characters": [
                    {"id":"ch1","name":"林砚","role":"主角","factionId":"missing_faction","firstChapterId":"cap1",
                     "powerTrack":[
                       {"chapterId":"cap2","levelId":"lv1","note":""},
                       {"chapterId":"cap1","levelId":"lv2","note":""}
                     ],"relations":[],"tags":[]},
                    {"id":"ch3","name":"沈鹤","role":"重要配角","firstChapterId":"cap1",
                     "powerTrack":[],"relations":[],"tags":[]}
                  ],
                  "factions": [
                    {"id":"fc1","name":"玄天宗","leaderId":null,"seatPlaceId":null,"enemyIds":[]}
                  ],
                  "locations": [
                    {"id":"loc1","name":"问剑峰","mapId":"map1","layerId":"lyr1","x":0.5,"y":0.5,
                     "ownerFactionId":"fc2","eraIds":[],"parentId":null,"childMapId":null,"revealChapterId":null}
                  ],
                  "maps": [
                    {"id":"map1","name":"主世界","parentId":null,
                     "background":{"mode":"generated","assetId":null},
                     "scale":{"width":1000,"unit":"li"},
                     "layers":[{"id":"lyr1","name":"地点","visible":true,"locked":false}],
                     "markers":["loc1"],
                     "polygons":[{"id":"poly1","layerId":"lyr1","factionId":"fc1",
                       "points":[[0.4,0.4],[0.6,0.4],[0.6,0.6],[0.4,0.6]]}],
                     "paths":[]}
                  ],
                  "eras": [{"id":"era1","name":"当代","order":1}],
                  "timeline": [
                    {"id":"ev1","title":"旧事","eraId":"era1","occursChapterId":"cap2",
                     "revealedInChapterId":"cap1","relatedIds":[]}
                  ],
                  "outline": {"volumes":[
                    {"id":"vol1","order":1,"title":"第一卷","antagonistId":null,"arcs":[
                      {"id":"arc1","order":1,"title":"第一篇","maxPowerLevelId":"lv1","chapters":[
                        {"id":"cap1","order":1,"title":"第一章","povCharacterId":"ch1",
                         "characterIds":["ch1"],"locationIds":["loc1"],"foreshadowingIds":["fs1"]},
                        {"id":"cap2","order":2,"title":"第二章","povCharacterId":"ch1",
                         "characterIds":["ch1"],"locationIds":[],"foreshadowingIds":[]}
                      ]}
                    ]}
                  ]},
                  "foreshadowing": [
                    {"id":"fs1","title":"断剑来历","status":"planted","plantedChapterId":"cap1",
                     "plannedPayoffChapterId":"cap1","advancedChapterIds":[],"importance":"main","note":""}
                  ],
                  "glossary": [
                    {"id":"gl1","term":"知玄","forbiddenVariants":["知悬"]}
                  ],
                  "inbox": [],
                  "settings": {
                    "automaticChecks": true,
                    "rules": {
                      "referenceIntegrity": true, "forbiddenVariant": true,
                      "powerLevelOverLimit": true, "powerLevelRegression": true,
                      "timelineConflict": true, "foreshadowOverdue": true,
                      "geographyConflict": true, "characterAbsence": true,
                      "factionIsolation": true
                    },
                    "thresholds": {"foreshadowOverdueChapters":30,"characterAbsenceChapters":2}
                  }
                }
                """;
    }
}
