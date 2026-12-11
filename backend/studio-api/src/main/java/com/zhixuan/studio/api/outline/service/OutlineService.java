package com.zhixuan.studio.api.outline.service;

import com.zhixuan.studio.api.outline.dto.OutlineDtos.CreateOutlineNodeRequest;
import com.zhixuan.studio.api.outline.dto.OutlineDtos.OutlineTree;
import com.zhixuan.studio.api.outline.dto.OutlineDtos.UpdateOutlineNodeRequest;
import com.zhixuan.studio.api.outline.model.OutlineNode;

import java.util.UUID;

public interface OutlineService {

    OutlineTree tree(UUID workspaceId, UUID bookId);

    OutlineNode create(UUID workspaceId, UUID bookId, CreateOutlineNodeRequest request);

    OutlineNode update(UUID workspaceId, UUID bookId, UUID nodeId, UpdateOutlineNodeRequest request);

    void delete(UUID workspaceId, UUID bookId, UUID nodeId, long baseVersion);
}
