package com.bx.implatform.service.impl;

import cn.hutool.core.lang.UUID;
import com.bx.implatform.entity.PrivateMessageOutbox;
import com.bx.implatform.enums.PrivateMessageOutboxStatus;
import com.bx.implatform.mapper.PrivateMessageOutboxMapper;
import com.bx.implatform.service.PrivateMessageOutboxService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Date;
import java.util.List;

import static com.bx.implatform.contant.Constant.*;

@Service
public class PrivateMessageOutboxServiceImpl implements PrivateMessageOutboxService {

    private final PrivateMessageOutboxMapper privateMessageOutboxMapper;

    public PrivateMessageOutboxServiceImpl(PrivateMessageOutboxMapper privateMessageOutboxMapper) {
        this.privateMessageOutboxMapper = privateMessageOutboxMapper;
    }


    @Transactional(rollbackFor = Exception.class)
    @Override
    public List<PrivateMessageOutbox> claimMessages() {
        List<PrivateMessageOutbox>claimableMessages=privateMessageOutboxMapper.selectClaimableMessages(DEFAULT_BATCH_SIZE,MAX_RETRY_COUNT);
        for (PrivateMessageOutbox privateMessageOutbox : claimableMessages) {
            UUID uuid = UUID.randomUUID();
            String localToken= uuid.toString().replace("-", "");
            int oldStatus=privateMessageOutbox.getStatus();
            int changedCount= privateMessageOutboxMapper.claimMessage(privateMessageOutbox.getId(), localToken,DEFAULT_LEASE_SECONDS,MAX_RETRY_COUNT);
            if(changedCount!=1){
                throw new RuntimeException("数据库修改异常");
            }
            if(oldStatus!=PrivateMessageOutboxStatus.PENDING.code()){
                privateMessageOutbox.setRetryCount(privateMessageOutbox.getRetryCount()+1);
            }
            privateMessageOutbox.setStatus(PrivateMessageOutboxStatus.PROCESSING.code());
            privateMessageOutbox.setLockToken(localToken);

        }
        return claimableMessages;
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public List<PrivateMessageOutbox> claimAndRecover() {
        checkDead();
        List<PrivateMessageOutbox>claimableMessages=this.claimMessages();
        return claimableMessages;
    }

    @Override
    public int markDone(Long id, String lockToken) {
        int count = privateMessageOutboxMapper.markDone(id,lockToken);
        if(count!=1){
            throw new RuntimeException("markDone操作失败");
        }
        return count;
    }

    @Override
    public int markRetry(Long id, String lockToken, String lastError,int retryCount) {
        if(retryCount>=MAX_RETRY_COUNT){
            throw new RuntimeException("重试次数已达上限");
        }
        long waitTime = Math.min(5L * (1L << retryCount), 300L);
        Date nextRetryTime = Date.from(Instant.now().plusSeconds(waitTime));
        int count = privateMessageOutboxMapper.markRetry(id,lockToken,nextRetryTime,lastError);
        if(count!=1){
            throw new RuntimeException("markRetry操作失败");
        }
        return count;
    }

    @Override
    public PrivateMessageOutbox createTask(Integer senderTerminal, Long messageId) {
        PrivateMessageOutbox privateMessageOutbox = new PrivateMessageOutbox();
        privateMessageOutbox.setSenderTerminal(senderTerminal);
        privateMessageOutbox.setMessageId(messageId);
        privateMessageOutbox.setStatus(PrivateMessageOutboxStatus.PENDING.code());
        privateMessageOutbox.setRetryCount(0);
        int c=privateMessageOutboxMapper.insert(privateMessageOutbox);
        if(c!=1){
            throw new RuntimeException("插入数据库失败");
        }
        return privateMessageOutbox;
    }

    private int  checkDead(){
        String lastError="超过最大重试次数，任务终止";
        return privateMessageOutboxMapper.checkDead(MAX_RETRY_COUNT,lastError);
    }

}
