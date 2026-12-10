package com.bank.report.sys.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.bank.report.common.constant.CommonConstants;
import com.bank.report.sys.dto.PermissionTreeNode;
import com.bank.report.common.api.model.SysPermission;
import com.bank.report.sys.mapper.SysPermissionMapper;
import com.bank.report.sys.service.SysPermissionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 权限服务实现
 */
@Service
public class SysPermissionServiceImpl extends ServiceImpl<SysPermissionMapper, SysPermission>
        implements SysPermissionService {

    /** 旧全局功能菜单（报表生成/待办事项等）已由模块级 func: 权限取代，授权树中隐藏 */
    private static final String FUNCTION_MENU_PREFIX = "menu:function:";
    /** 模块级功能权限前缀（func:<模块CODE>:<功能CODE>），作为模块子节点展示，可逐项授权 */
    private static final String MODULE_FUNC_PREFIX = "func:";
    private static final String MODULE_MENU_PREFIX = "menu:module:";
    /** 报送模块菜单根节点（系统初始化脚本中 menu:module 的 ID） */
    private static final String MODULE_MENU_PARENT_ID = "40";

    @Override
    public List<PermissionTreeNode> tree() {
        return buildTree(new HashSet<String>());
    }

    private List<PermissionTreeNode> buildTree(Set<String> checkedIds) {
        List<SysPermission> permissions = list(Wrappers.<SysPermission>lambdaQuery()
                .eq(SysPermission::getStatus, CommonConstants.STATUS_ENABLED)
                .orderByAsc(SysPermission::getSortNo));

        Map<String, List<SysPermission>> childrenMap = new HashMap<>();
        for (SysPermission permission : permissions) {
            if (isFunctionMenu(permission)) {
                continue;
            }
            String parentId = permission.getParentId() == null ? "0" : permission.getParentId();
            childrenMap.computeIfAbsent(parentId, k -> new ArrayList<>()).add(permission);
        }

        List<PermissionTreeNode> roots = new ArrayList<>();
        for (SysPermission permission : childrenMap.getOrDefault("0", new ArrayList<>())) {
            roots.add(toNode(permission, childrenMap, checkedIds));
        }
        roots.sort(Comparator.comparing(PermissionTreeNode::getSortNo, Comparator.nullsLast(Integer::compareTo)));
        return roots;
    }

    private PermissionTreeNode toNode(SysPermission permission, Map<String, List<SysPermission>> childrenMap,
                                      Set<String> checkedIds) {
        PermissionTreeNode node = new PermissionTreeNode();
        node.setId(permission.getId());
        node.setParentId(permission.getParentId());
        node.setPermCode(permission.getPermCode());
        node.setPermName(permission.getPermName());
        node.setPermType(permission.getPermType());
        node.setMenuPath(permission.getMenuPath());
        node.setComponentPath(permission.getComponentPath());
        node.setIcon(permission.getIcon());
        node.setSortNo(permission.getSortNo());
        node.setChecked(checkedIds.contains(permission.getId()));

        List<SysPermission> children = childrenMap.get(permission.getId());
        if (children != null) {
            children.sort(Comparator.comparing(SysPermission::getSortNo, Comparator.nullsLast(Integer::compareTo)));
            for (SysPermission child : children) {
                node.getChildren().add(toNode(child, childrenMap, checkedIds));
            }
        }
        return node;
    }

    private boolean isFunctionMenu(SysPermission permission) {
        String code = permission.getPermCode();
        if (code == null) {
            return false;
        }
        if (code.startsWith(FUNCTION_MENU_PREFIX)) {
            return true;
        }
        // 报送模块根节点下的非模块项（如模块级 API 权限）同样视为模块附属权限
        return MODULE_MENU_PARENT_ID.equals(permission.getParentId())
                && !code.startsWith(MODULE_MENU_PREFIX);
    }
}
