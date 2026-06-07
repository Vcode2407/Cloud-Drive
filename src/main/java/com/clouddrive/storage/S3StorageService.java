package com.clouddrive.storage;

import com.clouddrive.config.CloudDriveProperties;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.time.Duration;
import java.util.Comparator;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.AbortMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CompletedMultipartUpload;
import software.amazon.awssdk.services.s3.model.CompletedPart;
import software.amazon.awssdk.services.s3.model.CompleteMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.UploadPartRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

@Service
@Profile("!local")
@RequiredArgsConstructor
public class S3StorageService implements StorageService {

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final CloudDriveProperties properties;

    @Override
    public void putObject(String key, InputStream inputStream, long contentLength, String contentType) throws IOException {
        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(properties.storage().bucket())
                .key(key)
                .contentLength(contentLength)
                .contentType(contentType)
                .build();
        s3Client.putObject(request, RequestBody.fromInputStream(inputStream, contentLength));
    }

    @Override
    public byte[] getObject(String key) {
        ResponseBytes<GetObjectResponse> response = s3Client.getObjectAsBytes(GetObjectRequest.builder()
                .bucket(properties.storage().bucket())
                .key(key)
                .build());
        return response.asByteArray();
    }

    @Override
    public InputStream getObjectStream(String key) {
        return s3Client.getObject(GetObjectRequest.builder()
                .bucket(properties.storage().bucket())
                .key(key)
                .build());
    }

    @Override
    public void deleteObject(String key) {
        s3Client.deleteObject(DeleteObjectRequest.builder()
                .bucket(properties.storage().bucket())
                .key(key)
                .build());
    }

    @Override
    public long objectSize(String key) {
        return s3Client.headObject(HeadObjectRequest.builder()
                        .bucket(properties.storage().bucket())
                        .key(key)
                        .build())
                .contentLength();
    }

    @Override
    public URI createPresignedPutUrl(String key, String contentType, Duration expiresIn) {
        PutObjectRequest objectRequest = PutObjectRequest.builder()
                .bucket(properties.storage().bucket())
                .key(key)
                .contentType(contentType)
                .build();
        PutObjectPresignRequest presignRequest = PutObjectPresignRequest.builder()
                .signatureDuration(expiresIn)
                .putObjectRequest(objectRequest)
                .build();
        return URI.create(s3Presigner.presignPutObject(presignRequest).url().toString());
    }

    @Override
    public String initiateMultipartUpload(String key, String contentType) {
        return s3Client.createMultipartUpload(CreateMultipartUploadRequest.builder()
                        .bucket(properties.storage().bucket())
                        .key(key)
                        .contentType(contentType)
                        .build())
                .uploadId();
    }

    @Override
    public String uploadPart(
            String key,
            String uploadId,
            int partNumber,
            InputStream inputStream,
            long contentLength
    ) throws IOException {
        UploadPartRequest request = UploadPartRequest.builder()
                .bucket(properties.storage().bucket())
                .key(key)
                .uploadId(uploadId)
                .partNumber(partNumber)
                .contentLength(contentLength)
                .build();
        return s3Client.uploadPart(request, RequestBody.fromInputStream(inputStream, contentLength)).eTag();
    }

    @Override
    public void completeMultipartUpload(String key, String uploadId, Map<Integer, String> partEtags) {
        CompletedMultipartUpload upload = CompletedMultipartUpload.builder()
                .parts(partEtags.entrySet().stream()
                        .sorted(Map.Entry.comparingByKey(Comparator.naturalOrder()))
                        .map(entry -> CompletedPart.builder()
                                .partNumber(entry.getKey())
                                .eTag(entry.getValue())
                                .build())
                        .toList())
                .build();

        s3Client.completeMultipartUpload(CompleteMultipartUploadRequest.builder()
                .bucket(properties.storage().bucket())
                .key(key)
                .uploadId(uploadId)
                .multipartUpload(upload)
                .build());
    }

    @Override
    public void abortMultipartUpload(String key, String uploadId) {
        s3Client.abortMultipartUpload(AbortMultipartUploadRequest.builder()
                .bucket(properties.storage().bucket())
                .key(key)
                .uploadId(uploadId)
                .build());
    }
}
