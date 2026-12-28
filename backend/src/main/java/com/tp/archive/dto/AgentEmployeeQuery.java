package com.tp.archive.dto;

import lombok.Data;

import java.time.LocalDate;

/**
 * Agent 员工查询条件：只暴露受控筛选字段，由后端统一走数据权限与参数化查询。
 */
@Data
public class AgentEmployeeQuery {

    private String keyword;

    private Long deptId;

    private Long positionId;

    /** 岗位职级，如 P5 */
    private String positionLevel;

    /** 1 在职 / 2 试用 / 3 离职 */
    private Integer status;

    /** 0 未知 / 1 男 / 2 女 */
    private Integer gender;

    private String education;

    /** 工龄下限（年） */
    private Double tenureMin;

    /** 工龄上限（年） */
    private Double tenureMax;

    /** 年龄下限 */
    private Integer ageMin;

    /** 年龄上限 */
    private Integer ageMax;

    private LocalDate hireDateMin;

    private LocalDate hireDateMax;

    /** 绩效统计年度，为空取每人最近一次 */
    private Integer perfYear;

    private Double perfMinScore;

    /** 绩效评级，如 S / A / B / C */
    private String perfRating;

    private Double potentialMinScore;

    /** 潜力等级 A / B / C */
    private String potentialLevel;

    /** 技能 ID */
    private Long skillId;

    /** 技能最低等级 1~5 */
    private Integer skillMinLevel;

    /** 是否必须持证 */
    private Boolean certifiedOnly;

    /** id / work_years / age / perf / potential */
    private String sortBy;

    /** asc / desc，默认 desc */
    private String sortOrder;

    /** dept / tenure / status / education / age，为空则不做分组统计 */
    private String groupBy;

    private int limit = 10;

    /** true 时返回界面卡片描述符（数据由前端按同一条件分页拉取），用于展示型问答 */
    private boolean view;

    private int page = 1;

    private int pageSize = 10;
}
