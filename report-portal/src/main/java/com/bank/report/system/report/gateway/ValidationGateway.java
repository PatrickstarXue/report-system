package com.bank.report.system.report.gateway;

import java.util.List;

/**
 * 校验网关：报送前由统一校验引擎实现，默认空实现放行
 */
public interface ValidationGateway {

    /** 返回校验问题列表，为空表示通过 */
    List<ValidationIssue> validate(String batchId, String modelId);

    class ValidationIssue {
        private String dataId;
        private String fieldCode;
        private String level;
        private String message;

        public ValidationIssue() {}
        public ValidationIssue(String dataId, String fieldCode, String level, String message) {
            this.dataId = dataId;
            this.fieldCode = fieldCode;
            this.level = level;
            this.message = message;
        }
        public String getDataId() { return dataId; }
        public void setDataId(String dataId) { this.dataId = dataId; }
        public String getFieldCode() { return fieldCode; }
        public void setFieldCode(String fieldCode) { this.fieldCode = fieldCode; }
        public String getLevel() { return level; }
        public void setLevel(String level) { this.level = level; }
        public String getMessage() { return message; }
        public void setMessage(String message) { this.message = message; }
    }
}
