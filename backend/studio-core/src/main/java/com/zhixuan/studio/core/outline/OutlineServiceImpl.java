package com.zhixuan.studio.core.outline;

import com.zhixuan.studio.api.outline.dto.OutlineDtos.CreateOutlineNodeRequest;
import com.zhixuan.studio.api.outline.dto.OutlineDtos.OutlineNodeResponse;
import com.zhixuan.studio.api.outline.dto.OutlineDtos.OutlineTree;
import com.zhixuan.studio.api.outline.dto.OutlineDtos.UpdateOutlineNodeRequest;
import com.zhixuan.studio.api.outline.model.OutlineNode;
import com.zhixuan.studio.api.outline.repository.OutlineRepository;
import com.zhixuan.studio.api.outline.service.OutlineService;
import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.core.sync.SyncChangeWriter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class OutlineServiceImpl implements OutlineService {

    private final OutlineRepository nodes;
    private final SyncChangeWriter changes;

    public OutlineServiceImpl(OutlineRepository nodes, SyncChangeWriter changes) {
        this.nodes = nodes;
        this.changes = changes;
    }

    @Override
    public OutlineTree tree(UUID workspaceId, UUID bookId) {
        long bookVersion = nodes.bookVersion(workspaceId, bookId);
        List<OutlineNode> flat = nodes.listFlat(workspaceId, bookId);
        Map<UUID, List<OutlineNode>> childrenByParent = new LinkedHashMap<>();
        Set<UUID> ids = new HashSet<>();
        for (OutlineNode node : flat) {
            ids.add(node.id());
        }
        List<OutlineNode> roots = new ArrayList<>();
        for (OutlineNode node : flat) {
            UUID parentId = node.parentId() != null && ids.contains(node.parentId()) ? node.parentId() : null;
            if (parentId == null) {
                roots.add(node);
            } else {
                childrenByParent.computeIfAbsent(parentId, ignored -> new ArrayList<>()).add(node);
            }
        }
        List<OutlineNodeResponse> responses = new ArrayList<>();
        Set<UUID> visiting = new HashSet<>();
        for (OutlineNode root : roots) {
            responses.add(response(root, childrenByParent, visiting));
        }
        return new OutlineTree(responses, bookVersion);
    }

    @Override
    @Transactional
    public OutlineNode create(UUID workspaceId, UUID bookId, CreateOutlineNodeRequest request) {
        OutlineNode created = nodes.create(workspaceId, bookId, UUID.randomUUID(), request);
        changes.append(workspaceId, bookId, "outlineNode", created.id(), "upsert", created.version(), created);
        return created;
    }

    @Override
    @Transactional
    public OutlineNode update(UUID workspaceId, UUID bookId, UUID nodeId, UpdateOutlineNodeRequest request) {
        OutlineNode updated = nodes.update(workspaceId, bookId, nodeId, request);
        changes.append(workspaceId, bookId, "outlineNode", updated.id(), "upsert", updated.version(), updated);
        return updated;
    }

    @Override
    @Transactional
    public void delete(UUID workspaceId, UUID bookId, UUID nodeId, long baseVersion) {
        OutlineNode before = nodes.find(workspaceId, bookId, nodeId).orElseThrow(ApiException::notFound);
        nodes.delete(workspaceId, bookId, nodeId, baseVersion);
        changes.append(workspaceId, bookId, "outlineNode", nodeId, "delete", before.version() + 1, null);
    }

    private OutlineNodeResponse response(OutlineNode node, Map<UUID, List<OutlineNode>> childrenByParent,
                                         Set<UUID> visiting) {
        if (!visiting.add(node.id())) {
            throw ApiException.notFound();
        }
        List<OutlineNodeResponse> children = childrenByParent.getOrDefault(node.id(), List.of()).stream()
                .map(child -> response(child, childrenByParent, visiting))
                .toList();
        visiting.remove(node.id());
        return new OutlineNodeResponse(node.id(), node.bookId(), node.type(), node.title(), node.content(),
                node.status(), node.pacingTags(), node.chapterId(), node.version(), children);
    }
}
