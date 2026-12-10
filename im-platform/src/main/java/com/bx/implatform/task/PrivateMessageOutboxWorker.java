package com.bx.implatform.task;

import com.bx.implatform.entity.PrivateMessage;
import com.bx.implatform.entity.PrivateMessageOutbox;
import com.bx.implatform.service.PrivateMessageOutboxService;
import com.bx.implatform.service.PrivateMessageService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
public class PrivateMessageOutboxWorker {
    private final PrivateMessageOutboxService privateMessageOutboxService;
    private final PrivateMessageService privateMessageService;
    public PrivateMessageOutboxWorker(PrivateMessageOutboxService privateMessageOutboxService, PrivateMessageService privateMessageService) {
        this.privateMessageOutboxService = privateMessageOutboxService;
        this.privateMessageService = privateMessageService;
    }

    @Scheduled(fixedDelay = 1000)
    public void poll() {
        List<PrivateMessageOutbox>claimMessages = null;
        try{
            claimMessages= privateMessageOutboxService.claimAndRecover();}
        catch(Exception e){
            log.error("领取 Outbox 任务失败", e);
            return;
        }
        for (PrivateMessageOutbox privateMessageOutbox : claimMessages) {
            try {
                PrivateMessage privateMessage=privateMessageService.getById(privateMessageOutbox.getMessageId());
                if(privateMessage==null){
                    long mid=privateMessageOutbox.getMessageId();
                    String err="Outbox关联的私聊消息不存在，messageId="+mid;
                    log.error(err);
                    try{
                        privateMessageOutboxService.markRetry(privateMessageOutbox.getId(), privateMessageOutbox.getLockToken(),
                                err, privateMessageOutbox.getRetryCount());
                    } catch (Exception ex) {
                        log.error("更新 Outbox 重试状态失败", ex);
                    }
                    continue;
                }
                privateMessageService.sendSavedMessage(privateMessage,privateMessageOutbox.getSenderTerminal());
            }
            catch (Exception e){
                log.error("发送 Outbox 任务失败", e);
                try{
                    privateMessageOutboxService.markRetry(privateMessageOutbox.getId(), privateMessageOutbox.getLockToken(),
                        e.getMessage(), privateMessageOutbox.getRetryCount());
                } catch (Exception ex) {
                    log.error("更新 Outbox 重试状态失败", ex);
                }
                continue;
            }
            try{
                privateMessageOutboxService.markDone(privateMessageOutbox.getId(), privateMessageOutbox.getLockToken());
            }
            catch (RuntimeException e){
                log.error("数据库markDone操作失败", e);
            }
        }
    }
}
