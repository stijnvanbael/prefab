package com.example.documents;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Doc;
import be.appify.prefab.core.annotations.Example;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.RequestGroup;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.annotations.validation.FileSize;
import be.appify.prefab.core.domain.Binary;
import be.appify.prefab.core.service.Reference;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
public sealed interface Document permits Document.Photo, Document.Note {
    record Photo(@Id Reference<Document> id, @Version long version, String title, Binary file) implements Document {
        @Create
        @RequestGroup("create")
        public Photo(String title, @FileSize(max = 2) Binary file) {
            this(Reference.create(), 0L, title, file);
        }

        @Update
        @RequestGroup("replace")
        public Photo replace(String title, @FileSize(max = 2) Binary file) {
            return new Photo(id, version, title, file);
        }
    }

    record Note(@Id Reference<Document> id, @Version long version, String title) implements Document {
        @Create
        @RequestGroup("create")
        public Note(@Doc("Note title") @Example("Memo") String title) {
            this(Reference.create(), 0L, title);
        }

        @Update
        @RequestGroup("replace")
        public Note replace(String title) {
            return new Note(id, version, title);
        }
    }
}
