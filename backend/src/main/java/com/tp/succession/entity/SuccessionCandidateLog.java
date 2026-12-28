package com.tp.succession.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 继任候选状态流转流水（只增不改，用于回答"谁在什么时候把谁确认成了接班人"）。
 */
@Data
@TableName("succession_candidate_log")
public class SuccessionCandidateLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long keyPositionId;

    private Long candidateId;

    /** 变更前状态：1候选 2已确认 3淘汰；首次操作时为 null */
    private Integer fromStatus;

    /** 变更后状态 */
    private Integer toStatus;

    /** 确认接班 / 取消确认 / 淘汰 / 恢复候选 */
    private String action;

    private String remark;

    private Long operatorId;

    private LocalDateTime createTime;
}
