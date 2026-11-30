package com.example.members;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Omit;
import be.appify.prefab.core.annotations.rest.Create;
import be.appify.prefab.core.annotations.rest.GetById;
import be.appify.prefab.core.annotations.rest.GetList;
import be.appify.prefab.core.annotations.rest.Update;
import be.appify.prefab.core.service.Reference;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetById
@GetList
public record Member(
        @Id Reference<Member> id,
        @Version long version,
        @NotNull String email,
        @Omit int riskScore,
        boolean flagged
) {
    @Create
    public Member(@NotNull String email) {
        this(Reference.create(), 0L, email, email.endsWith("@example.com") ? 10 : 50, false);
    }

    @Update(path = "/review", method = "POST")
    public Member review() {
        return new Member(id, version, email, riskScore, riskScore >= 50);
    }
}
