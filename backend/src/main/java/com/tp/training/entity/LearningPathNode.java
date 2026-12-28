package com.tp.training.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("learning_path_node")
public class LearningPathNode {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long templateId;

    private Integer stageNo;

    private String stageName;

    private Long courseId;

    private Integer seqNo;

    private String preNodeIds;

    private Integer requiredFlag;

    private String targetSkills;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
