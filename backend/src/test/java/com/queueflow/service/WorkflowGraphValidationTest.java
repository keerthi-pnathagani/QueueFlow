package com.queueflow.service;

import com.queueflow.common.exception.ApiException;
import com.queueflow.dto.MasterDataDtos.StepRequest;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkflowGraphValidationTest {

    private static StepRequest step(String key, String... prereqs) {
        return new StepRequest(key, 1L, 1, List.of(prereqs));
    }

    @Test
    void acceptsDiamondShapedGraph() {
        assertThatCode(() -> WorkflowService.validateGraph(List.of(
                step("reg"), step("opd", "reg"), step("lab", "opd"), step("xray", "opd"), step("bill", "lab", "xray"))))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsCycle() {
        assertThatThrownBy(() -> WorkflowService.validateGraph(List.of(step("a", "c"), step("b", "a"), step("c", "b"))))
                .isInstanceOf(ApiException.class).hasMessageContaining("cycle");
    }

    @Test
    void rejectsSelfDependency() {
        assertThatThrownBy(() -> WorkflowService.validateGraph(List.of(step("a", "a"))))
                .isInstanceOf(ApiException.class).hasMessageContaining("itself");
    }

    @Test
    void rejectsUnknownPrerequisite() {
        assertThatThrownBy(() -> WorkflowService.validateGraph(List.of(step("a"), step("b", "zzz"))))
                .isInstanceOf(ApiException.class).hasMessageContaining("Unknown prerequisite");
    }

    @Test
    void rejectsDuplicateKeys() {
        assertThatThrownBy(() -> WorkflowService.validateGraph(List.of(step("a"), step("a"))))
                .isInstanceOf(ApiException.class).hasMessageContaining("Duplicate");
    }
}
