package com.example.documents;

import be.appify.prefab.core.annotations.validation.FileSize;
import be.appify.prefab.core.annotations.validation.MultipartFileSizeValidator;
import be.appify.prefab.core.domain.BinaryUpload;
import be.appify.prefab.core.service.Reference;
import jakarta.validation.Validation;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.hibernate.validator.HibernateValidator;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockPart;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.SpringValidatorAdapter;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

class DocumentUploadAcceptanceTest {
    @Test
    void createsFileAndJsonVariantsThroughTheSharedEndpoint() throws Exception {
        var serviceType = Class.forName("com.example.documents.application.DocumentService");
        var captured = new AtomicReference<Object>();
        var service = mock(serviceType, invocation -> {
            if (invocation.getMethod().getReturnType().equals(Optional.class)) {
                captured.set(invocation.getArguments()[1]);
                return Optional.of(new Document.Photo(Reference.create(), 0L, "photo", null));
            }
            captured.set(invocation.getArguments()[0]);
            return "created";
        });
        var controllerType = Class.forName("com.example.documents.infrastructure.http.DocumentController");
        var constructor = controllerType.getDeclaredConstructor(serviceType);
        constructor.setAccessible(true);
        var config = Validation.byProvider(HibernateValidator.class).configure();
        var constraints = config.createConstraintMapping();
        constraints.constraintDefinition(FileSize.class).includeExistingValidators(true)
                .validatedBy(MultipartFileSizeValidator.class);
        config.addMapping(constraints);
        var validator = new SpringValidatorAdapter(config.buildValidatorFactory().getValidator());
        var mockMvc = MockMvcBuilders.standaloneSetup(constructor.newInstance(service))
                .setValidator(validator).build();
        var mapper = new JsonMapper();
        var photoType = Class.forName("com.example.documents.infrastructure.http.CreateRequest$CreatePhotoRequest");
        var photo = photoType.getConstructor(String.class, BinaryUpload.class).newInstance("photo", null);
        var json = mapper.writeValueAsBytes(photo);
        var file = new MockMultipartFile("file", "photo.txt", "text/plain", new byte[] {1, 2});

        var response = mockMvc.perform(multipart("/documents").file(file)
                .part(new MockPart("body", null, json, MediaType.APPLICATION_JSON))).andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(201);
        var upload = (BinaryUpload) captured.get().getClass().getMethod("file").invoke(captured.get());
        assertThat(upload.name()).isEqualTo("photo.txt");
        try (var content = upload.content()) {
            assertThat(content.readAllBytes()).containsExactly(1, 2);
        }
        captured.set(null);
        response = mockMvc.perform(multipart("/documents")
                .part(new MockPart("body", null, json, MediaType.APPLICATION_JSON))).andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(captured.get()).isNull();
        var oversized = new MockMultipartFile("file", "large.txt", "text/plain", new byte[] {1, 2, 3});
        response = mockMvc.perform(multipart("/documents").file(oversized)
                .part(new MockPart("body", null, json, MediaType.APPLICATION_JSON))).andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(captured.get()).isNull();

        var noteType = Class.forName("com.example.documents.infrastructure.http.CreateRequest$CreateNoteRequest");
        var note = noteType.getConstructor(String.class).newInstance("note");
        response = mockMvc.perform(post("/documents").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsBytes(note))).andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(201);
        assertThat(captured.get().getClass().getMethod("title").invoke(captured.get())).isEqualTo("note");

        var replaceType = Class.forName("com.example.documents.infrastructure.http.ReplaceRequest$PhotoReplaceRequest");
        var replace = replaceType.getConstructor(String.class, BinaryUpload.class).newInstance("updated", null);
        var replaceJson = mapper.writeValueAsBytes(replace);
        response = mockMvc.perform(multipart(HttpMethod.PUT, "/documents/{id}", "id").file(file)
                .part(new MockPart("body", null, replaceJson, MediaType.APPLICATION_JSON)))
                .andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(200);
        upload = (BinaryUpload) captured.get().getClass().getMethod("file").invoke(captured.get());
        try (var content = upload.content()) {
            assertThat(content.readAllBytes()).containsExactly(1, 2);
        }
        captured.set(null);
        response = mockMvc.perform(put("/documents/{id}", "id").contentType(MediaType.APPLICATION_JSON)
                .content(replaceJson)).andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(415);
        assertThat(captured.get()).isNull();
    }
}
