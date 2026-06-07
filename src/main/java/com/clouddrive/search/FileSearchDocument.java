package com.clouddrive.search;

import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.elasticsearch.annotations.DateFormat;
import org.springframework.data.elasticsearch.annotations.Document;
import org.springframework.data.elasticsearch.annotations.Field;
import org.springframework.data.elasticsearch.annotations.FieldType;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(indexName = "clouddrive-files")
public class FileSearchDocument {

    @Id
    private String id;

    @Field(type = FieldType.Text)
    private String name;

    @Field(type = FieldType.Keyword)
    private String contentType;

    @Field(type = FieldType.Keyword)
    private String ownerId;

    @Field(type = FieldType.Text)
    private String ownerEmail;

    @Field(type = FieldType.Keyword)
    private String folderId;

    @Field(type = FieldType.Text)
    private String folderName;

    @Field(type = FieldType.Long)
    private long fileSize;

    @Field(type = FieldType.Keyword)
    private String hash;

    @Field(type = FieldType.Integer)
    private int version;

    @Field(type = FieldType.Date, format = DateFormat.date_time)
    private Instant updatedAt;
}
