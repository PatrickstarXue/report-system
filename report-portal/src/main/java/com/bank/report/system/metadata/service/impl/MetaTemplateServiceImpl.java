package com.bank.report.system.metadata.service.impl;

import com.bank.report.system.metadata.entity.MetaTemplate;
import com.bank.report.system.metadata.mapper.MetaTemplateMapper;
import com.bank.report.system.metadata.service.MetaTemplateService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class MetaTemplateServiceImpl extends ServiceImpl<MetaTemplateMapper, MetaTemplate> implements MetaTemplateService {
}
