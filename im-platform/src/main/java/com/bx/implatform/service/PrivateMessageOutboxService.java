package com.bx.implatform.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.bx.implatform.entity.PrivateMessageOutbox;


import java.util.List;

public interface PrivateMessageOutboxService  {

    public List<PrivateMessageOutbox>claimMessages();
    List<PrivateMessageOutbox> claimAndRecover();
    int markDone(Long id, String lockToken);
    int markRetry(Long id, String lockToken, String lastError,int retryCount);
    PrivateMessageOutbox  createTask(Integer senderTerminal,Long messageId);
}
