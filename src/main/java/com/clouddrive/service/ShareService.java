package com.clouddrive.service;

import com.clouddrive.dto.file.FileDownload;
import com.clouddrive.dto.file.FileResponse;
import com.clouddrive.dto.share.ShareRequest;
import com.clouddrive.dto.share.ShareResponse;
import java.util.UUID;

public interface ShareService {

    ShareResponse share(UUID actorId, ShareRequest request);

    FileResponse getSharedFile(String token);

    FileDownload downloadSharedFile(String token);
}
