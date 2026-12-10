package com.bank.report.sys.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.bank.report.sys.dto.OrgSaveRequest;
import com.bank.report.sys.dto.OrgTreeNode;
import com.bank.report.common.api.model.SysOrg;

import java.util.List;

/**
 * 机构服务
 */
public interface SysOrgService extends IService<SysOrg> {

    /** 完整机构树 */
    List<OrgTreeNode> tree();

    /** 按机构路径前缀查询机构ID集合（数据权限用） */
    List<String> orgIdsByPathPrefix(String orgPathPrefix);

    /** 新增或更新机构，自动维护机构路径 */
    void createOrUpdate(OrgSaveRequest request);

    /** 删除机构，存在子机构或用户时拒绝 */
    void deleteOrg(String id);

    /** 按机构编码查询 */
    SysOrg getByCode(String orgCode);

    /** 获取机构全路径 */
    String buildOrgPath(String parentId, String orgCode);
}
