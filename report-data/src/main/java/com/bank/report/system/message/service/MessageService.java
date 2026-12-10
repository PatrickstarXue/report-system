package com.bank.report.system.message.service;

import com.bank.report.common.api.PageResult;

import java.util.Map;

/** 站内消息中心服务 */
public interface MessageService {

    /** 当前用户消息分页（msgType 可选：SITE/APP/EXTERNAL；unreadOnly=true 仅未读，铃铛用） */
    PageResult<Map<String, Object>> page(Integer pageNum, Integer pageSize, String msgType, boolean unreadOnly);

    /** 批量删除消息（仅本人消息） */
    int delete(java.util.Collection<String> ids);

    /** 当前用户未读站内消息数 */
    int unreadCount();

    /** 标记已读 */
    void markRead(String messageId);

    /** 全部标记已读 */
    int markAllRead();

    /** 推送站内消息给指定用户（可带模块信息） */
    void push(String receiverId, String receiverName, String category, String title, String content, String bizId, String linkUrl,
              String moduleId, String moduleName);

    default void push(String receiverId, String receiverName, String category, String title, String content, String bizId, String linkUrl) {
        push(receiverId, receiverName, category, title, content, bizId, linkUrl, null, null);
    }

    /** 按业务ID+类别推送给多个用户（重报提醒用） */
    void pushMany(java.util.Collection<String> receiverIds, String category, String title, String content, String bizId, String linkUrl,
                  String moduleId, String moduleName);

    default void pushMany(java.util.Collection<String> receiverIds, String category, String title, String content, String bizId, String linkUrl) {
        pushMany(receiverIds, category, title, content, bizId, linkUrl, null, null);
    }
}
