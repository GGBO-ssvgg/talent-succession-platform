package com.tp.common;

import com.alibaba.excel.EasyExcel;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 名单类 Excel 导出（与员工档案导出保持同一套响应头约定）。
 * 只负责写流，不承担业务筛选；行模型由各模块自行定义。
 */
public final class ExcelExport {

    private ExcelExport() {
    }

    public static <T> void write(HttpServletResponse response, List<T> rows, Class<T> head, String fileName) {
        try {
            String encoded = URLEncoder.encode(fileName + ".xlsx", StandardCharsets.UTF_8).replace("+", "%20");
            response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            response.setCharacterEncoding("UTF-8");
            response.setHeader("Content-Disposition", "attachment;filename*=utf-8''" + encoded);
            EasyExcel.write(response.getOutputStream(), head)
                    .sheet(fileName)
                    .doWrite(rows);
        } catch (IOException e) {
            throw new BizException(2011, "文件生成失败");
        }
    }
}
