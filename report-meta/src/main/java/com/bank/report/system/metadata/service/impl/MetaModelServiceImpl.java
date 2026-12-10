package com.bank.report.system.metadata.service.impl;

import com.bank.report.system.metadata.entity.MetaModel;
import com.bank.report.system.metadata.mapper.MetaModelMapper;
import com.bank.report.system.metadata.service.MetaModelService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class MetaModelServiceImpl extends ServiceImpl<MetaModelMapper, MetaModel> implements MetaModelService {
}
