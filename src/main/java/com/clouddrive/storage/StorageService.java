package com.clouddrive.storage;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.time.Duration;
import java.util.Map;

public interface StorageService {

    void putObject(String key, InputStream inputStream, long contentLength, String contentType) throws IOException;

    byte[] getObject(String key);

    InputStream getObjectStream(String key);

    void deleteObject(String key);

    long objectSize(String key);

    URI createPresignedPutUrl(String key, String contentType, Duration expiresIn);

    String initiateMultipartUpload(String key, String contentType);

    String uploadPart(String key, String uploadId, int partNumber, InputStream inputStream, long contentLength) throws IOException;

    void completeMultipartUpload(String key, String uploadId, Map<Integer, String> partEtags);

    void abortMultipartUpload(String key, String uploadId);
}
