package com.bank.report.sys.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.constant.CommonConstants;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.sys.dto.OrgSaveRequest;
import com.bank.report.sys.dto.OrgTreeNode;
import com.bank.report.common.api.model.SysOrg;
import com.bank.report.common.api.model.SysUser;
import com.bank.report.sys.mapper.SysOrgMapper;
import com.bank.report.sys.mapper.SysUserMapper;
import com.bank.report.sys.service.SysOrgService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 机构服务实现
 */
@Service
public class SysOrgServiceImpl extends ServiceImpl<SysOrgMapper, SysOrg> implements SysOrgService {

    @Autowired
    private SysUserMapper userMapper;

    @Override
    public List<OrgTreeNode> tree() {
        List<SysOrg> orgs = list(new LambdaQueryWrapper<SysOrg>()
                .eq(SysOrg::getStatus, CommonConstants.STATUS_ENABLED)
                .orderByAsc(SysOrg::getSortNo));

        Map<String, List<SysOrg>> childrenMap = new HashMap<>();
        for (SysOrg org : orgs) {
            String parentId = org.getParentId() == null ? "0" : org.getParentId();
            childrenMap.computeIfAbsent(parentId, k -> new ArrayList<>()).add(org);
        }

        List<OrgTreeNode> roots = new ArrayList<>();
        for (SysOrg org : childrenMap.getOrDefault("0", new ArrayList<>())) {
            roots.add(toNode(org, childrenMap));
        }
        roots.sort(Comparator.comparing(OrgTreeNode::getSortNo, Comparator.nullsLast(Integer::compareTo)));
        return roots;
    }

    private OrgTreeNode toNode(SysOrg org, Map<String, List<SysOrg>> childrenMap) {
        OrgTreeNode node = new OrgTreeNode();
        node.setId(org.getId());
        node.setParentId(org.getParentId());
        node.setOrgCode(org.getOrgCode());
        node.setOrgName(org.getOrgName());
        node.setOrgType(org.getOrgType());
        node.setOrgPath(org.getOrgPath());
        node.setStatus(org.getStatus());
        node.setSortNo(org.getSortNo());

        List<SysOrg> children = childrenMap.get(org.getId());
        if (children != null) {
            children.sort(Comparator.comparing(SysOrg::getSortNo, Comparator.nullsLast(Integer::compareTo)));
            for (SysOrg child : children) {
                node.getChildren().add(toNode(child, childrenMap));
            }
        }
        return node;
    }

    @Override
    public List<String> orgIdsByPathPrefix(String orgPathPrefix) {
        if (!StringUtils.hasText(orgPathPrefix)) {
            return new ArrayList<>();
        }
        List<SysOrg> orgs = list(Wrappers.<SysOrg>lambdaQuery()
                .likeRight(SysOrg::getOrgPath, orgPathPrefix)
                .select(SysOrg::getId));
        return orgs.stream().map(SysOrg::getId).collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createOrUpdate(OrgSaveRequest request) {
        if (!StringUtils.hasText(request.getParentId()) || !StringUtils.hasText(request.getOrgCode())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "上级机构和机构编码不能为空");
        }

        SysOrg parent = getById(request.getParentId());
        if (parent == null && !"0".equals(request.getParentId())) {
            throw new BusinessException(ResultCode.DATA_NOT_FOUND, "上级机构不存在");
        }

        String orgPath = buildOrgPath(request.getParentId(), request.getOrgCode());

        SysOrg org = StringUtils.hasText(request.getId()) ? getById(request.getId()) : new SysOrg();
        boolean isNew = org == null;
        if (isNew) {
            org = new SysOrg();
        }
        String oldPath = org.getOrgPath();

        org.setParentId(request.getParentId());
        org.setOrgCode(request.getOrgCode());
        org.setOrgName(request.getOrgName());
        org.setOrgType(request.getOrgType());
        org.setSortNo(request.getSortNo() == null ? 0 : request.getSortNo());
        org.setStatus(request.getStatus() == null ? CommonConstants.STATUS_ENABLED : request.getStatus());
        org.setLeader(request.getLeader());
        org.setPhone(request.getPhone());
        org.setRemark(request.getRemark());
        org.setOrgPath(orgPath);
        saveOrUpdate(org);

        if (!isNew && StringUtils.hasText(oldPath) && !oldPath.equals(orgPath)) {
            updateChildrenPath(org.getId(), oldPath, orgPath);
        }
    }

    private void updateChildrenPath(String parentId, String oldPrefix, String newPrefix) {
        List<SysOrg> children = list(Wrappers.<SysOrg>lambdaQuery().eq(SysOrg::getParentId, parentId));
        for (SysOrg child : children) {
            if (StringUtils.hasText(child.getOrgPath()) && child.getOrgPath().startsWith(oldPrefix)) {
                child.setOrgPath(newPrefix + child.getOrgPath().substring(oldPrefix.length()));
                updateById(child);
            }
            updateChildrenPath(child.getId(), oldPrefix, newPrefix);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteOrg(String id) {
        long childCount = count(Wrappers.<SysOrg>lambdaQuery().eq(SysOrg::getParentId, id));
        if (childCount > 0) {
            throw new BusinessException(ResultCode.ORG_HAS_CHILD);
        }
        long userCount = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getOrgId, id));
        if (userCount > 0) {
            throw new BusinessException(ResultCode.ORG_HAS_USER);
        }
        removeById(id);
    }

    @Override
    public SysOrg getByCode(String orgCode) {
        return getOne(Wrappers.<SysOrg>lambdaQuery().eq(SysOrg::getOrgCode, orgCode));
    }

    @Override
    public String buildOrgPath(String parentId, String orgCode) {
        String separator = CommonConstants.ORG_PATH_SEPARATOR;
        if ("0".equals(parentId) || !StringUtils.hasText(parentId)) {
            return separator + orgCode + separator;
        }
        SysOrg parent = getById(parentId);
        String parentPath = parent == null || !StringUtils.hasText(parent.getOrgPath())
                ? separator : parent.getOrgPath();
        if (!parentPath.endsWith(separator)) {
            parentPath = parentPath + separator;
        }
        return parentPath + orgCode + separator;
    }
}
