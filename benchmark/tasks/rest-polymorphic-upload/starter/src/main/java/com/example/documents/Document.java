package com.example.documents;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.domain.Binary;
import be.appify.prefab.core.service.Reference;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
public sealed interface Document permits Document.Photo, Document.Note {
    record Photo(@Id Reference<Document> id, @Version long version, String title, Binary file) implements Document {}
    record Note(@Id Reference<Document> id, @Version long version, String title) implements Document {}
}
