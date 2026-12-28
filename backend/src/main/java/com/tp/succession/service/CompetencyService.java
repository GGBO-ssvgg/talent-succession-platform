package com.tp.succession.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.tp.archive.entity.JobFamily;
import com.tp.archive.mapper.JobFamilyMapper;
import com.tp.common.BizException;
import com.tp.succession.dto.SuccessionExtDtos;
import com.tp.succession.entity.CompetencyModel;
import com.tp.succession.entity.CompetencyModelItem;
import com.tp.succession.mapper.CompetencyModelItemMapper;
import com.tp.succession.mapper.CompetencyModelMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 胜任力模型库：按职位族/序列维护模型与条目，支持版本与发布。 */
@Service
public class CompetencyService {

    private final CompetencyModelMapper modelMapper;
    private final CompetencyModelItemMapper itemMapper;
    private final JobFamilyMapper jobFamilyMapper;

    public CompetencyService(CompetencyModelMapper modelMapper,
                             CompetencyModelItemMapper itemMapper,
                             JobFamilyMapper jobFamilyMapper) {
        this.modelMapper = modelMapper;
        this.itemMapper = itemMapper;
        this.jobFamilyMapper = jobFamilyMapper;
    }

    public List<SuccessionExtDtos.ModelVO> models() {
        List<CompetencyModel> models = modelMapper.selectList(
                Wrappers.<CompetencyModel>lambdaQuery().orderByAsc(CompetencyModel::getModelCode));
        Map<Long, String> families = jobFamilyMapper.selectList(null).stream()
                .collect(Collectors.toMap(JobFamily::getId, JobFamily::getFamilyName, (a, b) -> a));
        Map<Long, Long> counts = itemMapper.selectList(
                        Wrappers.<CompetencyModelItem>lambdaQuery())
                .stream().collect(Collectors.groupingBy(CompetencyModelItem::getModelId, Collectors.counting()));
        return models.stream().map(m -> new SuccessionExtDtos.ModelVO(
                m.getId(), m.getModelCode(), m.getModelName(), m.getJobFamilyId(),
                families.getOrDefault(m.getJobFamilyId(), ""), m.getSeries(), m.getVersion(),
                m.getStatus(), m.getDescription(),
                counts.getOrDefault(m.getId(), 0L).intValue(), m.getUpdateTime())).toList();
    }

    public List<SuccessionExtDtos.ItemVO> items(Long modelId) {
        return itemMapper.selectList(Wrappers.<CompetencyModelItem>lambdaQuery()
                        .eq(CompetencyModelItem::getModelId, modelId)
                        .orderByAsc(CompetencyModelItem::getSortNo)
                        .orderByAsc(CompetencyModelItem::getId))
                .stream().map(i -> new SuccessionExtDtos.ItemVO(
                        i.getId(), i.getModelId(), i.getItemType(), i.getSkillId(), i.getItemName(),
                        i.getRequiredLevel(), i.getWeight(), i.getItemDesc(), i.getSortNo())).toList();
    }

    @Transactional
    public Long save(Long id, SuccessionExtDtos.ModelSaveRequest req) {
        if (!StringUtils.hasText(req.modelCode()) || !StringUtils.hasText(req.modelName())) {
            throw new BizException(400, "模型编码与名称不能为空");
        }
        CompetencyModel model = id == null ? new CompetencyModel() : modelMapper.selectById(id);
        if (model == null) {
            throw new BizException(404, "胜任力模型不存在");
        }
        model.setModelCode(req.modelCode());
        model.setModelName(req.modelName());
        model.setJobFamilyId(req.jobFamilyId());
        model.setSeries(StringUtils.hasText(req.series()) ? req.series() : "P");
        model.setVersion(StringUtils.hasText(req.version()) ? req.version() : "v1.0");
        model.setDescription(req.description());
        if (model.getStatus() == null) {
            model.setStatus(0);
        }
        if (id == null) {
            modelMapper.insert(model);
        } else {
            modelMapper.updateById(model);
        }

        if (req.items() != null) {
            itemMapper.delete(Wrappers.<CompetencyModelItem>lambdaQuery()
                    .eq(CompetencyModelItem::getModelId, model.getId()));
            int sort = 0;
            for (SuccessionExtDtos.ItemInput input : req.items()) {
                if (!StringUtils.hasText(input.itemName())) {
                    continue;
                }
                CompetencyModelItem item = new CompetencyModelItem();
                item.setModelId(model.getId());
                item.setItemType(StringUtils.hasText(input.itemType()) ? input.itemType() : "SKILL");
                item.setSkillId(input.skillId());
                item.setItemName(input.itemName());
                item.setRequiredLevel(input.requiredLevel() == null ? 3 : input.requiredLevel());
                item.setWeight(input.weight() == null ? java.math.BigDecimal.ZERO : input.weight());
                item.setItemDesc(input.itemDesc());
                item.setSortNo(input.sortNo() == null ? sort : input.sortNo());
                itemMapper.insert(item);
                sort++;
            }
        }
        return model.getId();
    }

    @Transactional
    public void publish(Long id) {
        CompetencyModel model = modelMapper.selectById(id);
        if (model == null) {
            throw new BizException(404, "胜任力模型不存在");
        }
        long count = itemMapper.selectCount(Wrappers.<CompetencyModelItem>lambdaQuery()
                .eq(CompetencyModelItem::getModelId, id));
        if (count == 0) {
            throw new BizException(400, "模型尚无条目，不能发布");
        }
        model.setStatus(1);
        modelMapper.updateById(model);
    }

    @Transactional
    public void delete(Long id) {
        modelMapper.deleteById(id);
        itemMapper.delete(Wrappers.<CompetencyModelItem>lambdaQuery()
                .eq(CompetencyModelItem::getModelId, id));
    }
}
