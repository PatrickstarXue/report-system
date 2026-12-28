-- P4 流程与审批安全加固（B-1 ~ B-10）
-- 说明：工作流判定与 CAS 在应用层实现，本脚本仅补充在途实例校验所需索引。
-- 幂等：可重复执行。

CREATE INDEX IF NOT EXISTS IDX_WF_INST_BIZ_STATUS ON SYS_WF_INSTANCE (BIZ_ID, BIZ_TYPE, STATUS);
