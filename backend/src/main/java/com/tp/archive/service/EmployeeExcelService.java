package com.tp.archive.service;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.tp.archive.dto.EmployeeExcelRow;
import com.tp.archive.dto.EmployeeQuery;
import com.tp.archive.dto.EmployeeVO;
import com.tp.archive.dto.ImportResult;
import com.tp.archive.entity.Department;
import com.tp.archive.entity.Employee;
import com.tp.archive.entity.Position;
import com.tp.archive.mapper.DepartmentMapper;
import com.tp.archive.mapper.EmployeeMapper;
import com.tp.archive.mapper.PositionMapper;
import com.tp.common.BizException;
import com.tp.system.CurrentUser;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 员工 Excel 导入导出。
 * 导入策略：逐行校验 → 收集错误 → 合法行入库；单行失败不影响其他行。
 */
@Service
public class EmployeeExcelService {

    private static final DateTimeFormatter FMT_DASH = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter FMT_SLASH = DateTimeFormatter.ofPattern("yyyy/M/d");
    private static final Pattern PHONE = Pattern.compile("^1[3-9]\\d{9}$");

    private final EmployeeService employeeService;
    private final EmployeeMapper employeeMapper;
    private final DepartmentMapper departmentMapper;
    private final PositionMapper positionMapper;
    private final ImportBatchService importBatchService;

    public EmployeeExcelService(EmployeeService employeeService,
                                EmployeeMapper employeeMapper,
                                DepartmentMapper departmentMapper,
                                PositionMapper positionMapper,
                                ImportBatchService importBatchService) {
        this.employeeService = employeeService;
        this.employeeMapper = employeeMapper;
        this.departmentMapper = departmentMapper;
        this.positionMapper = positionMapper;
        this.importBatchService = importBatchService;
    }

    public void export(EmployeeQuery query, CurrentUser user, HttpServletResponse response) {
        List<EmployeeExcelRow> rows = employeeService.listForExport(query, user).stream()
                .map(this::toRow)
                .toList();
        write(response, rows, "员工档案");
    }

    public void template(HttpServletResponse response) {
        EmployeeExcelRow sample = new EmployeeExcelRow();
        sample.setEmployeeNo("E9100");
        sample.setName("示例员工");
        sample.setGender("男");
        sample.setDeptName("研发中心");
        sample.setPositionName("开发工程师");
        sample.setHireDate("2024-01-01");
        sample.setEducation("本科");
        sample.setWorkYears("2.5");
        sample.setPhone("13800000000");
        sample.setEmail("zhangsan@example.com");
        sample.setStatus("在职");
        write(response, List.of(sample), "员工导入模板");
    }

    public ImportResult importFile(MultipartFile file, CurrentUser user) {
        if (file == null || file.isEmpty()) {
            throw new BizException(2003, "请选择要导入的 Excel 文件");
        }
        List<EmployeeExcelRow> rows;
        try {
            rows = EasyExcel.read(file.getInputStream()).head(EmployeeExcelRow.class).sheet().doReadSync();
        } catch (IOException e) {
            throw new BizException(2004, "文件读取失败，请确认是 xlsx 格式");
        }
        if (rows.isEmpty()) {
            throw new BizException(2005, "文件内容为空");
        }

        Map<String, Long> deptIds = new HashMap<>();
        for (Department d : departmentMapper.selectList(Wrappers.<Department>lambdaQuery())) {
            deptIds.put(d.getDeptName(), d.getId());
        }
        Map<String, Long> positionIds = new HashMap<>();
        for (Position p : positionMapper.selectList(Wrappers.<Position>lambdaQuery())) {
            positionIds.put(p.getDeptId() + "|" + p.getPositionName(), p.getId());
        }
        // 含已删除记录，避免与唯一索引冲突
        Set<String> existing = new HashSet<>(employeeMapper.selectAllNosIncludingDeleted());

        List<ImportResult.RowError> errors = new ArrayList<>();
        Set<String> seenInFile = new HashSet<>();
        int success = 0;

        for (int i = 0; i < rows.size(); i++) {
            int excelRow = i + 2;
            EmployeeExcelRow row = rows.get(i);
            try {
                Employee employee = convert(row, deptIds, positionIds, existing, seenInFile);
                employeeMapper.insert(employee);
                success++;
            } catch (BizException e) {
                errors.add(new ImportResult.RowError(excelRow, e.getMessage()));
            } catch (Exception e) {
                errors.add(new ImportResult.RowError(excelRow, "数据异常：" + e.getMessage()));
            }
        }
        importBatchService.recordEmployeeImport(file.getOriginalFilename(), rows, errors, user);
        return new ImportResult(rows.size(), success, errors.size(), errors);
    }

    private Employee convert(EmployeeExcelRow row,
                             Map<String, Long> deptIds,
                             Map<String, Long> positionIds,
                             Set<String> existing,
                             Set<String> seenInFile) {
        String no = trim(row.getEmployeeNo());
        if (!StringUtils.hasText(no)) {
            throw new BizException(2006, "工号不能为空");
        }
        if (!StringUtils.hasText(trim(row.getName()))) {
            throw new BizException(2006, "姓名不能为空");
        }
        String deptName = trim(row.getDeptName());
        Long deptId = deptIds.get(deptName);
        if (deptId == null) {
            throw new BizException(2007, "部门不存在：" + deptName);
        }
        String posName = trim(row.getPositionName());
        Long positionId = positionIds.get(deptId + "|" + posName);
        if (positionId == null) {
            throw new BizException(2007, "岗位不存在或不属于该部门：" + posName);
        }

        String dateText = trim(row.getHireDate());
        LocalDate hireDate;
        try {
            hireDate = dateText.contains("/")
                    ? LocalDate.parse(dateText, FMT_SLASH)
                    : LocalDate.parse(dateText, FMT_DASH);
        } catch (Exception e) {
            throw new BizException(2008, "入职日期格式应为 yyyy-MM-dd：" + dateText);
        }

        String phone = trim(row.getPhone());
        if (StringUtils.hasText(phone) && !PHONE.matcher(phone).matches()) {
            throw new BizException(2009, "手机号格式不正确：" + phone);
        }

        if (existing.contains(no) || seenInFile.contains(no)) {
            throw new BizException(2010, "工号重复：" + no);
        }
        seenInFile.add(no);

        Employee employee = new Employee();
        employee.setEmployeeNo(no);
        employee.setName(trim(row.getName()));
        employee.setGender(parseGender(row.getGender()));
        employee.setDeptId(deptId);
        employee.setPositionId(positionId);
        employee.setHireDate(hireDate);
        employee.setEducation(trim(row.getEducation()));
        employee.setWorkYears(parseYears(row.getWorkYears()));
        employee.setPhone(phone);
        employee.setEmail(trim(row.getEmail()));
        employee.setStatus(parseStatus(row.getStatus()));
        return employee;
    }

    private EmployeeExcelRow toRow(EmployeeVO vo) {
        EmployeeExcelRow row = new EmployeeExcelRow();
        row.setEmployeeNo(vo.employeeNo());
        row.setName(vo.name());
        row.setGender(vo.gender() != null && vo.gender() == 1 ? "男" : vo.gender() != null && vo.gender() == 2 ? "女" : "");
        row.setDeptName(vo.deptName());
        row.setPositionName(vo.positionName());
        row.setHireDate(vo.hireDate() == null ? "" : vo.hireDate().format(FMT_DASH));
        row.setEducation(vo.education());
        row.setWorkYears(vo.workYears() == null ? "" : vo.workYears().toPlainString());
        row.setPhone(vo.phone());
        row.setEmail(vo.email());
        row.setStatus(switch (vo.status() == null ? 0 : vo.status()) {
            case 1 -> "在职";
            case 2 -> "试用";
            case 3 -> "离职";
            default -> "";
        });
        return row;
    }

    private void write(HttpServletResponse response, List<EmployeeExcelRow> rows, String fileName) {
        try {
            String encoded = URLEncoder.encode(fileName + ".xlsx", StandardCharsets.UTF_8).replace("+", "%20");
            response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            response.setCharacterEncoding("UTF-8");
            response.setHeader("Content-Disposition", "attachment;filename*=utf-8''" + encoded);
            EasyExcel.write(response.getOutputStream(), EmployeeExcelRow.class)
                    .sheet(fileName)
                    .doWrite(rows);
        } catch (IOException e) {
            throw new BizException(2011, "文件生成失败");
        }
    }

    private String trim(String s) {
        return s == null ? "" : s.trim();
    }

    private Integer parseGender(String text) {
        String v = trim(text);
        if ("男".equals(v) || "1".equals(v)) {
            return 1;
        }
        if ("女".equals(v) || "2".equals(v)) {
            return 2;
        }
        return 0;
    }

    private Integer parseStatus(String text) {
        String v = trim(text);
        return switch (v) {
            case "在职", "1", "" -> 1;
            case "试用", "2" -> 2;
            case "离职", "3" -> 3;
            default -> throw new BizException(2012, "状态取值应为 在职/试用/离职：" + v);
        };
    }

    private BigDecimal parseYears(String text) {
        String v = trim(text);
        if (!StringUtils.hasText(v)) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(v);
        } catch (NumberFormatException e) {
            throw new BizException(2013, "工龄应为数字：" + v);
        }
    }
}
