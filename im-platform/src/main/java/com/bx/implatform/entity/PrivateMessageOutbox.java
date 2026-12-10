package com.bx.implatform.entity;


import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.util.Date;


@Data
@TableName("im_private_message_outbox")
public class PrivateMessageOutbox {
    private Long id;
    private Long messageId;
    private Integer senderTerminal;
    private Integer status;
    private Integer retryCount;
    private Date nextRetryTime;
    private Date lockedUntil;
    private String lastError;
    private Date createdTime;
    private Date updatedTime;
    private String lockToken;
}
