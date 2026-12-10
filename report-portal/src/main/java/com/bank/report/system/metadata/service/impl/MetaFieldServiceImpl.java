package com.bank.report.system.metadata.service.impl;

import com.bank.report.system.metadata.entity.MetaField;
import com.bank.report.system.metadata.mapper.MetaFieldMapper;
import com.bank.report.system.metadata.service.MetaFieldService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class MetaFieldServiceImpl extends ServiceImpl<MetaFieldMapper, MetaField> implements MetaFieldService {
}
