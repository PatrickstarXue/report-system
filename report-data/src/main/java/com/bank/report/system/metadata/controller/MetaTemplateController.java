package com.bank.report.system.metadata.controller;

import com.bank.report.system.metadata.entity.MetaTemplate;
import com.bank.report.system.metadata.service.MetaTemplateService;
import com.baomidou.mybatisplus.extension.service.IService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/meta/template")
public class MetaTemplateController extends MetaItemController<MetaTemplate, String> {

    @Autowired
    private MetaTemplateService templateService;

    @Override
    protected IService<MetaTemplate> service() {
        return templateService;
    }

    @Override
    protected Class<MetaTemplate> entityClass() {
        return MetaTemplate.class;
    }
}
