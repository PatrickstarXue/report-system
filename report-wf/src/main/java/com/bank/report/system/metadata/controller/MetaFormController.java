package com.bank.report.system.metadata.controller;

import com.bank.report.system.metadata.entity.MetaForm;
import com.bank.report.system.metadata.service.MetaFormService;
import com.baomidou.mybatisplus.extension.service.IService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/meta/form")
public class MetaFormController extends MetaItemController<MetaForm, String> {

    @Autowired
    private MetaFormService formService;

    @Override
    protected IService<MetaForm> service() {
        return formService;
    }

    @Override
    protected Class<MetaForm> entityClass() {
        return MetaForm.class;
    }
}
