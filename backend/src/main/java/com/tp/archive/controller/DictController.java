package com.tp.archive.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.tp.archive.entity.SysDictItem;
import com.tp.archive.entity.SysDictType;
import com.tp.archive.service.DictService;
import com.tp.common.R;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/archive/dict")
public class DictController {

    private final DictService dictService;

    public DictController(DictService dictService) {
        this.dictService = dictService;
    }

    @GetMapping("/types")
    @SaCheckPermission(value = {"employee:list", "dict:manage"}, mode = SaMode.OR)
    public R<List<SysDictType>> types() {
        return R.ok(dictService.types());
    }

    @GetMapping("/types/{code}/items")
    @SaCheckPermission(value = {"employee:list", "dict:manage"}, mode = SaMode.OR)
    public R<List<SysDictItem>> items(@PathVariable String code) {
        return R.ok(dictService.items(code));
    }

    @PostMapping("/types")
    @SaCheckPermission("dict:manage")
    public R<Long> saveType(@RequestBody SysDictType type) {
        return R.ok(dictService.saveType(type));
    }

    @PostMapping("/items")
    @SaCheckPermission("dict:manage")
    public R<Long> saveItem(@RequestBody SysDictItem item) {
        return R.ok(dictService.saveItem(item));
    }

    @PutMapping("/types/{id}")
    @SaCheckPermission("dict:manage")
    public R<Long> updateType(@PathVariable Long id, @RequestBody SysDictType type) {
        type.setId(id);
        return R.ok(dictService.saveType(type));
    }

    @DeleteMapping("/types/{id}")
    @SaCheckPermission("dict:manage")
    public R<Void> deleteType(@PathVariable Long id) {
        dictService.deleteType(id);
        return R.ok();
    }

    @PutMapping("/items/{id}")
    @SaCheckPermission("dict:manage")
    public R<Long> updateItem(@PathVariable Long id, @RequestBody SysDictItem item) {
        item.setId(id);
        return R.ok(dictService.saveItem(item));
    }

    @DeleteMapping("/items/{id}")
    @SaCheckPermission("dict:manage")
    public R<Void> deleteItem(@PathVariable Long id) {
        dictService.deleteItem(id);
        return R.ok();
    }
}
