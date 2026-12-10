package com.bank.report.system.metadata.dto;

import com.bank.report.system.metadata.entity.*;
import lombok.Data;
import java.util.List;

@Data
public class ModuleConfigVO {
    private MetaModule module;
    private List<MetaModel> models;
    private List<MetaField> fields;
    private List<MetaForm> forms;
    private List<MetaRule> rules;
    private List<MetaTemplate> templates;
}
