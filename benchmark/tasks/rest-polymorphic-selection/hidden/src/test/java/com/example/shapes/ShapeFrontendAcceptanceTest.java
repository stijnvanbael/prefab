package com.example.shapes;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.service.Reference;

import java.lang.reflect.InvocationTargetException;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ShapeFrontendAcceptanceTest {
    @Test
    void selectedEndpointProtectsPublicVariantsAndRejectsInternalOnes() throws Exception {
        assertThat(Shape.class.getAnnotation(Aggregate.class).frontends()).containsExactly("rest");
        var serviceType = Class.forName("com.example.shapes.application.ShapeService");
        var service = mock(serviceType);
        var controllerType = Class.forName("com.example.shapes.infrastructure.http.ShapeController");
        var constructor = controllerType.getDeclaredConstructor(serviceType);
        constructor.setAccessible(true);
        var controller = constructor.newInstance(service);
        var createUnion = Class.forName("com.example.shapes.infrastructure.http.CreateRequest");
        var updateUnion = Class.forName("com.example.shapes.infrastructure.http.ResizeRequest");
        var create = controllerType.getMethod("create", String.class, createUnion);
        var resize = controllerType.getMethod("resize", String.class, String.class, updateUnion);
        assertThat(create.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasRole('ADMIN')");
        assertThat(resize.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasRole('ADMIN')");

        var hiddenCreateType = Class.forName("com.example.shapes.infrastructure.http.CreateRequest$CreateRectangleRequest");
        var hiddenUpdateType = Class.forName("com.example.shapes.infrastructure.http.ResizeRequest$RectangleResizeRequest");
        var hiddenCreate = hiddenCreateType.getConstructor(double.class).newInstance(1.0);
        var hiddenUpdate = hiddenUpdateType.getConstructor(double.class).newInstance(1.0);
        assertThatThrownBy(() -> create.invoke(controller, "eu", hiddenCreate))
                .isInstanceOf(InvocationTargetException.class)
                .cause().isInstanceOfSatisfying(
                        ResponseStatusException.class,
                        exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> resize.invoke(controller, "id", "eu", hiddenUpdate))
                .isInstanceOf(InvocationTargetException.class)
                .cause().isInstanceOfSatisfying(
                        ResponseStatusException.class,
                        exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        verifyNoInteractions(service);
        assertThat(serviceType.getMethod(
                "createRectangle", String.class,
                Class.forName("com.example.shapes.application.CreateShapeRequest$CreateRectangleRequest"))).isNotNull();
        assertThat(serviceType.getMethod(
                "rectangleResize", String.class, String.class,
                Class.forName("com.example.shapes.application.RectangleResizeRequest"))).isNotNull();

        var circleType = Class.forName("com.example.shapes.application.CreateShapeRequest$CreateCircleRequest");
        var circle = circleType.getConstructor(double.class).newInstance(2.0);
        var restCircle = Class.forName("com.example.shapes.infrastructure.http.CreateRequest$CreateCircleRequest")
                .getConstructor(double.class).newInstance(2.0);
        var createCircle = serviceType.getMethod("createCircle", String.class, circleType);
        when(createCircle.invoke(service, "eu", circle)).thenReturn("new-id");
        create.invoke(controller, "eu", restCircle);
        createCircle.invoke(verify(service), "eu", circle);

        var unionUpdateType = Class.forName("com.example.shapes.infrastructure.http.ResizeRequest$CircleResizeRequest");
        var flatUpdateType = Class.forName("com.example.shapes.application.CircleResizeRequest");
        var unionUpdate = unionUpdateType.getConstructor(double.class).newInstance(3.0);
        var flatUpdate = flatUpdateType.getConstructor(double.class).newInstance(3.0);
        var resizeCircle = serviceType.getMethod("circleResize", String.class, String.class, flatUpdateType);
        when(resizeCircle.invoke(service, "id", "eu", flatUpdate))
                .thenReturn(Optional.of(new Shape.Circle(new Reference<>("id"), 0L, 3.0)));
        resize.invoke(controller, "id", "eu", unionUpdate);
        resizeCircle.invoke(verify(service), "id", "eu", flatUpdate);
    }
}
