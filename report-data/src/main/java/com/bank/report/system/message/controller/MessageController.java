package com.bank.report.system.message.controller;

import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.Result;
import com.bank.report.system.message.service.MessageService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** 站内消息中心接口 */
@RestController
@RequestMapping("/api/message")
public class MessageController {

    @Autowired private MessageService messageService;

    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(@RequestParam(defaultValue = "1") Integer pageNum,
                                                        @RequestParam(defaultValue = "10") Integer pageSize,
                                                        @RequestParam(required = false) String msgType,
                                                        @RequestParam(defaultValue = "false") boolean unreadOnly) {
        return Result.ok(messageService.page(pageNum, pageSize, msgType, unreadOnly));
    }

    @GetMapping("/unread-count")
    public Result<Integer> unreadCount() {
        return Result.ok(messageService.unreadCount());
    }

    @PostMapping("/read/{id}")
    public Result<Void> markRead(@PathVariable("id") String id) {
        messageService.markRead(id);
        return Result.ok();
    }

    @PostMapping("/delete")
    public Result<Integer> delete(@RequestBody java.util.List<String> ids) {
        return Result.ok(messageService.delete(ids));
    }

    @PostMapping("/read-all")
    public Result<Integer> markAllRead() {
        return Result.ok(messageService.markAllRead());
    }
}
