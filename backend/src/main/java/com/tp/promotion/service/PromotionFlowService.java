package com.tp.promotion.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tp.archive.entity.Department;
import com.tp.archive.entity.Employee;
import com.tp.archive.entity.Position;
import com.tp.archive.mapper.DepartmentMapper;
import com.tp.archive.mapper.EmployeeMapper;
import com.tp.archive.mapper.PositionMapper;
import com.tp.common.BizException;
import com.tp.common.PageResult;
import com.tp.common.ScopeHelper;
import com.tp.promotion.dto.PromotionFlowDtos;
import com.tp.promotion.entity.PromotionFlow;
import com.tp.promotion.entity.PromotionFlowNode;
import com.tp.promotion.mapper.PromotionFlowMapper;
import com.tp.promotion.mapper.PromotionFlowNodeMapper;
import com.tp.system.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/** 晋升流程：提名 → 资格审查 → 评审 → 公示 → 生效。 */
@Service
public class PromotionFlowService {

    private static final String[][] NODES = {
            {"NOMINATE", "提名"},
            {"QUALIFY", "资格审查"},
            {"REVIEW", "评审"},
            {"PUBLICITY", "公示"},
            {"EFFECTIVE", "生效"},
    };

    private final PromotionFlowMapper flowMapper;
    private final PromotionFlowNodeMapper nodeMapper;
    private final DepartmentMapper departmentMapper;
    private final EmployeeMapper employeeMapper;
    private final PositionMapper positionMapper;

    public PromotionFlowService(PromotionFlowMapper flowMapper,
                                PromotionFlowNodeMapper nodeMapper,
                                DepartmentMapper departmentMapper,
                                EmployeeMapper employeeMapper,
                                PositionMapper positionMapper) {
        this.flowMapper = flowMapper;
        this.nodeMapper = nodeMapper;
        this.departmentMapper = departmentMapper;
        this.employeeMapper = employeeMapper;
        this.positionMapper = positionMapper;
    }

    public PageResult<PromotionFlowDtos.FlowVO> page(long pageNo, long pageSize, String keyword,
                                                     Integer status, Long deptId, CurrentUser user) {
        var wrapper = Wrappers.<PromotionFlow>lambdaQuery()
                .like(StringUtils.hasText(keyword), PromotionFlow::getFlowNo, keyword)
                .eq(status != null, PromotionFlow::getStatus, status)
                .eq(deptId != null, PromotionFlow::getDeptId, deptId)
                .orderByDesc(PromotionFlow::getId);
        ScopeHelper.apply(wrapper, PromotionFlow::getDeptId, PromotionFlow::getEmployeeId, user);
        Page<PromotionFlow> page = flowMapper.selectPage(
                new Page<>(Math.max(pageNo, 1), Math.min(Math.max(pageSize, 1), 100)), wrapper);
        return PageResult.of(page, toVOs(page.getRecords()));
    }

    public PromotionFlowDtos.FlowDetailVO detail(Long id, CurrentUser user) {
        PromotionFlow flow = requireVisible(id, user);
        return new PromotionFlowDtos.FlowDetailVO(
                toVOs(List.of(flow)).get(0), nodes(id));
    }

    public List<PromotionFlowDtos.FlowNodeVO> nodes(Long flowId) {
        List<PromotionFlowNode> rows = nodeMapper.selectList(Wrappers.<PromotionFlowNode>lambdaQuery()
                .eq(PromotionFlowNode::getFlowId, flowId)
                .orderByAsc(PromotionFlowNode::getSeqNo));
        if (rows.isEmpty()) {
            return List.of();
        }
        List<Long> handlerIds = rows.stream().map(PromotionFlowNode::getHandlerId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, Employee> employees = handlerIds.isEmpty() ? Map.of()
                : employeeMapper.selectBatchIds(handlerIds).stream()
                .collect(Collectors.toMap(Employee::getId, e -> e, (a, b) -> a));
        return rows.stream().map(n -> new PromotionFlowDtos.FlowNodeVO(
                n.getId(), n.getFlowId(), n.getNodeCode(), n.getNodeName(), n.getSeqNo(),
                n.getStatus(), n.getHandlerId(),
                n.getHandlerId() == null ? "" : employees.containsKey(n.getHandlerId())
                        ? employees.get(n.getHandlerId()).getName() : "",
                n.getHandleTime(), n.getComment())).toList();
    }

    @Transactional
    public Long create(PromotionFlowDtos.FlowSaveRequest req, CurrentUser user) {
        Employee employee = employeeMapper.selectById(req.employeeId());
        if (employee == null) {
            throw new BizException(404, "员工不存在");
        }
        if (user.dataScope() != null && user.dataScope() != 1
                && !employee.getDeptId().equals(user.deptId())) {
            throw new BizException(403, "只能为本人或本部门员工发起晋升流程");
        }
        PromotionFlow flow = new PromotionFlow();
        flow.setFlowNo("PSLC" + LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"))
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000)));
        flow.setEmployeeId(employee.getId());
        flow.setDeptId(employee.getDeptId());
        flow.setCandidateId(req.candidateId());
        flow.setTargetPositionId(req.targetPositionId());
        flow.setTargetLevel(req.targetLevel());
        flow.setCurrentNode(NODES[0][0]);
        flow.setStatus(0);
        flow.setStartDate(req.startDate() == null ? LocalDate.now() : req.startDate());
        flow.setInitiatorId(user.id());
        flow.setRemark(req.remark());
        flowMapper.insert(flow);
        for (int i = 0; i < NODES.length; i++) {
            PromotionFlowNode node = new PromotionFlowNode();
            node.setFlowId(flow.getId());
            node.setNodeCode(NODES[i][0]);
            node.setNodeName(NODES[i][1]);
            node.setSeqNo(i + 1);
            node.setStatus(0);
            nodeMapper.insert(node);
        }
        return flow.getId();
    }

    @Transactional
    public void completeNode(Long flowId, Long nodeId, PromotionFlowDtos.NodeCompleteRequest req,
                             CurrentUser user) {
        PromotionFlow flow = requireVisible(flowId, user);
        if (flow.getStatus() != null && flow.getStatus() != 0) {
            throw new BizException(400, "流程已结束，不能再处理节点");
        }
        PromotionFlowNode node = nodeMapper.selectById(nodeId);
        if (node == null || !flowId.equals(node.getFlowId())) {
            throw new BizException(404, "流程节点不存在");
        }
        if (node.getStatus() != null && node.getStatus() != 0) {
            throw new BizException(400, "该节点已处理");
        }
        List<PromotionFlowNode> nodes = nodeMapper.selectList(Wrappers.<PromotionFlowNode>lambdaQuery()
                .eq(PromotionFlowNode::getFlowId, flowId)
                .orderByAsc(PromotionFlowNode::getSeqNo));
        PromotionFlowNode currentNode = nodes.stream()
                .filter(n -> n.getNodeCode().equals(flow.getCurrentNode()))
                .findFirst().orElse(null);
        if (currentNode != null && !currentNode.getId().equals(nodeId)) {
            throw new BizException(400, "请按节点顺序处理，当前节点：" + currentNode.getNodeName());
        }
        boolean reject = req != null && req.reject();
        node.setStatus(reject ? 2 : 1);
        node.setHandlerId(user.id());
        node.setHandleTime(LocalDateTime.now());
        node.setComment(req == null ? null : req.comment());
        nodeMapper.updateById(node);
        if (reject) {
            flow.setStatus(2);
            flow.setFinishDate(LocalDate.now());
            flowMapper.updateById(flow);
            return;
        }
        PromotionFlowNode next = nodes.stream()
                .filter(n -> n.getSeqNo() > node.getSeqNo())
                .findFirst().orElse(null);
        if (next == null) {
            flow.setStatus(1);
            flow.setFinishDate(LocalDate.now());
            flow.setCurrentNode(node.getNodeCode());
        } else {
            flow.setCurrentNode(next.getNodeCode());
        }
        flowMapper.updateById(flow);
    }

    @Transactional
    public void terminate(Long flowId, CurrentUser user) {
        PromotionFlow flow = requireVisible(flowId, user);
        if (flow.getStatus() != null && flow.getStatus() != 0) {
            throw new BizException(400, "流程已结束");
        }
        flow.setStatus(2);
        flow.setFinishDate(LocalDate.now());
        flowMapper.updateById(flow);
    }

    private PromotionFlow requireVisible(Long id, CurrentUser user) {
        PromotionFlow flow = flowMapper.selectById(id);
        if (flow == null) {
            throw new BizException(404, "晋升流程不存在");
        }
        if (user.dataScope() != null && user.dataScope() != 1) {
            if (user.dataScope() == 2 && !user.deptId().equals(flow.getDeptId())) {
                throw new BizException(403, "无权操作其他部门流程");
            }
            if (user.dataScope() == 3 && (user.employeeId() == null
                    || !user.employeeId().equals(flow.getEmployeeId()))) {
                throw new BizException(403, "无权操作他人晋升流程");
            }
        }
        return flow;
    }

    private List<PromotionFlowDtos.FlowVO> toVOs(List<PromotionFlow> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, Employee> employees = employeeMapper.selectBatchIds(
                        rows.stream().map(PromotionFlow::getEmployeeId).distinct().toList())
                .stream().collect(Collectors.toMap(Employee::getId, e -> e, (a, b) -> a));
        Map<Long, String> deptNames = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName, (a, b) -> a));
        List<Long> positionIds = rows.stream().map(PromotionFlow::getTargetPositionId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, Position> positions = positionIds.isEmpty() ? Map.of()
                : positionMapper.selectBatchIds(positionIds).stream()
                .collect(Collectors.toMap(Position::getId, p -> p, (a, b) -> a));
        List<Long> initiatorIds = rows.stream().map(PromotionFlow::getInitiatorId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, Employee> initiators = initiatorIds.isEmpty() ? Map.of()
                : employeeMapper.selectBatchIds(initiatorIds).stream()
                .collect(Collectors.toMap(Employee::getId, e -> e, (a, b) -> a));
        Map<Long, List<PromotionFlowNode>> nodeGroups = nodeMapper.selectList(
                        Wrappers.<PromotionFlowNode>lambdaQuery()
                                .in(PromotionFlowNode::getFlowId, rows.stream().map(PromotionFlow::getId).toList()))
                .stream().collect(Collectors.groupingBy(PromotionFlowNode::getFlowId));
        Map<String, String> nodeNames = new HashMap<>();
        for (String[] node : NODES) {
            nodeNames.put(node[0], node[1]);
        }
        return rows.stream().map(f -> {
            Employee e = employees.get(f.getEmployeeId());
            Position p = f.getTargetPositionId() == null ? null : positions.get(f.getTargetPositionId());
            Employee initiator = f.getInitiatorId() == null ? null : initiators.get(f.getInitiatorId());
            List<PromotionFlowNode> nodes = nodeGroups.getOrDefault(f.getId(), List.of());
            long done = nodes.stream().filter(n -> n.getStatus() != null && n.getStatus() == 1).count();
            return new PromotionFlowDtos.FlowVO(
                    f.getId(), f.getFlowNo(), f.getEmployeeId(), e == null ? "" : e.getName(),
                    e == null ? "" : e.getEmployeeNo(), f.getDeptId(),
                    deptNames.getOrDefault(f.getDeptId(), ""), f.getCandidateId(),
                    f.getTargetPositionId(), p == null ? "" : p.getPositionName(), f.getTargetLevel(),
                    f.getCurrentNode(), nodeNames.getOrDefault(f.getCurrentNode(), ""), f.getStatus(),
                    f.getStartDate(), f.getFinishDate(), f.getInitiatorId(),
                    initiator == null ? "" : initiator.getName(), f.getRemark(),
                    nodes.size(), done, f.getCreateTime());
        }).toList();
    }
}
