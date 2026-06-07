package com.clouddrive.storage;

import com.clouddrive.exception.ResourceNotFoundException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@Service
@Profile("local")
public class LocalStorageService implements StorageService {

    private final ConcurrentMap<String, StoredObject> objects = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, MultipartUpload> multipartUploads = new ConcurrentHashMap<>();

    @Override
    public void putObject(String key, InputStream inputStream, long contentLength, String contentType) throws IOException {
        objects.put(key, new StoredObject(readAll(inputStream), contentType));
    }

    @Override
    public byte[] getObject(String key) {
        StoredObject object = objects.get(key);
        if (object == null) {
            throw new ResourceNotFoundException("Stored object not found: " + key);
        }
        return object.content().clone();
    }

    @Override
    public InputStream getObjectStream(String key) {
        return new ByteArrayInputStream(getObject(key));
    }

    @Override
    public void deleteObject(String key) {
        objects.remove(key);
    }

    @Override
    public long objectSize(String key) {
        return getObject(key).length;
    }

    @Override
    public URI createPresignedPutUrl(String key, String contentType, Duration expiresIn) {
        return URI.create("local://presigned-upload/" + key);
    }

    @Override
    public String initiateMultipartUpload(String key, String contentType) {
        String uploadId = UUID.randomUUID().toString();
        multipartUploads.put(uploadId, new MultipartUpload(key, contentType, new ConcurrentHashMap<>()));
        return uploadId;
    }

    @Override
    public String uploadPart(
            String key,
            String uploadId,
            int partNumber,
            InputStream inputStream,
            long contentLength
    ) throws IOException {
        MultipartUpload upload = multipart(uploadId);
        if (!upload.key().equals(key)) {
            throw new ResourceNotFoundException("Multipart upload not found");
        }
        byte[] content = readAll(inputStream);
        upload.parts().put(partNumber, content);
        return etag(content);
    }

    @Override
    public void completeMultipartUpload(String key, String uploadId, Map<Integer, String> partEtags) {
        MultipartUpload upload = multipart(uploadId);
        ByteArrayOutputStream merged = new ByteArrayOutputStream();
        upload.parts().entrySet().stream()
                .sorted(Map.Entry.comparingByKey(Comparator.naturalOrder()))
                .forEach(entry -> {
                    try {
                        merged.write(entry.getValue());
                    } catch (IOException ex) {
                        throw new IllegalStateException("Unable to combine upload parts", ex);
                    }
                });
        objects.put(key, new StoredObject(merged.toByteArray(), upload.contentType()));
        multipartUploads.remove(uploadId);
    }

    @Override
    public void abortMultipartUpload(String key, String uploadId) {
        multipartUploads.remove(uploadId);
    }

    private MultipartUpload multipart(String uploadId) {
        MultipartUpload upload = multipartUploads.get(uploadId);
        if (upload == null) {
            throw new ResourceNotFoundException("Multipart upload not found");
        }
        return upload;
    }

    private byte[] readAll(InputStream inputStream) throws IOException {
        return inputStream.readAllBytes();
    }

    private String etag(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }

    private record StoredObject(byte[] content, String contentType) {
    }

    private record MultipartUpload(String key, String contentType, ConcurrentMap<Integer, byte[]> parts) {
    }
}
