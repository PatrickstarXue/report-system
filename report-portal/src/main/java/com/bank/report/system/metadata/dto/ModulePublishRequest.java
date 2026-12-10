package com.bank.report.system.metadata.dto;

import lombok.Data;
import java.util.List;

@Data
public class ModulePublishRequest {
    private String moduleId;
    private Boolean publish;
}
