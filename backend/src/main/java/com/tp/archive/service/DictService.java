package com.tp.archive.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.tp.archive.entity.SysDictItem;
import com.tp.archive.entity.SysDictType;
import com.tp.archive.mapper.SysDictItemMapper;
import com.tp.archive.mapper.SysDictTypeMapper;
import com.tp.common.BizException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

/** 数据字典：枚举统一口径。 */
@Service
public class DictService {

    private final SysDictTypeMapper typeMapper;
    private final SysDictItemMapper itemMapper;

    public DictService(SysDictTypeMapper typeMapper, SysDictItemMapper itemMapper) {
        this.typeMapper = typeMapper;
        this.itemMapper = itemMapper;
    }

    public List<SysDictType> types() {
        return typeMapper.selectList(Wrappers.<SysDictType>lambdaQuery().orderByAsc(SysDictType::getId));
    }

    public List<SysDictItem> items(String code) {
        SysDictType type = typeMapper.selectOne(Wrappers.<SysDictType>lambdaQuery()
                .eq(SysDictType::getDictCode, code));
        if (type == null) {
            return List.of();
        }
        return itemMapper.selectList(Wrappers.<SysDictItem>lambdaQuery()
                .eq(SysDictItem::getDictTypeId, type.getId())
                .orderByAsc(SysDictItem::getSortNo));
    }

    @Transactional
    public Long saveType(SysDictType type) {
        if (!StringUtils.hasText(type.getDictCode()) || !StringUtils.hasText(type.getDictName())) {
            throw new BizException(400, "字典编码与名称不能为空");
        }
        SysDictType exists = typeMapper.selectOne(Wrappers.<SysDictType>lambdaQuery()
                .eq(SysDictType::getDictCode, type.getDictCode()));
        if (exists != null && !exists.getId().equals(type.getId())) {
            throw new BizException(2003, "字典编码已存在");
        }
        if (type.getStatus() == null) {
            type.setStatus(1);
        }
        if (type.getId() == null) {
            typeMapper.insert(type);
        } else {
            typeMapper.updateById(type);
        }
        return type.getId();
    }

    @Transactional
    public void deleteType(Long id) {
        if (typeMapper.selectById(id) == null) {
            throw new BizException(404, "字典类型不存在");
        }
        itemMapper.delete(Wrappers.<SysDictItem>lambdaQuery().eq(SysDictItem::getDictTypeId, id));
        typeMapper.deleteById(id);
    }

    @Transactional
    public Long saveItem(SysDictItem item) {
        if (item.getDictTypeId() == null || !StringUtils.hasText(item.getItemValue())) {
            throw new BizException(400, "字典类型与项值不能为空");
        }
        if (item.getStatus() == null) {
            item.setStatus(1);
        }
        if (item.getId() == null) {
            itemMapper.insert(item);
        } else {
            itemMapper.updateById(item);
        }
        return item.getId();
    }

    @Transactional
    public void deleteItem(Long id) {
        if (itemMapper.selectById(id) == null) {
            throw new BizException(404, "字典项不存在");
        }
        itemMapper.deleteById(id);
    }
}
