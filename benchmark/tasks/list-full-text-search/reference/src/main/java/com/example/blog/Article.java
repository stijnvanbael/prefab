package com.example.blog;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Filter;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.service.Reference;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetById
@GetList
public record Article(
        @Id Reference<Article> id,
        @Version long version,
        @Filter(operator = Filter.Operator.FULL_TEXT, parameter = "query") @NotNull String title,
        @Filter(operator = Filter.Operator.FULL_TEXT, parameter = "query") @NotNull String body
) {
    @Create
    public Article(@NotNull String title, @NotNull String body) {
        this(Reference.create(), 0L, title, body);
    }
}
