package com.example.shapes;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.RequestGroup;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.service.Reference;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
public sealed interface Shape permits Shape.Circle, Shape.Rectangle {
    record Circle(@Id Reference<Shape> id, @Version long version, double size) implements Shape {
        @Create
        @RequestGroup("create")
        public Circle(double size) {
            this(Reference.create(), 0L, size);
        }

        @Update
        @RequestGroup("resize")
        public Circle resize(double size) {
            return new Circle(id, version, size);
        }
    }

    record Rectangle(@Id Reference<Shape> id, @Version long version, double size) implements Shape {
        @Create
        @RequestGroup("create")
        public Rectangle(double size) {
            this(Reference.create(), 0L, size);
        }

        @Update
        @RequestGroup("resize")
        public Rectangle resize(double size) {
            return new Rectangle(id, version, size);
        }
    }
}
