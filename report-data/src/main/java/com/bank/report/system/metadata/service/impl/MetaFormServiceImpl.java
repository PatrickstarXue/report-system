package com.bank.report.system.metadata.service.impl;

import com.bank.report.system.metadata.entity.MetaForm;
import com.bank.report.system.metadata.mapper.MetaFormMapper;
import com.bank.report.system.metadata.service.MetaFormService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class MetaFormServiceImpl extends ServiceImpl<MetaFormMapper, MetaForm> implements MetaFormService {
}
