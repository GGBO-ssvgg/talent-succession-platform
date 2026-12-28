package com.tp.promotion.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("promotion_flow_node")
public class PromotionFlowNode {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long flowId;

    private String nodeCode;

    private String nodeName;

    private Integer seqNo;

    private Integer status;

    private Long handlerId;

    private LocalDateTime handleTime;

    private String comment;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
