package com.example.support;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RestDependencyAcceptanceTest {
    @Test
    void restDoesNotInstallSpringDoc() {
        assertThatThrownBy(() -> Class.forName("org.springdoc.core.customizers.PropertyCustomizer"))
                .isInstanceOf(ClassNotFoundException.class);
    }
}
