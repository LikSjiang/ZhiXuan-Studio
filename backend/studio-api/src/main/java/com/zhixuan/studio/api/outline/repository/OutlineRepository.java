package com.zhixuan.studio.api.outline.repository;

import com.zhixuan.studio.api.outline.model.OutlineNode;
import com.zhixuan.studio.api.outline.dto.OutlineDtos.CreateOutlineNodeRequest;
import com.zhixuan.studio.api.outline.dto.OutlineDtos.UpdateOutlineNodeRequest;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OutlineRepository {

    List<OutlineNode> listFlat(UUID workspaceId, UUID bookId);

    Optional<OutlineNode> find(UUID workspaceId, UUID bookId, UUID nodeId);

    OutlineNode create(UUID workspaceId, UUID bookId, UUID id, CreateOutlineNodeRequest request);

    OutlineNode update(UUID workspaceId, UUID bookId, UUID nodeId, UpdateOutlineNodeRequest request);

    void delete(UUID workspaceId, UUID bookId, UUID nodeId, long baseVersion);

    long bookVersion(UUID workspaceId, UUID bookId);
}
