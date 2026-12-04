package com.example.documents;

import be.appify.prefab.core.domain.BinaryUpload;
import be.appify.prefab.core.service.Reference;
import be.appify.prefab.core.spring.EnablePrefab;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.media.Schema;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springdoc.core.converters.PropertyCustomizingConverter;
import org.springdoc.core.customizers.PropertyCustomizer;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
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
    void documentsTheGeneratedNoteRequest() throws Exception {
        var type = Class.forName("com.example.documents.infrastructure.http.CreateRequest$CreateNoteRequest");
        applicationContext()
                .run(context -> {
                    var converters = new ModelConverters();
                    converters.addConverter(new PropertyCustomizingConverter(
                            Optional.of(List.of(context.getBean(PropertyCustomizer.class)))));
                    var schema = converters.readAll(type).get(type.getSimpleName());
                    assertThat(schema).isNotNull();
                    var title = (Schema<?>) schema.getProperties().get("title");
                    assertThat(title.getDescription()).isEqualTo("Note title");
                    assertThat(title.getExample()).isEqualTo("Memo");
                });
    }

    @Test
    void createsFileAndJsonVariantsThroughTheSharedEndpoint() throws Exception {
        applicationContext().run(context -> {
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
        var validator = context.getBean(SpringValidatorAdapter.class);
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
        });
    }

    private ApplicationContextRunner applicationContext() {
        return new ApplicationContextRunner()
                .withUserConfiguration(TestApplication.class)
                .withBean(JsonMapper.class, JsonMapper::new);
    }

    @Configuration(proxyBeanMethods = false)
    @EnablePrefab
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
