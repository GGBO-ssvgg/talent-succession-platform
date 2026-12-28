package com.tp.succession.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("competency_model_item")
public class CompetencyModelItem {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long modelId;

    /** SKILL 技能 / COMPETENCY 素质 */
    private String itemType;

    private Long skillId;

    private String itemName;

    private Integer requiredLevel;

    private BigDecimal weight;

    private String itemDesc;

    private Integer sortNo;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
