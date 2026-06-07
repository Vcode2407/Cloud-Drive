package com.clouddrive.storage;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;

public interface StorageService {

    void putObject(String key, InputStream inputStream, long contentLength, String contentType) throws IOException;

    byte[] getObject(String key);

    InputStream getObjectStream(String key);

    void deleteObject(String key);

    String initiateMultipartUpload(String key, String contentType);

    String uploadPart(String key, String uploadId, int partNumber, InputStream inputStream, long contentLength) throws IOException;

    void completeMultipartUpload(String key, String uploadId, Map<Integer, String> partEtags);

    void abortMultipartUpload(String key, String uploadId);
}
