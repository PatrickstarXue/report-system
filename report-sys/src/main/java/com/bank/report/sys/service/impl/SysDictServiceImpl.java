package com.bank.report.sys.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.constant.CommonConstants;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.sys.entity.SysDictItem;
import com.bank.report.sys.entity.SysDictType;
import com.bank.report.sys.mapper.SysDictItemMapper;
import com.bank.report.sys.mapper.SysDictTypeMapper;
import com.bank.report.sys.service.SysDictService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 数据字典服务实现
 */
@Service
public class SysDictServiceImpl extends ServiceImpl<SysDictItemMapper, SysDictItem> implements SysDictService {

    @Autowired
    private SysDictTypeMapper typeMapper;

    /** 字典读多写极少：进程内缓存，写操作后主动清空 */
    private static final Cache<String, List<SysDictType>> TYPES_CACHE = Caffeine.newBuilder()
            .maximumSize(50).expireAfterWrite(10, TimeUnit.MINUTES).build();
    private static final Cache<String, List<SysDictItem>> ITEMS_CACHE = Caffeine.newBuilder()
            .maximumSize(500).expireAfterWrite(10, TimeUnit.MINUTES).build();

    public static void invalidateAll() {
        TYPES_CACHE.invalidateAll();
        ITEMS_CACHE.invalidateAll();
    }

    private static <T> List<T> immutable(List<T> rows) {
        return rows == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(rows));
    }

    @Override
    public List<SysDictType> types() {
        List<SysDictType> rows = TYPES_CACHE.get("all", k -> immutable(typeMapper.selectList(
                Wrappers.<SysDictType>lambdaQuery()
                        .eq(SysDictType::getStatus, CommonConstants.STATUS_ENABLED)
                        .orderByAsc(SysDictType::getDictCode))));
        return new ArrayList<>(rows);
    }

    @Override
    public List<SysDictItem> items(String dictCode) {
        if (!StringUtils.hasText(dictCode)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "字典编码不能为空");
        }
        List<SysDictItem> rows = ITEMS_CACHE.get(dictCode, k -> immutable(list(
                Wrappers.<SysDictItem>lambdaQuery()
                        .eq(SysDictItem::getDictCode, dictCode)
                        .eq(SysDictItem::getStatus, CommonConstants.STATUS_ENABLED)
                        .orderByAsc(SysDictItem::getSortNo))));
        return new ArrayList<>(rows);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveType(SysDictType type) {
        if (!StringUtils.hasText(type.getDictCode()) || !StringUtils.hasText(type.getDictName())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "字典编码和名称不能为空");
        }
        SysDictType exists = typeMapper.selectOne(Wrappers.<SysDictType>lambdaQuery()
                .eq(SysDictType::getDictCode, type.getDictCode())
                .ne(StringUtils.hasText(type.getId()), SysDictType::getId, type.getId()));
        if (exists != null) {
            throw new BusinessException(ResultCode.DATA_EXISTS, "字典编码已存在");
        }
        if (type.getStatus() == null) {
            type.setStatus(CommonConstants.STATUS_ENABLED);
        }
        if (StringUtils.hasText(type.getId())) {
            typeMapper.updateById(type);
        } else {
            typeMapper.insert(type);
        }
        invalidateAll();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveItem(SysDictItem item) {
        if (!StringUtils.hasText(item.getDictCode()) || !StringUtils.hasText(item.getItemValue())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "字典编码和字典项值不能为空");
        }
        if (typeMapper.selectCount(Wrappers.<SysDictType>lambdaQuery()
                .eq(SysDictType::getDictCode, item.getDictCode())) == 0) {
            throw new BusinessException(ResultCode.DATA_NOT_FOUND, "字典类型不存在");
        }
        if (item.getStatus() == null) {
            item.setStatus(CommonConstants.STATUS_ENABLED);
        }
        if (item.getSortNo() == null) {
            item.setSortNo(0);
        }
        if (StringUtils.hasText(item.getId())) {
            updateById(item);
        } else {
            save(item);
        }
        invalidateAll();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteType(String id) {
        SysDictType type = typeMapper.selectById(id);
        if (type == null) {
            throw new BusinessException(ResultCode.DATA_NOT_FOUND);
        }
        typeMapper.deleteById(id);
        remove(Wrappers.<SysDictItem>lambdaQuery().eq(SysDictItem::getDictCode, type.getDictCode()));
        invalidateAll();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteItem(String id) {
        removeById(id);
        invalidateAll();
    }
}
