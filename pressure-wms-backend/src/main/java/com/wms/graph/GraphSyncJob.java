package com.wms.graph;

import lombok.Data;

@Data
public class GraphSyncJob {
    private Long ownerUserId;
    private Long documentId;
    private long requestedVersion;
    private long syncedVersion;
    private int attempts;
}
