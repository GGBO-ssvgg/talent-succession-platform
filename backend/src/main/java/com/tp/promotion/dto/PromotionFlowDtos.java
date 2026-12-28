package com.tp.promotion.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class PromotionFlowDtos {

    private PromotionFlowDtos() {
    }

    public record FlowVO(
            Long id,
            String flowNo,
            Long employeeId,
            String employeeName,
            String employeeNo,
            Long deptId,
            String deptName,
            Long candidateId,
            Long targetPositionId,
            String targetPositionName,
            String targetLevel,
            String currentNode,
            String currentNodeName,
            Integer status,
            LocalDate startDate,
            LocalDate finishDate,
            Long initiatorId,
            String initiatorName,
            String remark,
            long nodeCount,
            long doneCount,
            LocalDateTime createTime
    ) {
    }

    public record FlowNodeVO(
            Long id,
            Long flowId,
            String nodeCode,
            String nodeName,
            Integer seqNo,
            Integer status,
            Long handlerId,
            String handlerName,
            LocalDateTime handleTime,
            String comment
    ) {
    }

    public record FlowSaveRequest(
            @NotNull(message = "晋升员工不能为空") Long employeeId,
            Long candidateId,
            Long targetPositionId,
            String targetLevel,
            LocalDate startDate,
            String remark
    ) {
    }

    public record NodeCompleteRequest(String comment, boolean reject) {
    }

    public record FlowDetailVO(FlowVO flow, List<FlowNodeVO> nodes) {
    }
}
