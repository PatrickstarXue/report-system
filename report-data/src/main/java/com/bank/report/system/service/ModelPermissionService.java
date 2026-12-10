package com.bank.report.system.service;

import com.bank.report.common.api.auth.ModelPermissionChecker;
import com.bank.report.system.dto.ModelPermissionGrantRequest;
import com.bank.report.system.dto.ModelPermissionVO;

import java.util.List;

/**
 * 表级权限服务（系统管理域内的完整契约）。
 *
 * 微服务化后，跨服务消费方（报表/校验/审批）只依赖窄接口
 * {@link ModelPermissionChecker}，本接口在其基础上补充了管理侧的
 * listOfRole / grant 方法，不对外暴露。
 */
public interface ModelPermissionService extends ModelPermissionChecker {

    /** 某角色当前已授予的表级权限（全部模型，含空权限项） */
    List<ModelPermissionVO> listOfRole(String roleId);

    /** 全量保存某角色的表级权限（先删后插） */
    void grant(ModelPermissionGrantRequest request);

    /** 当前登录用户有权限的模型ID集合（超管返回全部） */
    java.util.Set<String> myPermittedModelIds();

    /** 当前登录用户对指定操作有权限的模型ID集合（超管返回全部） */
    java.util.Set<String> myPermittedModelIds(String action);
}
