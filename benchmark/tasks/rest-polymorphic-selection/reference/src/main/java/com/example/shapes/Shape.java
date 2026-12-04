package com.example.shapes;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Exposure;
import be.appify.prefab.core.annotations.Frontend;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.RequestGroup;
import be.appify.prefab.core.annotations.operation.Security;
import be.appify.prefab.core.annotations.operation.ServiceKey;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.annotations.rest.RestEndpoint;
import be.appify.prefab.core.service.Reference;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate(frontends = Frontend.REST, exposure = Exposure.INTERNAL)
public sealed interface Shape permits Shape.Circle, Shape.Rectangle {
    record Circle(@Id Reference<Shape> id, @Version long version, double size) implements Shape {
        @Create(exposure = Exposure.PUBLIC, security = @Security(role = "ADMIN"))
        @RequestGroup("create")
        @RestEndpoint(operation = Create.class, path = "/{region}")
        public Circle(@ServiceKey String region, double size) {
            this(Reference.create(), 0L, size);
        }

        @Update(exposure = Exposure.PUBLIC, security = @Security(role = "ADMIN"))
        @RequestGroup("resize")
        @RestEndpoint(operation = Update.class, path = "/{region}")
        public Circle resize(@ServiceKey String region, double size) {
            return new Circle(id, version, size);
        }
    }

    record Rectangle(@Id Reference<Shape> id, @Version long version, double size) implements Shape {
        @Create
        @RequestGroup("create")
        @RestEndpoint(operation = Create.class, path = "/{region}")
        public Rectangle(@ServiceKey String region, double size) {
            this(Reference.create(), 0L, size);
        }

        @Update
        @RequestGroup("resize")
        @RestEndpoint(operation = Update.class, path = "/{region}")
        public Rectangle resize(@ServiceKey String region, double size) {
            return new Rectangle(id, version, size);
        }
    }
}
